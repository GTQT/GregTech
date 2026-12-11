package gregtech.common.metatileentities.workbench;

import gregtech.api.items.IDyeableItem;
import gregtech.api.items.toolitem.IGTTool;
import gregtech.common.crafting.DyeableRecipes;
import gregtech.common.crafting.ToolHeadReplaceRecipe;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.RecipeRepairItem;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenCustomHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchCraftingUtilsTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void missingItemsMap_mergesDistinctStackInstancesAndIsolatesStoredKeys() {
        Object2IntLinkedOpenCustomHashMap<ItemStack> map = CraftingChainSolver.createMissingItemsMap();
        ItemStack ironA = new ItemStack(Items.IRON_INGOT, 4);
        ItemStack ironB = new ItemStack(Items.IRON_INGOT, 2);
        ItemStack dyeMeta1 = new ItemStack(Items.DYE, 1, 1);
        ItemStack dyeMeta2 = new ItemStack(Items.DYE, 1, 2);

        CraftingChainSolver.addMissing(map, ironA, 3);
        ironA.setCount(64);
        CraftingChainSolver.addMissing(map, ironB, 5);
        CraftingChainSolver.addMissing(map, dyeMeta1, 2);
        CraftingChainSolver.addMissing(map, dyeMeta2, 7);

        assertEquals(3, map.size());
        assertEquals(8, map.getInt(new ItemStack(Items.IRON_INGOT)));
        assertEquals(2, map.getInt(new ItemStack(Items.DYE, 1, 1)));
        assertEquals(7, map.getInt(new ItemStack(Items.DYE, 1, 2)));
        assertEquals(1, map.keySet().iterator().next().getCount());
    }

    @Test
    void missingMapsEqual_comparesByItemAndMetadataIgnoringInsertionOrder() {
        Object2IntLinkedOpenCustomHashMap<ItemStack> a = CraftingChainSolver.createMissingItemsMap();
        CraftingChainSolver.addMissing(a, new ItemStack(Items.IRON_INGOT), 3);
        CraftingChainSolver.addMissing(a, new ItemStack(Items.GOLD_INGOT), 5);

        Object2IntLinkedOpenCustomHashMap<ItemStack> b = CraftingChainSolver.createMissingItemsMap();
        CraftingChainSolver.addMissing(b, new ItemStack(Items.GOLD_INGOT), 5);
        CraftingChainSolver.addMissing(b, new ItemStack(Items.IRON_INGOT), 3);

        assertTrue(CraftingChainSolver.missingMapsEqual(a, b));
        assertTrue(CraftingChainSolver.missingMapsEqual(Collections.emptyMap(),
                CraftingChainSolver.createMissingItemsMap()));

        Map<ItemStack, Integer> plain = new LinkedHashMap<>();
        plain.put(new ItemStack(Items.IRON_INGOT), 3);
        plain.put(new ItemStack(Items.GOLD_INGOT), 5);
        assertTrue(CraftingChainSolver.missingMapsEqual(a, plain));

        CraftingChainSolver.addMissing(b, new ItemStack(Items.IRON_INGOT), 1);
        assertFalse(CraftingChainSolver.missingMapsEqual(a, b));
    }

    @Test
    void missingAmountsSaturateAndEquivalentKeysStillCompare() {
        ItemStack metal = new ItemStack(Items.IRON_INGOT);
        var report = CraftingChainSolver.createMissingItemsMap();
        CraftingChainSolver.addMissing(report, metal, Integer.MAX_VALUE - 2);
        CraftingChainSolver.addMissing(report, metal.copy(), 3);
        assertEquals(Integer.MAX_VALUE, report.getInt(metal.copy()));
        assertTrue(CraftingChainSolver.missingMapsEqual(report,
                Collections.singletonMap(metal.copy(), Integer.MAX_VALUE)));
        assertFalse(CraftingChainSolver.missingMapsEqual(report,
                Collections.singletonMap(new ItemStack(Items.GOLD_INGOT), Integer.MAX_VALUE)));
        assertFalse(CraftingChainSolver.missingMapsEqual(report,
                Collections.singletonMap(metal.copy(), Integer.MAX_VALUE - 1)));
        assertFalse(CraftingChainSolver.missingMapsEqual(report, Collections.emptyMap()));
        var differentFastKey = CraftingChainSolver.createMissingItemsMap();
        CraftingChainSolver.addMissing(differentFastKey, new ItemStack(Items.GOLD_INGOT), Integer.MAX_VALUE);
        assertFalse(CraftingChainSolver.missingMapsEqual(report, differentFastKey));
        assertEquals(0, CraftingChainSolver.boundedCount(-10L));
        assertEquals(0, CraftingChainSolver.boundedCount(0L));
        assertEquals(Integer.MAX_VALUE, CraftingChainSolver.boundedCount((long) Integer.MAX_VALUE + 99L));
    }

    @Test
    void reusableClassificationAvoidsGetRemainingItemsSideEffectsForGtToolsAndRepairRecipes() {
        AtomicBoolean containerInvoked = new AtomicBoolean(false);
        Item gtTool = Mockito.mock(Item.class, Mockito.withSettings().useConstructor()
                .defaultAnswer(Mockito.CALLS_REAL_METHODS).extraInterfaces(IGTTool.class));
        Mockito.doReturn(true).when(gtTool).hasContainerItem(Mockito.any());
        Mockito.doAnswer(inv -> { containerInvoked.set(true); return inv.getArgument(0); })
                .when(gtTool).getContainerItem(Mockito.any());
        ItemStackHandler grid = new ItemStackHandler(9);
        grid.setStackInSlot(0, new ItemStack(gtTool));
        grid.setStackInSlot(1, new ItemStack(Items.IRON_INGOT));
        MemorizedRecipe step = MemorizedRecipe.createVirtual(
                CraftingRecipeLogic.wrapHandler(grid), new ItemStack(Items.IRON_NUGGET));
        MemorizedRecipe target = CraftingChainSolverAndMemoryTest.template(Items.IRON_NUGGET, Items.GOLD_NUGGET, 2);
        IRecipe toolRecipe = CraftingChainSolverAndMemoryTest.recipe(Items.IRON_NUGGET);
        IRecipe finish = CraftingChainSolverAndMemoryTest.recipe(Items.GOLD_NUGGET);
        var res = new CraftingChainSolver().solve(target, Collections.singletonList(step),
                m -> m.getStackInSlot(0).getItem() == gtTool ? toolRecipe : finish,
                s -> s.getItem() == gtTool ? 1 : (s.getItem() == Items.IRON_INGOT ? 2 : 0));
        assertTrue(res.canExecute);
        assertFalse(containerInvoked.get());
        assertEquals(Boolean.FALSE, CraftingChainSolver.directReusableClassification(
                new RecipeRepairItem(), new ItemStack(Items.IRON_PICKAXE)));
        assertEquals(Boolean.FALSE, CraftingChainSolver.directReusableClassification(
                new ToolHeadReplaceRecipe(), new ItemStack(gtTool)));
        assertNull(CraftingChainSolver.directReusableClassification(finish, new ItemStack(Items.WATER_BUCKET)));
    }

    @Test
    void scanTickOffset_alwaysInRangeIncludingIntegerMinValue() {
        int interval = 20;
        int[] hashes = { Integer.MIN_VALUE, -1001, -20, -1, 0, 1, 19, 20, Integer.MAX_VALUE };
        for (int hash : hashes) {
            int offset = IWorkbenchHolder.scanTickOffset(hash, interval);
            assertTrue(offset >= 0 && offset < interval,
                    "Offset out of range for hash " + hash + ": " + offset);
        }
        assertEquals(12, IWorkbenchHolder.scanTickOffset(Integer.MIN_VALUE, interval));
    }

    @Test
    void solverCopiesTemplateStacksBeforeMatchingAndConsumesNonReturningDyeableGtTool() {
        ItemStackHandler grid = new ItemStackHandler(9);
        ItemStack templateStack = new ItemStack(Items.PAPER);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("slot", 2);
        templateStack.setTagCompound(tag);
        grid.setStackInSlot(0, templateStack);
        MemorizedRecipe mem = MemorizedRecipe.createVirtual(
                CraftingRecipeLogic.wrapHandler(grid), new ItemStack(Items.STICK));
        IRecipe out = CraftingChainSolverAndMemoryTest.recipe(Items.STICK);
        new CraftingChainSolver().solve(mem, Collections.emptyList(), matrix -> {
            matrix.getStackInSlot(0).getTagCompound().setInteger("slot", 99);
            return out;
        }, s -> 1);
        assertEquals(2, mem.getCraftingMatrixSlot(0).getTagCompound().getInteger("slot"));

        Item dyeableBelt = Mockito.mock(Item.class, Mockito.withSettings().useConstructor()
                .defaultAnswer(Mockito.CALLS_REAL_METHODS).extraInterfaces(IGTTool.class, IDyeableItem.class));
        Mockito.doReturn(true).when(dyeableBelt).hasContainerItem(Mockito.any());
        Mockito.doReturn(false).when((IDyeableItem) dyeableBelt).shouldGetContainerItem();
        assertEquals(Boolean.FALSE, CraftingChainSolver.directReusableClassification(
                new DyeableRecipes(), new ItemStack(dyeableBelt)));
        Mockito.doReturn(true).when((IDyeableItem) dyeableBelt).shouldGetContainerItem();
        assertEquals(Boolean.TRUE, CraftingChainSolver.directReusableClassification(
                new DyeableRecipes(), new ItemStack(dyeableBelt)));
    }

    @Test
    void consumeChainRecipeFallbackKeepsReusableToolInsideWorkbenchStorage() {
        var inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        inv.setStackInSlot(1, new ItemStack(Items.IRON_PICKAXE));
        var overflow = new ItemStackHandler(1);
        var grid = new ItemStackHandler(9);
        grid.setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        grid.setStackInSlot(1, new ItemStack(Items.IRON_PICKAXE));
        IRecipe rec = CraftingChainSolverAndMemoryTest.recipe(
                Items.CLAY_BALL, ItemStack.EMPTY, new ItemStack(Items.IRON_PICKAXE, 1, 1));
        Mockito.when(rec.matches(Mockito.any(), Mockito.any())).thenReturn(true);
        Mockito.when(rec.getIngredients()).thenReturn(NonNullList.from(Ingredient.EMPTY,
                Ingredient.fromItem(Items.IRON_INGOT), Ingredient.fromItem(Items.IRON_PICKAXE)));
        CraftingRecipeLogic logic = new CraftingRecipeLogic(null, inv, grid) {
            @Override public IRecipe getCachedRecipe() { return rec; }
        };
        assertTrue(logic.consumeChainRecipe(overflow).isEmpty());
        assertEquals(2, inv.getStackInSlot(0).getCount());
        assertEquals(Items.IRON_PICKAXE, inv.getStackInSlot(1).getItem());
        assertTrue(overflow.getStackInSlot(0).isEmpty());
    }
}
