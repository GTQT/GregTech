package gregtech.gametest;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.mui.sync.PagedWidgetSyncHandler;
import gregtech.api.util.DummyContainer;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import java.io.IOException;
import java.io.UncheckedIOException;

import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class QuantumWorkbenchGameTests {

    static final BlockPos CONTROLLER = new BlockPos(8, 0, 7);
    static final BlockPos BENCH = CONTROLLER.south();

    @GTGameTest(batch = "world")
    public static void filteredNetworkCraftsWithPermittedSubstitute(GTGameTestHelper test) {
        checkFilteredCraft(test, false, 2, true);
    }

    @GTGameTest(batch = "world")
    public static void fullWorkbenchUsesStockBeforeMakingBlockedIntermediate(GTGameTestHelper test) {
        checkFilteredCraft(test, true, 2, true);
    }

    @GTGameTest(batch = "world")
    public static void sharedSubstituteStillWorksWhenTheBlockedStackDisappears(GTGameTestHelper test) {
        checkFilteredCraft(test, true, 0, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void singleFilterAllowsSubstituteWithoutExactStock(GTGameTestHelper test) {
        checkFilteredCraft(test, false, 0, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void singleFilterAllowsSubstituteWhenIntermediateCannotFit(GTGameTestHelper test) {
        checkFilteredCraft(test, true, 0, false);
    }

    private static void checkFilteredCraft(GTGameTestHelper test, boolean full, int oakCount, boolean shared) {
        withNetwork(test, shared, (controller, proxy, oak, birch) -> {
            filter(controller, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Blocks.PLANKS, 1, 2));
            if (proxy != null) {
                filter(proxy, EnumFacing.WEST, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Blocks.PLANKS, 1, 2));
            }
            if (oakCount > 0) oak.getExportItems().setStackInSlot(0, new ItemStack(Blocks.PLANKS, oakCount));
            birch.getExportItems().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 2, 2));
            var bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            if (full) fillWithMemorizedAlternative(test, bench);
            WorkbenchGameTests.checkStickCraft(test, BENCH, bench, () -> birch.getExportItems().getStackInSlot(0));
            if (full) test.assertEquals(2, bench.getInternalInventory().getStackInSlot(0).getCount(), "Used logs");
            test.assertEquals(oakCount, oak.getExportItems().getStackInSlot(0).getCount(), "Changed blocked stock");
        });
    }

    @FunctionalInterface
    interface NetworkAction {
        void run(MetaTileEntity controller, MetaTileEntity proxy, MetaTileEntityQuantumChest oak,
                 MetaTileEntityQuantumChest birch) throws IOException;
    }

    static void withNetwork(GTGameTestHelper test, boolean shared, NetworkAction action) {
        BlockPos pos = CONTROLLER;
        var controller = test.placeMTE(pos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var proxy = shared ? test.placeMTE(pos.east(), MetaTileEntities.QUANTUM_STORAGE_PROXY, EnumFacing.NORTH) : null;
        var power = test.placeMTE(pos.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        test.placeMTE(pos.up(), MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
        var oak = test.placeMTE(pos.up(2), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        var birch = test.placeMTE(pos.up(3), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        controller.rebuildNetwork();
        test.succeedWhen(() -> {
            if (!controller.isPowered()) return false;
            try {
                action.run(controller, proxy, oak, birch);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return true;
        });
    }

    static void fillWithMemorizedAlternative(GTGameTestHelper test, MetaTileEntityWorkbench bench) {
        InventoryCrafting grid = new InventoryCrafting(new DummyContainer(), 3, 3);
        grid.setInventorySlotContents(0, new ItemStack(Blocks.LOG));
        var recipe = CraftingManager.findMatchingRecipe(grid, test.world());
        test.assertTrue(recipe != null, "Missing log recipe");
        bench.getRecipeMemory().notifyRecipePerformed(grid, recipe.getCraftingResult(grid));
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, new ItemStack(Blocks.LOG, 2));
        for (int i = 1; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
    }

    static void filter(MetaTileEntity machine, EnumFacing side, ItemFilterMode mode, ItemStack stack) {
        var definition = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_filter"));
        var cover = (CoverItemFilter) definition.createCover(machine, side);
        machine.addCover(side, cover);
        var filter = new SimpleItemFilter(MetaItems.ITEM_FILTER.getStackForm());
        filter.getFilterReader().setIgnoreDamage(false);
        filter.getFilterReader().setStackInSlot(0, stack);
        cover.getFilterContainer().setFilter(filter);
        cover.setFilterMode(mode);
    }

    @GTGameTest(batch = "world")
    public static void mixedCreativeAccessKeepsTemplate(GTGameTestHelper test) {
        var controller = test.placeMTE(CONTROLLER, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var chest = test.placeMTE(CONTROLLER.east(), MetaTileEntities.CREATIVE_CHEST, EnumFacing.NORTH);
        var power = test.placeMTE(CONTROLLER.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        controller.rebuildNetwork();
        test.succeedWhen(() -> {
            if (!controller.isPowered()) return false;
            filter(controller, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.IRON_INGOT));
            try {
                checkCreativeClicks(test, chest);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return true;
        });
    }

    @GTGameTest(batch = "world")
    public static void directCreativeAccessKeepsTemplate(GTGameTestHelper test) throws IOException {
        var chest = test.placeMTE(BENCH.east(), MetaTileEntities.CREATIVE_CHEST, EnumFacing.NORTH);
        checkCreativeClicks(test, chest);
        test.succeedWhen(() -> true);
    }

    private static void checkCreativeClicks(GTGameTestHelper test, MetaTileEntityQuantumChest chest) throws IOException {
        ItemStack template = new ItemStack(Items.IRON_INGOT);
        enableCreative(chest, template);
        var bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var container = (ModularContainer) player.openContainer;
            var panel = container.getSyncManager().getMainPSM();
            ((PagedWidgetSyncHandler) panel.findSyncHandlerNullable("page_controller", 0)).setPage(1, false);
            container.detectAndSendChanges();
            int slot = container.inventorySlots.stream()
                    .filter(s -> s instanceof ModularSlot m && m.getSlotGroup() == panel.getSlotGroup("connected_inventory")
                            && m.isEnabled() && m.getHasStack())
                    .findFirst().orElseThrow(AssertionError::new).slotNumber;
            test.assertEquals(1, bench.getConnectedInventory().getSlots(), "Duplicate creative source");
            container.slotClick(slot, 0, ClickType.SWAP, player);
            test.assertTrue(ItemStack.areItemStacksEqual(template, player.inventory.getStackInSlot(0)), "Hotbar");
            checkTemplate(test, chest, template);
            for (int i = 1; i <= 2; i++) {
                ItemStack moved = container.slotClick(slot, 0, ClickType.QUICK_MOVE, player);
                test.assertTrue(ItemStack.areItemStacksEqual(template, moved), "Shift click result");
                int count = 0;
                for (var stack : player.inventory.mainInventory) count += stack.getCount();
                var internal = bench.getInternalInventory();
                for (int j = 0; j < internal.getSlots(); j++) count += internal.getStackInSlot(j).getCount();
                test.assertEquals(i + 1, count, "Shift must transfer one displayed stack per click");
                checkTemplate(test, chest, template);
            }
            container.slotClick(slot, 0, ClickType.PICKUP, player);
            test.assertTrue(ItemStack.areItemStacksEqual(template, player.inventory.getItemStack()), "Cursor");
            checkTemplate(test, chest, template);
        });
    }

    static void enableCreative(MetaTileEntityQuantumChest chest, ItemStack template) {
        ((IItemHandlerModifiable) chest.getTypeValue()).setStackInSlot(0, template.copy());
        NBTTagCompound data = chest.writeToNBT(new NBTTagCompound());
        data.setBoolean("Active", true);
        data.setInteger("ItemsPerCycle", 1);
        data.setInteger("TicksPerCycle", 20);
        chest.readFromNBT(data);
    }

    static void checkTemplate(GTGameTestHelper test, MetaTileEntityQuantumChest chest, ItemStack template) {
        test.assertTrue(ItemStack.areItemStacksEqual(template, chest.getTypeValue().getStackInSlot(0)), "Lost template");
    }
}
