package gregtech.gametest;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.DummyContainer;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.init.Blocks;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.io.UncheckedIOException;

public final class QuantumWorkbenchGameTests {

    @GTGameTest(batch = "world")
    public static void filteredNetworkCraftsWithPermittedSubstitute(GTGameTestHelper test) {
        checkFilteredCraft(test, false, 2);
    }

    @GTGameTest(batch = "world")
    public static void fullWorkbenchUsesStockBeforeMakingBlockedIntermediate(GTGameTestHelper test) {
        checkFilteredCraft(test, true, 2);
    }

    @GTGameTest(batch = "world")
    public static void sharedSubstituteStillWorksWhenTheBlockedStackDisappears(GTGameTestHelper test) {
        checkFilteredCraft(test, true, 0);
    }

    private static void checkFilteredCraft(GTGameTestHelper test, boolean full, int oakCount) {
        BlockPos pos = new BlockPos(8, 0, 7);
        var controller = test.placeMTE(pos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var proxy = test.placeMTE(pos.east(), MetaTileEntities.QUANTUM_STORAGE_PROXY, EnumFacing.NORTH);
        var power = test.placeMTE(pos.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        test.placeMTE(pos.up(), MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
        var oak = test.placeMTE(pos.up(2), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        var birch = test.placeMTE(pos.up(3), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        controller.rebuildNetwork();
        test.succeedWhen(() -> {
            if (!controller.isPowered()) return false;
            allowBirch(controller, EnumFacing.SOUTH);
            allowBirch(proxy, EnumFacing.WEST);
            if (oakCount > 0) oak.getExportItems().setStackInSlot(0, new ItemStack(Blocks.PLANKS, oakCount));
            birch.getExportItems().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 2, 2));
            var bench = test.placeMTE(pos.south(), MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            if (full) fillWithMemorizedAlternative(test, bench);
            try {
                WorkbenchGameTests.checkStickCraft(test, pos.south(), bench,
                        () -> birch.getExportItems().getStackInSlot(0));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (full) test.assertEquals(2, bench.getInternalInventory().getStackInSlot(0).getCount(), "Used logs");
            test.assertEquals(oakCount, oak.getExportItems().getStackInSlot(0).getCount(), "Changed blocked stock");
            return true;
        });
    }

    private static void fillWithMemorizedAlternative(GTGameTestHelper test, MetaTileEntityWorkbench bench) {
        InventoryCrafting grid = new InventoryCrafting(new DummyContainer(), 3, 3);
        grid.setInventorySlotContents(0, new ItemStack(Blocks.LOG));
        var recipe = CraftingManager.findMatchingRecipe(grid, test.world());
        test.assertTrue(recipe != null, "Missing log recipe");
        bench.getRecipeMemory().notifyRecipePerformed(grid, recipe.getCraftingResult(grid));
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, new ItemStack(Blocks.LOG, 2));
        for (int i = 1; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
    }

    private static void allowBirch(MetaTileEntity machine, EnumFacing side) {
        var definition = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_filter"));
        var cover = (CoverItemFilter) definition.createCover(machine, side);
        machine.addCover(side, cover);
        var filter = new SimpleItemFilter(MetaItems.ITEM_FILTER.getStackForm());
        filter.getFilterReader().setIgnoreDamage(false);
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 1, 2));
        cover.getFilterContainer().setFilter(filter);
        cover.setFilterMode(ItemFilterMode.FILTER_EXTRACT);
    }
}
