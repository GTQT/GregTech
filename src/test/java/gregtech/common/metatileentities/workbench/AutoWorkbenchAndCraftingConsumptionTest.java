package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.items.toolitem.ItemGTTool;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.ints.IntArraySet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AutoWorkbenchAndCraftingConsumptionTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void initialize() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void savesAndDropsOnlyTheRealMachineInventory() {
        ResourceLocation id = new ResourceLocation("gregtech", "test_auto_workbench");
        var original = new MetaTileEntityAutoWorkbench(id, 1);
        original.getTemplateInventory().setStackInSlot(0, new ItemStack(Items.PAPER));
        original.getPreviewInventory().setStackInSlot(0, new ItemStack(Items.BOOK));
        original.getBenchInventory().setStackInSlot(0, new ItemStack(Items.STICK));
        original.getBenchInventory().setStackInSlot(12, new ItemStack(Items.BUCKET));
        original.getBenchInventory().setStackInSlot(18, new ItemStack(Items.BREAD));

        var loaded = new MetaTileEntityAutoWorkbench(id, 1);
        loaded.readFromNBT(original.writeToNBT(new NBTTagCompound()));
        assertSame(Items.BUCKET, loaded.getBenchInventory().getStackInSlot(12).getItem());
        assertSame(Items.PAPER, loaded.getTemplateInventory().getStackInSlot(0).getItem());
        assertSame(Items.BOOK, loaded.getPreviewInventory().getStackInSlot(0).getItem());

        List<ItemStack> dropped = new ArrayList<>();
        loaded.clearMachineInventory(dropped);
        assertEquals(3, dropped.size());
        assertTrue(dropped.stream().anyMatch(stack -> stack.getItem() == Items.STICK));
        assertTrue(dropped.stream().anyMatch(stack -> stack.getItem() == Items.BUCKET));
        assertTrue(dropped.stream().anyMatch(stack -> stack.getItem() == Items.BREAD));
        assertTrue(loaded.getTemplateInventory().getStackInSlot(0).isEmpty());
        assertTrue(loaded.getPreviewInventory().getStackInSlot(0).isEmpty());
    }

    @Test
    void consumesThreeIngredientsAndReturnsThreeContainers() {
        ItemStack ingredient = new ItemStack(new Item().setContainerItem(Items.BUCKET), 4);
        var inventory = new ItemStackHandler(2);
        inventory.setStackInSlot(0, ingredient);
        inventory.setStackInSlot(1, new ItemStack(Items.BUCKET, 2));
        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(ingredient.copy(), 3);

        assertTrue(consume(inventory, required));
        assertSame(ingredient.getItem(), inventory.getStackInSlot(0).getItem());
        assertEquals(1, inventory.getStackInSlot(0).getCount());
        assertSame(Items.BUCKET, inventory.getStackInSlot(1).getItem());
        assertEquals(5, inventory.getStackInSlot(1).getCount());
    }

    @Test
    void refusesToConsumeWhenTheToolLacksDurability() {
        var inventory = new ItemStackHandler(2);
        ItemStack material = new ItemStack(Items.STICK, 3);
        ItemStack tool = new ItemStack(new LowDurabilityTool(), 1, 9);
        inventory.setStackInSlot(0, material);
        inventory.setStackInSlot(1, tool);
        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(material.copy(), 1);
        required.put(tool.copy(), 1);

        assertFalse(consume(inventory, required));
        assertEquals(3, inventory.getStackInSlot(0).getCount());
        assertEquals(9, inventory.getStackInSlot(1).getItemDamage());
    }

    @Test
    void rollsBackCleanlyWhenAliasedExternalInventoryRunsShort() {
        ItemStackHandler shared = new ItemStackHandler(1);
        shared.setStackInSlot(0, new ItemStack(Items.STICK, 1));
        ItemHandlerList aliased = new ItemHandlerList(Arrays.asList(
                new ItemHandlerList(shared), new ItemHandlerList(shared)));
        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(new ItemStack(Items.STICK), 2);

        assertFalse(consume(aliased, required));
        assertEquals(1, shared.getStackInSlot(0).getCount());
    }

    @Test
    void returnsContainersIntoASlotVacatedByAnotherIngredient() {
        ItemStack ingredient = new ItemStack(new Item().setContainerItem(Items.BUCKET), 4);
        ItemStack material = new ItemStack(Items.STICK);
        var internal = new ItemStackHandler(2);
        var inventory = new ItemHandlerList(internal);
        inventory.setStackInSlot(0, ingredient);
        inventory.setStackInSlot(1, material);
        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(ingredient.copy(), 3);
        required.put(material.copy(), 1);

        assertTrue(consume(inventory, required));
        assertEquals(1, inventory.getStackInSlot(0).getCount());
        assertSame(Items.BUCKET, inventory.getStackInSlot(1).getItem());
        assertEquals(3, inventory.getStackInSlot(1).getCount());
    }

    private static boolean consume(IItemHandlerModifiable inventory, Object2IntMap<ItemStack> required) {
        return consume(inventory, required, null, null);
    }

    static boolean consume(IItemHandlerModifiable inventory, Object2IntMap<ItemStack> required,
                           IRecipe recipe, InventoryCrafting matrix) {
        Map<ItemStack, IntSet> slots = new Object2ObjectOpenCustomHashMap<>(CraftingChainSolver.ITEM_STRATEGY);
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                slots.computeIfAbsent(stack.copy(), ignored -> new IntArraySet()).add(slot);
            }
        }
        return CraftingRecipeLogic.consumeRecipeItems(inventory, required, slots, recipe, matrix, null);
    }

    private static class LowDurabilityTool extends ItemGTTool {

        LowDurabilityTool() {
            super("gregtech", "test_durability", -1, toolDefinition(), null, false,
                    Collections.emptySet(), "testDurability", Collections.emptyList(), null);
        }

        @Override
        public int getMaxDamage(ItemStack stack) {
            return 10;
        }

        @Override
        public int getDamage(ItemStack stack) {
            return stack.getMetadata();
        }

        private static IGTToolDefinition toolDefinition() {
            IGTToolDefinition definition = mock(IGTToolDefinition.class);
            when(definition.getToolDamagePerCraft(any(ItemStack.class))).thenReturn(2);
            return definition;
        }
    }
}
