package gregtech.api.mui.sync;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.FluidSyncTestFixtures;
import gregtech.testutil.FluidSyncTestFixtures.FluidSlotRig;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.Item;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static gregtech.api.mui.sync.GTFluidSyncHandler.TRY_CLICK_CONTAINER;
import static gregtech.testutil.FluidSyncTestFixtures.bucketStack;
import static gregtech.testutil.FluidSyncTestFixtures.fluidAmount;
import static gregtech.testutil.FluidSyncTestFixtures.fluidCell;
import static gregtech.testutil.FluidSyncTestFixtures.mouseBuf;
import static gregtech.testutil.FluidSyncTestFixtures.partialDrainTank;
import static gregtech.testutil.FluidSyncTestFixtures.partialFillTank;
import static gregtech.testutil.FluidSyncTestFixtures.totalFluid;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTFluidSyncHandlerConservationTest {

    private static IModuleManager previousModuleManager;
    private static Item consumableItem;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        consumableItem = FluidSyncTestFixtures.registerFluidHandlerItem("test_consumable_conservation",
                s -> new FluidHandlerItemStack.Consumable(s, 1000));
    }

    @AfterAll
    static void tearDown() { RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager); }

    @Test
    void fullWaterBucketPartialCommitRollsBackTankAndConservesTotal() {
        FluidTank tank = partialFillTank(500);
        FluidSlotRig rig = new FluidSlotRig(tank, bucketStack(FluidRegistry.WATER, 1), 0);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(0, tank.getFluidAmount());
        assertEquals(1000, fluidAmount(rig.player.inventory.getItemStack(), FluidRegistry.WATER));
        assertEquals(0, rig.setCursorCalls);
        assertEquals(0, rig.soundCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void emptyBucketPartialDrainRollsBackTankAndConservesTotal() {
        FluidTank tank = partialDrainTank(1000, 500);
        FluidSlotRig rig = new FluidSlotRig(tank, bucketStack(null, 1), 0);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1000, tank.getFluidAmount());
        assertNull(FluidUtil.getFluidContained(rig.player.inventory.getItemStack()));
        assertEquals(0, rig.setCursorCalls);
        assertEquals(0, rig.soundCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void threeFullCellsPartialCommitSettlesWholeAndPartialCellWithExactTotal() {
        FluidTank tank = partialFillTank(1500);
        FluidSlotRig rig = new FluidSlotRig(tank, fluidCell(FluidRegistry.WATER, 3), 2);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1500, tank.getFluidAmount());
        assertEquals(1000, fluidAmount(rig.player.inventory.getItemStack(), FluidRegistry.WATER));
        assertEquals(1, rig.player.inventory.getItemStack().getCount());
        assertNull(FluidUtil.getFluidContained(rig.player.inventory.mainInventory.get(0)));
        assertEquals(1, rig.player.inventory.mainInventory.get(0).getCount());
        assertEquals(500, fluidAmount(rig.player.inventory.mainInventory.get(1), FluidRegistry.WATER));
        assertEquals(1, rig.setCursorCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void twoFullCellsPartialCommitLeavesHalfCellOnCursorWithExactTotal() {
        FluidTank tank = partialFillTank(1500);
        FluidSlotRig rig = new FluidSlotRig(tank, fluidCell(FluidRegistry.WATER, 2), 1);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1500, tank.getFluidAmount());
        assertEquals(1, rig.player.inventory.getItemStack().getCount());
        assertEquals(500, fluidAmount(rig.player.inventory.getItemStack(), FluidRegistry.WATER));
        assertEquals(1, rig.player.inventory.mainInventory.get(0).getCount());
        assertNull(FluidUtil.getFluidContained(rig.player.inventory.mainInventory.get(0)));
        assertEquals(1, rig.setCursorCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void threeEmptyCellsPartialDrainSettlesWholeAndPartialCellWithExactTotal() {
        FluidTank tank = partialDrainTank(3000, 1500);
        FluidSlotRig rig = new FluidSlotRig(tank, fluidCell(null, 3), 2);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1500, tank.getFluidAmount());
        assertEquals(1, rig.player.inventory.getItemStack().getCount());
        assertNull(FluidUtil.getFluidContained(rig.player.inventory.getItemStack()));
        assertEquals(1000, fluidAmount(rig.player.inventory.mainInventory.get(0), FluidRegistry.WATER));
        assertEquals(500, fluidAmount(rig.player.inventory.mainInventory.get(1), FluidRegistry.WATER));
        assertEquals(1, rig.setCursorCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void threeFullBucketsPartialCommitRollsBackRemainderAndConservesTotal() {
        FluidTank tank = partialFillTank(1500);
        FluidSlotRig rig = new FluidSlotRig(tank, bucketStack(FluidRegistry.WATER, 3), 1);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1000, tank.getFluidAmount());
        assertEquals(2, rig.player.inventory.getItemStack().getCount());
        assertEquals(2000, fluidAmount(rig.player.inventory.getItemStack(), FluidRegistry.WATER));
        assertEquals(1, rig.player.inventory.mainInventory.get(0).getCount());
        assertNull(FluidUtil.getFluidContained(rig.player.inventory.mainInventory.get(0)));
        assertEquals(1, rig.setCursorCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void threeEmptyBucketsPartialDrainRollsBackRemainderAndConservesTotal() {
        FluidTank tank = partialDrainTank(3000, 1500);
        FluidSlotRig rig = new FluidSlotRig(tank, bucketStack(null, 3), 1);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, tank.getFluidAmount());
        assertEquals(2, rig.player.inventory.getItemStack().getCount());
        assertNull(FluidUtil.getFluidContained(rig.player.inventory.getItemStack()));
        assertEquals(1000, fluidAmount(rig.player.inventory.mainInventory.get(0), FluidRegistry.WATER));
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void consumableThreeStackPartialCommitAndFullInventoryDropConserveTotal() {
        FluidTank tank = partialFillTank(1500);
        FluidSlotRig rig = new FluidSlotRig(tank, fluidCell(consumableItem, FluidRegistry.WATER, 3), 0);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1500, tank.getFluidAmount());
        assertEquals(1, rig.player.inventory.getItemStack().getCount());
        assertEquals(1000, fluidAmount(rig.player.inventory.getItemStack(), FluidRegistry.WATER));
        assertEquals(1, rig.player.capturedDrops.size());
        assertEquals(500, fluidAmount(rig.player.capturedDrops.get(0).getItem(), FluidRegistry.WATER));
        assertEquals(1, rig.setCursorCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void brokenDrainContainerPromiseRollsBackTankAndPreservesCursor() {
        FluidTank tank = new FluidTank(new FluidStack(FluidRegistry.WATER, 2000), 4000);
        Item lying = FluidSyncTestFixtures.registerFluidHandlerItem("test_lying_fill_conservation",
                s -> new FluidHandlerItemStack(s, 1000) {
                    @Override public int fill(FluidStack r, boolean doFill) { return doFill ? 0 : super.fill(r, false); }
                });
        FluidSlotRig rig = new FluidSlotRig(tank, fluidCell(lying, null, 2), 1);
        int before = totalFluid(tank, rig.player, FluidRegistry.WATER);
        rig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(2000, tank.getFluidAmount());
        assertEquals(2, rig.player.inventory.getItemStack().getCount());
        assertTrue(rig.player.inventory.mainInventory.get(0).isEmpty());
        assertEquals(0, rig.setCursorCalls);
        assertEquals(0, rig.soundCalls);
        assertEquals(before, totalFluid(tank, rig.player, FluidRegistry.WATER));
    }

    @Test
    void oneWayTanksStillRollBackPartialBucketTransfersViaInternalRollback() {
        FluidTank fillOnly = partialFillTank(500);
        fillOnly.setCanDrain(false);
        FluidSlotRig fillRig = new FluidSlotRig(fillOnly, bucketStack(FluidRegistry.WATER, 1), 0);
        int beforeFill = totalFluid(fillOnly, fillRig.player, FluidRegistry.WATER);
        fillRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(0, fillOnly.getFluidAmount());
        assertEquals(beforeFill, totalFluid(fillOnly, fillRig.player, FluidRegistry.WATER));
        FluidTank drainOnly = partialDrainTank(1000, 500);
        drainOnly.setCanFill(false);
        FluidSlotRig drainRig = new FluidSlotRig(drainOnly, bucketStack(null, 1), 0);
        int beforeDrain = totalFluid(drainOnly, drainRig.player, FluidRegistry.WATER);
        drainRig.handler.readOnServer(TRY_CLICK_CONTAINER, mouseBuf(0));
        assertEquals(1000, drainOnly.getFluidAmount());
        assertEquals(beforeDrain, totalFluid(drainOnly, drainRig.player, FluidRegistry.WATER));
    }
}
