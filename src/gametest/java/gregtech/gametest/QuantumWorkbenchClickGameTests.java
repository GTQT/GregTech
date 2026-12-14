package gregtech.gametest;

import gregtech.api.mui.sync.PagedWidgetSyncHandler;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.metatileentities.MetaTileEntities;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import java.io.IOException;
import java.io.UncheckedIOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.QuantumWorkbenchGameTests.CONTROLLER;
import static gregtech.gametest.QuantumWorkbenchGameTests.fillWithMemorizedAlternative;
import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class QuantumWorkbenchClickGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void exportSwapsRespectVirtualStock(GTGameTestHelper test) throws IOException {
        var chest = test.placeMTE(BENCH.east(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        var iron = new ItemStack(Items.IRON_INGOT, 64);
        var coal = new ItemStack(Items.COAL);
        chest.getExportItems().setStackInSlot(0, iron.copy());
        chest.getTypeValue().insertItem(1, iron.copy(), false);
        test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var container = (ModularContainer) player.openContainer;
            var panel = container.getSyncManager().getMainPSM();
            ((PagedWidgetSyncHandler) panel.findSyncHandlerNullable("page_controller", 0)).setPage(1, false);
            container.detectAndSendChanges();
            int slot = container.inventorySlots.stream()
                    .filter(s -> s instanceof ModularSlot m && m.getSlotGroup() == panel.getSlotGroup("connected_inventory")
                            && m.isEnabled() && m.getHasStack())
                    .findFirst().orElseThrow(AssertionError::new).slotNumber;
            player.inventory.setItemStack(coal.copy());
            container.slotClick(slot, 0, ClickType.PICKUP, player);
            test.assertTrue(ItemStack.areItemStacksEqual(coal, player.inventory.getItemStack()), "Lost cursor");
            player.inventory.setItemStack(ItemStack.EMPTY);
            player.inventory.setInventorySlotContents(0, coal.copy());
            container.slotClick(slot, 0, ClickType.SWAP, player);
            test.assertTrue(ItemStack.areItemStacksEqual(coal, player.inventory.getStackInSlot(0)), "Lost hotbar");
            test.assertTrue(ItemStack.areItemStacksEqual(iron, chest.getTypeValue().getStackInSlot(0)), "Export");
            test.assertTrue(ItemStack.areItemStacksEqual(iron, chest.getTypeValue().extractItem(1, 64, false)), "Stock");
            container.slotClick(slot, 0, ClickType.SWAP, player);
            test.assertTrue(ItemStack.areItemStacksEqual(iron, player.inventory.getStackInSlot(0)), "Valid swap");
            test.assertTrue(ItemStack.areItemStacksEqual(coal, chest.getTypeValue().getStackInSlot(0)), "New export");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void usableMemorizedChainKeepsPriority(GTGameTestHelper test) {
        checkChain(test, false, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftUsesMemorizedChainWhenItFits(GTGameTestHelper test) {
        checkChain(test, true, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftCanFallBackWithoutConsumingLogs(GTGameTestHelper test) {
        checkChain(test, true, false);
    }

    private static void checkChain(GTGameTestHelper test, boolean shift, boolean room) {
        var controller = test.placeMTE(CONTROLLER, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var power = test.placeMTE(CONTROLLER.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        var proxy = test.placeMTE(CONTROLLER.east(), MetaTileEntities.QUANTUM_STORAGE_PROXY, EnumFacing.NORTH);
        test.placeMTE(CONTROLLER.up(), MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
        var chest = test.placeMTE(CONTROLLER.up(2), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        controller.rebuildNetwork();
        test.succeedWhen(() -> {
            if (!controller.isPowered()) return false;
            var birch = new ItemStack(Blocks.PLANKS, 2, 2);
            filter(controller, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, birch.copy());
            filter(proxy, EnumFacing.WEST, ItemFilterMode.FILTER_EXTRACT, birch.copy());
            chest.getExportItems().setStackInSlot(0, birch.copy());
            var bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            fillWithMemorizedAlternative(test, bench);
            var internal = bench.getInternalInventory();
            if (room) internal.setStackInSlot(1, ItemStack.EMPTY);
            bench.getCraftingGrid().setStackInSlot(0, new ItemStack(Blocks.PLANKS));
            bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.PLANKS));
            try {
                withWorkbench(test, BENCH, (player, output, id, channel) -> {
                    var expected = output.getIngredient().copy();
                    test.assertEquals(Items.STICK, expected.getItem(), "Preview");
                    if (shift) {
                        for (int i = 0; i < 36; i++) {
                            player.inventory.setInventorySlotContents(i, new ItemStack(Blocks.STONE, 64));
                        }
                        if (!room) internal.setStackInSlot(2, new ItemStack(Items.STICK, 64 - expected.getCount()));
                    }
                    clickOutput(output, id, player.connection, shift);
                    int rounds = shift && room ? 3 : 1;
                    test.assertEquals(expected.getCount() * rounds, bench.getItemsCrafted(), "Crafted count");
                    if (shift) {
                        var result = internal.getStackInSlot(room ? 1 : 2);
                        test.assertEquals(Items.STICK, result.getItem(), "Shift result");
                        test.assertEquals(room ? expected.getCount() * rounds : 64, result.getCount(), "Shift count");
                        test.assertTrue(player.inventory.getItemStack().isEmpty(), "Shift cursor");
                    } else {
                        test.assertTrue(ItemStack.areItemStacksEqual(expected, player.inventory.getItemStack()), "Cursor");
                    }
                });
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            test.assertEquals(!room ? 2 : shift ? 0 : 1, internal.getStackInSlot(0).getCount(), "Logs");
            test.assertEquals(room && !shift ? 2 : 0, chest.getExportItems().getStackInSlot(0).getCount(), "Birch");
            if (!shift) test.assertTrue(internal.getStackInSlot(1).isEmpty(), "Unexpected surplus");
            return true;
        });
    }
}
