package gregtech.gametest;

import gregtech.common.covers.ItemFilterMode;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;

import static gregtech.gametest.QuantumWorkbenchGameTests.CONTROLLER;
import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.QuantumWorkbenchGameTests.withNetwork;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class QuantumWorkbenchLayoutGameTests {

    private enum Change { TANK, FILTER, REMOVE_PROXY }

    @GTGameTest(batch = "world.workbench")
    public static void newTankKeepsExistingStockAvailable(GTGameTestHelper test) {
        checkRebuild(test, Change.TANK);
    }

    @GTGameTest(batch = "world.workbench")
    public static void rebuiltNetworkRespectsNewExtractionFilter(GTGameTestHelper test) {
        checkRebuild(test, Change.FILTER);
    }

    @GTGameTest(batch = "world.workbench")
    public static void removingBridgeProxyRevokesCachedControllerAccess(GTGameTestHelper test) {
        checkRebuild(test, Change.REMOVE_PROXY);
    }

    private static void checkRebuild(GTGameTestHelper test, Change change) {
        boolean bridge = change == Change.REMOVE_PROXY;
        withNetwork(test, bridge, (controller, proxy, oak, birch) -> {
            var pos = bridge ? CONTROLLER.east(3) : CONTROLLER.south(2);
            test.setBlock(bridge ? pos.west() : pos.north(), Blocks.CHEST.getDefaultState());
            var bench = test.placeMTE(pos, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            oak.getExportItems().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 4));
            bench.getCraftingGrid().setStackInSlot(0, new ItemStack(Blocks.PLANKS));
            bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.PLANKS));
            withWorkbench(test, pos, (player, output, id, channel) -> {
                clickOutput(output, id, player.connection);
                test.assertEquals(2, player.inventory.getItemStack().getCount(), "Original path unavailable");
                if (bridge) test.setBlock(CONTROLLER.east(), Blocks.AIR.getDefaultState());
                else test.placeMTE(CONTROLLER.up(4), MetaTileEntities.QUANTUM_TANK[0], EnumFacing.NORTH);
                var network = (MetaTileEntityQuantumStorageController) controller;
                network.rebuildNetwork();
                test.assertTrue(network.isPowered(), "Network lost power");
                if (change == Change.FILTER) {
                    // Another inventory poll may have already scanned the new layout before the cover was fitted.
                    bench.getAvailableHandlers();
                    filter(controller, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.IRON_INGOT));
                }
                clickOutput(output, id, player.connection);
                int left = change == Change.TANK ? 0 : 2;
                test.assertEquals(left, oak.getExportItems().getStackInSlot(0).getCount(), "Incorrect source count");
                test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 4 - left),
                        player.inventory.getItemStack()), "Incorrect cursor");
            });
        });
    }
}
