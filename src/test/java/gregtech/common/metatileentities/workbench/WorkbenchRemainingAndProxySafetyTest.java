package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.DummyContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.registries.IForgeRegistryEntry;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static gregtech.common.metatileentities.workbench.AutoWorkbenchAndCraftingConsumptionTest.consume;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchRemainingAndProxySafetyTest {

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
    void extractOnlyProxySlotRoutesReturnedContainerToWorkbenchStorage() {
        Item filledBucket = new Item().setContainerItem(Items.BUCKET).setMaxStackSize(1);
        ItemStackHandler machineExport = new ItemStackHandler(1);
        machineExport.setStackInSlot(0, new ItemStack(filledBucket));
        ItemHandlerProxy proxy = new ItemHandlerProxy(new ItemStackHandler(0), machineExport);
        ItemStackHandler workbenchChest = new ItemStackHandler(1);
        ItemHandlerList combined = new ItemHandlerList(proxy, workbenchChest);

        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(new ItemStack(filledBucket), 1);
        assertTrue(consume(combined, required, null, null));
        assertTrue(machineExport.getStackInSlot(0).isEmpty());
        assertSame(Items.BUCKET, workbenchChest.getStackInSlot(0).getItem());
    }

    @Test
    void vanillaInvWrapperAndRecipeRemainingItemsPreventExtraContainerDuplication() {
        Item filled = new Item().setContainerItem(Items.BUCKET);
        InventoryBasic chest = new InventoryBasic("test", false, 1);
        chest.setInventorySlotContents(0, new ItemStack(filled, 1));
        InvWrapper wrapper = new InvWrapper(chest);

        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(new ItemStack(filled), 1);
        InventoryCrafting matrix = new InventoryCrafting(new DummyContainer(), 3, 3);
        matrix.setInventorySlotContents(0, new ItemStack(filled));

        assertTrue(consume(wrapper, required, new FixedRecipe(new ItemStack(Items.BREAD), true), matrix));
        assertTrue(chest.getStackInSlot(0).isEmpty());

        chest.setInventorySlotContents(0, new ItemStack(filled, 1));
        assertTrue(consume(wrapper, required, new FixedRecipe(new ItemStack(Items.BREAD), false), matrix));
        assertSame(Items.BUCKET, chest.getStackInSlot(0).getItem());
    }

    @Test
    void autoWorkbenchHonorsRecipeRemainingItemsAndOverflow() {
        MetaTileEntityAutoWorkbench bench = new MetaTileEntityAutoWorkbench(
                new ResourceLocation("gregtech", "test_auto_workbench_ext"), 1);
        Item containerItem = new Item().setContainerItem(new Item().setMaxStackSize(1)).setMaxStackSize(1);
        bench.getBenchInventory().setStackInSlot(0, new ItemStack(containerItem));
        bench.getBenchInventory().setStackInSlot(1, new ItemStack(containerItem));
        for (int s = 9; s < 17; s++) {
            bench.getBenchInventory().setStackInSlot(s, new ItemStack(Items.FLINT));
        }
        ItemStack[] grid = new ItemStack[9];
        grid[0] = new ItemStack(containerItem);
        grid[1] = new ItemStack(containerItem);
        assertTrue(bench.tryConsumeAndReturn(grid, new FixedRecipe(new ItemStack(Items.CAKE), false),
                new ItemStack(Items.CAKE)).isEmpty());
        assertEquals(1, bench.getBenchInventory().getStackInSlot(0).getCount());
        assertEquals(1, bench.getBenchInventory().getStackInSlot(1).getCount());

        ItemStack crafted = bench.tryConsumeAndReturn(grid, new FixedRecipe(new ItemStack(Items.CAKE), true),
                new ItemStack(Items.CAKE));
        assertSame(Items.CAKE, crafted.getItem());
        assertTrue(bench.getBenchInventory().getStackInSlot(17).isEmpty());
    }

    @Test
    void autoWorkbenchExternalHandlersAndLastDurabilityPointBehaveCorrectly() {
        MetaTileEntityAutoWorkbench bench = new MetaTileEntityAutoWorkbench(
                new ResourceLocation("gregtech", "test_auto_workbench_ext"), 1);
        Item tool = new Item().setMaxStackSize(1).setMaxDamage(5);
        bench.getBenchInventory().setStackInSlot(0, new ItemStack(tool, 1, 4));
        bench.getBenchInventory().setStackInSlot(18, new ItemStack(Items.CAKE));
        ItemStack[] grid = new ItemStack[9];
        grid[0] = new ItemStack(tool, 1, 4);
        IRecipe toolRecipe = new FixedRecipe(new ItemStack(Items.STICK), false) {

            @Override
            public @NotNull NonNullList<ItemStack> getRemainingItems(@NotNull InventoryCrafting inv) {
                NonNullList<ItemStack> rem = NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY);
                rem.set(0, new ItemStack(tool, 1, 5));
                return rem;
            }
        };
        assertSame(Items.STICK, bench.tryConsumeAndReturn(grid, toolRecipe, new ItemStack(Items.STICK)).getItem());
        assertEquals(5, bench.getBenchInventory().getStackInSlot(9).getItemDamage());

        IItemHandler sideCap = bench.getExternalItemHandler(EnumFacing.UP);
        IItemHandler outCap = bench.getExternalItemHandler(bench.getOutputFacing());
        assertNotNull(sideCap);
        assertNotNull(outCap);
        assertEquals(1, outCap.insertItem(0, new ItemStack(Items.STICK), true).getCount());
        assertSame(tool, outCap.extractItem(9, 1, true).getItem());
        assertSame(Items.CAKE, outCap.extractItem(18, 1, false).getItem());
    }

    private static class FixedRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {

        private final ItemStack output;
        private final boolean consumeContainers;

        FixedRecipe(ItemStack output, boolean consumeContainers) {
            this.output = output;
            this.consumeContainers = consumeContainers;
        }

        @Override
        public boolean matches(@NotNull InventoryCrafting inv, @NotNull World worldIn) {
            return true;
        }

        @Override
        public @NotNull ItemStack getCraftingResult(@NotNull InventoryCrafting inv) {
            return output.copy();
        }

        @Override
        public boolean canFit(int width, int height) {
            return true;
        }

        @Override
        public @NotNull ItemStack getRecipeOutput() {
            return output;
        }

        @Override
        public @NotNull NonNullList<ItemStack> getRemainingItems(@NotNull InventoryCrafting inv) {
            if (consumeContainers) {
                return NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY);
            }
            return IRecipe.super.getRemainingItems(inv);
        }
    }
}
