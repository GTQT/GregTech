package gregtech.common.pipelike.itempipe.net;

import gregtech.api.util.GTTransferUtils;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.DistributionMode;
import gregtech.common.covers.TransferMode;
import gregtech.common.pipelike.itempipe.net.ItemNetHandlerRoboticArmTest.TestRoboticArm;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemNetHandlerRoundRobinTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void setUpCap() { previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability(); }

    @AfterAll
    static void tearDownCap() { ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap); }

    private static ItemStackHandler limitedHandler(int maxCapacity) {
        return new ItemStackHandler(1) {
            @Override public int getSlotLimit(int slot) { return maxCapacity; }
        };
    }

    @Test
    void prioRoundRobinHandlesEmptySingleSmallSpilloverAndSecondPass() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(Collections.emptyList());
        assertEquals(6, h.handler.insertRoundRobin(new ItemStack(Items.STICK, 6), false, false).getCount());

        ItemStackHandler single = new ItemStackHandler(1);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST))
                .thenReturn(Collections.singletonList(h.route(single, EnumFacing.WEST)));
        assertTrue(h.handler.insertRoundRobin(new ItemStack(Items.STICK, 4), false, false).isEmpty());
        assertEquals(4, single.getStackInSlot(0).getCount());

        ItemStackHandler capB = limitedHandler(1);
        ItemStackHandler capC = limitedHandler(10);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(Arrays.asList(
                h.route(limitedHandler(0), EnumFacing.WEST),
                h.route(limitedHandler(0), EnumFacing.NORTH),
                h.route(capC, EnumFacing.UP)));
        assertTrue(h.handler.insertRoundRobin(new ItemStack(Items.STICK, 1), false, false).isEmpty());
        assertEquals(1, capC.getStackInSlot(0).getCount());

        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(Arrays.asList(
                h.route(limitedHandler(0), EnumFacing.WEST), h.route(capB, EnumFacing.SOUTH), h.route(capC, EnumFacing.UP)));
        assertTrue(h.handler.insertRoundRobin(new ItemStack(Items.STICK, 6), false, false).isEmpty());
        assertEquals(1, capB.getStackInSlot(0).getCount());
        assertEquals(6, capC.getStackInSlot(0).getCount());
    }

    @Test
    void prioRoundRobinPropagatesContractViolationAfterPartialInsertion() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        ItemStackHandler good = limitedHandler(10);
        ItemStackHandler bad = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return new ItemStack(Items.DIAMOND, 1);
            }
        };
        TestRoboticArm prioConv = new TestRoboticArm(EnumFacing.EAST, 64,
                CoverConveyor.ConveyorMode.IMPORT, TransferMode.TRANSFER_ANY);
        prioConv.setDistributionMode(DistributionMode.ROUND_ROBIN_PRIO);
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.EAST)).thenReturn(prioConv);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(
                Arrays.asList(h.route(good, EnumFacing.WEST), h.route(bad, EnumFacing.SOUTH)));

        GTTransferUtils.ItemInsertResult res = h.handler.insertItemDetailed(new ItemStack(Items.STICK, 4), false);

        assertTrue(res.contractViolated);
        assertEquals(2, res.confirmedInserted);
        assertTrue(res.remainder.isEmpty());
    }

    @Test
    void globalRoundRobinSortsUnsortedHistoryEvensStepsAndCopiesSimulationState() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        ItemStackHandler invHigh = limitedHandler(16), invLow = limitedHandler(10), invMid = limitedHandler(16);
        ItemRoutePath rHigh = h.route(invHigh, EnumFacing.WEST);
        ItemRoutePath rLow = h.route(invLow, EnumFacing.SOUTH);
        ItemRoutePath rMid = h.route(invMid, EnumFacing.UP);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(Arrays.asList(rHigh, rLow, rMid));
        h.pipe.getTransferred().put(rHigh.toFacingPos(), 10);
        h.pipe.getTransferred().put(rLow.toFacingPos(), 2);
        h.pipe.getTransferred().put(rMid.toFacingPos(), 6);
        assertTrue(h.handler.insertItem(0, new ItemStack(Items.STICK, 4), true).isEmpty());

        TestRoboticArm conv = new TestRoboticArm(EnumFacing.EAST, 64,
                CoverConveyor.ConveyorMode.IMPORT, TransferMode.TRANSFER_ANY);
        conv.setDistributionMode(DistributionMode.ROUND_ROBIN_GLOBAL);
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.EAST)).thenReturn(conv);
        assertTrue(h.handler.insertItem(0, new ItemStack(Items.STICK, 11), true).isEmpty());
        assertTrue(invLow.getStackInSlot(0).isEmpty());
        assertTrue(h.handler.insertItem(0, new ItemStack(Items.STICK, 11), false).isEmpty());
        assertEquals(8, invLow.getStackInSlot(0).getCount());
        assertEquals(3, invMid.getStackInSlot(0).getCount());
        assertEquals(0, invHigh.getStackInSlot(0).getCount());
        assertEquals(8, h.pipe.getTransferred().getInt(rLow.toFacingPos()));
        assertEquals(7, h.pipe.getTransferred().getInt(rMid.toFacingPos()));
        assertEquals(8, h.pipe.getTransferred().getInt(rHigh.toFacingPos()));
    }

    @Test
    void globalRoundRobinHandlesAllFullMaxIntMinAndRealContractViolation() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(
                Arrays.asList(h.route(limitedHandler(0), EnumFacing.WEST), h.route(limitedHandler(0), EnumFacing.SOUTH)));
        assertEquals(5, h.handler.insertRoundRobin(new ItemStack(Items.STICK, 5), false, true).getCount());

        ItemStackHandler ok = limitedHandler(10);
        ItemStackHandler badReal = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return sim ? ItemStack.EMPTY : new ItemStack(Items.DIAMOND, 1);
            }
        };
        ItemRoutePath rOk = h.route(ok, EnumFacing.WEST);
        ItemRoutePath rBad = h.route(badReal, EnumFacing.SOUTH);
        h.pipe.getTransferred().put(rOk.toFacingPos(), Integer.MAX_VALUE);
        h.pipe.getTransferred().put(rBad.toFacingPos(), Integer.MAX_VALUE);
        TestRoboticArm conv = new TestRoboticArm(EnumFacing.EAST, 64,
                CoverConveyor.ConveyorMode.IMPORT, TransferMode.TRANSFER_ANY);
        conv.setDistributionMode(DistributionMode.ROUND_ROBIN_GLOBAL);
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.EAST)).thenReturn(conv);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(Arrays.asList(rOk, rBad));

        GTTransferUtils.ItemInsertResult res = h.handler.insertItemDetailed(new ItemStack(Items.STICK, 4), false);
        assertTrue(res.contractViolated);
        assertEquals(2, res.confirmedInserted);
        assertTrue(res.remainder.isEmpty());
        assertEquals(2, h.pipe.getTransferred().getInt(rOk.toFacingPos()));
    }

    @Property(tries = 120)
    void itemTransferConservesCountAcrossAllDistributionModes(
            @ForAll @IntRange(min = 1, max = 16) int count,
            @ForAll @IntRange(min = 0, max = 12) int capA,
            @ForAll @IntRange(min = 0, max = 12) int capB,
            @ForAll DistributionMode mode) {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        TestRoboticArm conv = new TestRoboticArm(EnumFacing.EAST, 64,
                CoverConveyor.ConveyorMode.IMPORT, TransferMode.TRANSFER_ANY);
        conv.setDistributionMode(mode);
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.EAST)).thenReturn(conv);
        ItemStackHandler destA = limitedHandler(capA);
        ItemStackHandler destB = limitedHandler(capB);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST))
                .thenReturn(Arrays.asList(h.route(destA, EnumFacing.WEST), h.route(destB, EnumFacing.SOUTH)));

        GTTransferUtils.ItemInsertResult res = h.handler.insertItemDetailed(new ItemStack(Items.STICK, count), false);
        int stored = destA.getStackInSlot(0).getCount() + destB.getStackInSlot(0).getCount();
        assertEquals(stored, res.confirmedInserted);
        assertEquals(count, res.confirmedInserted + res.remainder.getCount());
        assertEquals(Math.min(count, capA + capB), stored);
    }
}
