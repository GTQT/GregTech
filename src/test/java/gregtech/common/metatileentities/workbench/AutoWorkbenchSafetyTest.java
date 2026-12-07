package gregtech.common.metatileentities.workbench;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class AutoWorkbenchSafetyTest {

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
        var original = newBench("test_auto_workbench");
        original.getTemplateInventory().setStackInSlot(0, new ItemStack(Items.PAPER));
        original.getPreviewInventory().setStackInSlot(0, new ItemStack(Items.BOOK));
        original.getBenchInventory().setStackInSlot(0, new ItemStack(Items.STICK));
        original.getBenchInventory().setStackInSlot(12, new ItemStack(Items.BUCKET));
        original.getBenchInventory().setStackInSlot(18, new ItemStack(Items.BREAD));
        var loaded = newBench("test_auto_workbench");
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
    void honorsRecipeRemainingItemsAndAbortsOnBufferOverflow() {
        var bench = newBench("test_auto_workbench_overflow");
        Item containerItem = new Item().setContainerItem(new Item().setMaxStackSize(1)).setMaxStackSize(1);
        bench.getBenchInventory().setStackInSlot(0, new ItemStack(containerItem));
        bench.getBenchInventory().setStackInSlot(1, new ItemStack(containerItem));
        for (int s = 9; s < 17; s++) bench.getBenchInventory().setStackInSlot(s, new ItemStack(Items.FLINT));
        ItemStack[] grid = new ItemStack[9];
        grid[0] = new ItemStack(containerItem);
        grid[1] = new ItemStack(containerItem);
        assertTrue(bench.tryConsumeAndReturn(grid,
                RecipeUnitTestFixtures.craftingRecipeStub(new ItemStack(Items.CAKE), false),
                new ItemStack(Items.CAKE)).isEmpty());
        assertEquals(1, bench.getBenchInventory().getStackInSlot(0).getCount());
        assertEquals(1, bench.getBenchInventory().getStackInSlot(1).getCount());

        ItemStack crafted = bench.tryConsumeAndReturn(grid,
                RecipeUnitTestFixtures.craftingRecipeStub(new ItemStack(Items.CAKE), true),
                new ItemStack(Items.CAKE));
        assertSame(Items.CAKE, crafted.getItem());
        assertTrue(bench.getBenchInventory().getStackInSlot(17).isEmpty());
    }

    @Test
    void externalHandlersAndLastDurabilityPointBehaveCorrectly() {
        var bench = newBench("test_auto_workbench_ext");
        Item tool = new Item().setMaxStackSize(1).setMaxDamage(5);
        bench.getBenchInventory().setStackInSlot(0, new ItemStack(tool, 1, 4));
        bench.getBenchInventory().setStackInSlot(18, new ItemStack(Items.CAKE));
        ItemStack[] grid = new ItemStack[9];
        grid[0] = new ItemStack(tool, 1, 4);
        IRecipe toolRecipe = RecipeUnitTestFixtures.craftingRecipeStub(new ItemStack(Items.STICK), true);
        NonNullList<ItemStack> rem = NonNullList.withSize(9, ItemStack.EMPTY);
        rem.set(0, new ItemStack(tool, 1, 5));
        when(toolRecipe.getRemainingItems(any(InventoryCrafting.class))).thenReturn(rem);
        assertSame(Items.STICK, bench.tryConsumeAndReturn(grid, toolRecipe, new ItemStack(Items.STICK)).getItem());
        assertEquals(5, bench.getBenchInventory().getStackInSlot(9).getItemDamage());

        IItemHandler outCap = bench.getExternalItemHandler(bench.getOutputFacing());
        assertEquals(1, outCap.insertItem(0, new ItemStack(Items.STICK), true).getCount());
        assertSame(tool, outCap.extractItem(9, 1, true).getItem());
        assertSame(Items.CAKE, outCap.extractItem(18, 1, false).getItem());
    }

    @Test
    void modeZeroCraftsEvenWhenSlotSeventeenIsOccupied() {
        var bench = newBench("test_auto_workbench_slot17");
        ItemStack planks = new ItemStack(Blocks.PLANKS);
        bench.getTemplateInventory().setStackInSlot(0, planks.copy());
        bench.getTemplateInventory().setStackInSlot(3, planks.copy());
        bench.getBenchInventory().setStackInSlot(0, planks.copy());
        bench.getBenchInventory().setStackInSlot(17, planks.copy());

        bench.craftOnce(0L);
        ItemStack result = bench.getBenchInventory().getStackInSlot(MetaTileEntityAutoWorkbench.RESULT_SLOT);
        assertSame(Items.STICK, result.getItem());
        assertEquals(4, result.getCount());
        assertTrue(bench.getBenchInventory().getStackInSlot(17).isEmpty());
    }

    @Test
    void largeCellWaitsForExactTemplateFluidAndRetainsEmptyCell() {
        var bench = newBench("test_auto_workbench_large_cell");
        Item largeCell = RecipeUnitTestFixtures.fluidContainerItem(8000);
        ItemStack cell1000 = new ItemStack(largeCell);
        cell1000.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(FluidRegistry.WATER, 1000), true);
        bench.getTemplateInventory().setStackInSlot(0, cell1000);
        bench.getBenchInventory().setStackInSlot(10, new ItemStack(largeCell));

        IItemHandler outCap = bench.getExternalItemHandler(bench.getOutputFacing());
        IItemHandler sideCap = bench.getExternalItemHandler(EnumFacing.UP);
        assertSame(largeCell, outCap.extractItem(10, 1, true).getItem());

        bench.getTank().fill(new FluidStack(FluidRegistry.WATER, 500), true);
        bench.fillFluidContainers();
        assertEquals(500, bench.getTank().getFluidAmount());
        assertTrue(bench.getBenchInventory().getStackInSlot(0).isEmpty());
        assertTrue(outCap.extractItem(10, 1, true).isEmpty());
        assertTrue(sideCap.extractItem(10, 1, true).isEmpty());

        bench.getTank().fill(new FluidStack(FluidRegistry.WATER, 1500), true);
        bench.fillFluidContainers();
        assertEquals(1000, bench.getTank().getFluidAmount());
        IFluidHandlerItem filledCap = bench.getBenchInventory().getStackInSlot(0)
                .getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        assertEquals(1000, filledCap.drain(Integer.MAX_VALUE, false).amount);
    }

    private static MetaTileEntityAutoWorkbench newBench(String path) {
        return new MetaTileEntityAutoWorkbench(new ResourceLocation("gregtech", path), 1);
    }
}
