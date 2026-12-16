package gregtech.common.pipelike.itempipe.net;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.CoverHolder;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.TransferMode;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.pipelike.itempipe.net.ItemNetHandlerRoboticArmTest.TestRoboticArm;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemNetHandlerRoboticArmModesTest {

    private static Capability<IItemHandler> previousItemCap;
    private static Capability<CoverHolder> previousCoverCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCaps() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        previousCoverCap = GregtechTileCapabilities.CAPABILITY_COVER_HOLDER;
        if (GregtechTileCapabilities.CAPABILITY_COVER_HOLDER == null) {
            Capability<CoverHolder> cap = Mockito.mock(Capability.class);
            Mockito.when(cap.cast(Mockito.any())).thenAnswer(inv -> inv.getArgument(0));
            GregtechTileCapabilities.CAPABILITY_COVER_HOLDER = cap;
        }
    }

    @AfterAll
    static void tearDownCaps() {
        GregtechTileCapabilities.CAPABILITY_COVER_HOLDER = previousCoverCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    @Test
    void handlesTransferAnyKeepExactAndCountStackVariants() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(10, EnumFacing.NORTH);
        ItemStackHandler dest = new ItemStackHandler(3);
        dest.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        dest.setStackInSlot(1, new ItemStack(Items.DIAMOND, 3));

        TestRoboticArm anyArm = new TestRoboticArm(EnumFacing.NORTH, 10,
                CoverConveyor.ConveyorMode.EXPORT, TransferMode.TRANSFER_ANY);
        assertEquals(2, h.handler.insertOverRobotArm(dest, anyArm, new ItemStack(Items.STICK, 6), false, 4, true).getCount());
        assertEquals(8, dest.getStackInSlot(0).getCount());

        TestRoboticArm keepArm = new TestRoboticArm(EnumFacing.NORTH, 16,
                CoverConveyor.ConveyorMode.EXPORT, TransferMode.KEEP_EXACT);
        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        keepArm.getItemFilterContainer().setFilter(filter);
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK, 12));

        assertEquals(0, ItemNetHandler.countStack(dest, new ItemStack(Items.STICK), null, true));
        assertEquals(8, ItemNetHandler.countStack(dest, new ItemStack(Items.STICK), keepArm, true));
        assertEquals(8, ItemNetHandler.countStack(dest, new ItemStack(Items.STICK), keepArm, false));

        assertEquals(2, h.handler.insertOverRobotArm(dest, keepArm, new ItemStack(Items.STICK, 6), false, 10, false).getCount());
        assertEquals(12, dest.getStackInSlot(0).getCount());
        assertEquals(5, h.handler.insertOverRobotArm(dest, keepArm, new ItemStack(Items.STICK, 5), false, 10, false).getCount());
    }

    @Test
    void routesThroughNeighborImportRoboticArmAndSkipsMismatchedExportMode() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(10, EnumFacing.NORTH);
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.NORTH)).thenReturn(null);
        ItemStackHandler dest = new ItemStackHandler(2);
        dest.setStackInSlot(0, new ItemStack(Items.STICK, 7));

        TestRoboticArm tileArm = new TestRoboticArm(EnumFacing.SOUTH, 10,
                CoverConveyor.ConveyorMode.IMPORT, TransferMode.KEEP_EXACT);
        TileEntity neighbor = Mockito.mock(TileEntity.class);
        CoverHolder holder = Mockito.mock(CoverHolder.class);
        Mockito.when(h.pipe.getNeighbor(EnumFacing.NORTH)).thenReturn(neighbor);
        Mockito.when(neighbor.getCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER, EnumFacing.SOUTH))
                .thenReturn(holder);
        Mockito.when(holder.getCoverAtSide(EnumFacing.SOUTH)).thenReturn(tileArm);

        ItemRoutePath route = h.route(dest, EnumFacing.NORTH);
        assertEquals(5, h.handler.insert(route, new ItemStack(Items.STICK, 8), false).getCount());
        assertEquals(10, dest.getStackInSlot(0).getCount());

        tileArm.setConveyorMode(CoverConveyor.ConveyorMode.EXPORT);
        assertTrue(h.handler.insert(route, new ItemStack(Items.STICK, 5), false).isEmpty());
        assertEquals(15, dest.getStackInSlot(0).getCount());
    }

    @Test
    void transferExactHandlesInvalidCountsZeroQuotaNegativeWindowAndDestFull() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(4, EnumFacing.NORTH);
        ItemStackHandler dest = new ItemStackHandler(1) {
            @Override public int getSlotLimit(int slot) { return 3; }
        };
        TestRoboticArm zeroArm = new TestRoboticArm(EnumFacing.NORTH, 4,
                CoverConveyor.ConveyorMode.EXPORT, TransferMode.TRANSFER_EXACT);
        SimpleItemFilter zeroLimit = new SimpleItemFilter(new ItemStack(Items.PAPER)) {
            @Override public int getTransferLimit(int matchSlot, int transferSize) { return 0; }
        };
        zeroArm.getItemFilterContainer().setFilter(zeroLimit);
        zeroLimit.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK, 1));
        assertEquals(4, h.handler.insertOverRobotArm(dest, zeroArm, new ItemStack(Items.STICK, 4), false, 4, false).getCount());

        TestRoboticArm exact4 = new TestRoboticArm(EnumFacing.NORTH, 4,
                CoverConveyor.ConveyorMode.EXPORT, TransferMode.TRANSFER_EXACT);
        assertEquals(3, h.handler.insertOverRobotArm(dest, exact4, new ItemStack(Items.STICK, 3), false, 4, false).getCount());
        assertEquals(4, h.handler.insertOverRobotArm(dest, exact4, new ItemStack(Items.STICK, 4), false, 0, false).getCount());

        exact4.setExactWindowTick(-1L);
        assertEquals(4, h.handler.insertOverRobotArm(dest, exact4, new ItemStack(Items.STICK, 4), false, 4, false).getCount());
        ItemNetHandler noPipe = new ItemNetHandler(h.net, null, EnumFacing.EAST);
        exact4.setExactWindowTick(0L);
        assertEquals(4, noPipe.insertOverRobotArm(dest, exact4, new ItemStack(Items.STICK, 4), false, 4, false).getCount());
    }

    @Test
    void transferExactHandlesZeroPipeMaxIgnoreLimitSimulateAndBufferedRelease() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(32, EnumFacing.NORTH);
        ItemRoutePath zeroRateRoute = new ItemRoutePath(h.pipe, EnumFacing.NORTH, 1,
                new ItemPipeProperties(1, 0.0f), Collections.emptyList()) {
            @Override public IItemHandler getHandler() { return h.dest; }
        };
        assertEquals(32, h.handler.insert(zeroRateRoute, new ItemStack(Items.STICK, 32), false, true).getCount());

        ItemRoutePath lowRateRoute = h.route(h.dest, EnumFacing.NORTH);
        h.time[0] = 10L;
        h.arm.setExactWindowTick(5L);
        assertEquals(32, h.handler.insert(lowRateRoute, new ItemStack(Items.STICK, 32), true, true).getCount());
        assertEquals(0, h.pipe.getTransferredItems());

        h.arm.buffer(32);
        assertTrue(h.handler.insert(lowRateRoute, new ItemStack(Items.STICK, 32), false, true).isEmpty());
        assertEquals(0, h.arm.getBuffer());
        assertEquals(32, h.dest.getStackInSlot(0).getCount());
        assertEquals(30L, h.arm.getExactWindowTick());

        h.arm.buffer(16);
        h.time[0] = 40L;
        assertTrue(h.handler.insert(lowRateRoute, new ItemStack(Items.STICK, 32), false, false).isEmpty());
        assertEquals(64, h.dest.getStackInSlot(0).getCount());
        assertEquals(60L, h.arm.getExactWindowTick());
    }
}
