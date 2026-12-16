package gregtech.common.pipelike.itempipe.net;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.CoverHolder;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.DistributionMode;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.TransferMode;
import gregtech.common.pipelike.itempipe.net.ItemNetHandlerRoboticArmTest.TestRoboticArm;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemNetHandlerRoutingTest {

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
    void exposesAccessorsAndRejectsEmptyInvalidOrBlockedInputs() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        ItemPipeNet otherNet = Mockito.mock(ItemPipeNet.class);
        TileEntityItemPipe otherPipe = Mockito.mock(TileEntityItemPipe.class);
        ItemNetHandler handler = new ItemNetHandler(h.net, h.pipe, EnumFacing.EAST);

        assertEquals(1, handler.getSlots());
        assertEquals(64, handler.getSlotLimit(0));
        assertTrue(handler.getStackInSlot(0).isEmpty());
        assertTrue(handler.extractItem(0, 16, false).isEmpty());
        assertSame(h.net, handler.getNet());
        assertEquals(EnumFacing.EAST, handler.getFacing());
        assertTrue(handler.insertItem(0, ItemStack.EMPTY, false).isEmpty());

        handler.updateNetwork(null);
        assertEquals(4, handler.insertItem(0, new ItemStack(Items.STICK, 4), false).getCount());
        handler.updateNetwork(otherNet);
        assertSame(otherNet, handler.getNet());
        handler.updatePipe(null);
        assertEquals(4, handler.insertItem(0, new ItemStack(Items.STICK, 4), false).getCount());

        handler.updatePipe(otherPipe);
        Mockito.when(otherPipe.isInvalid()).thenReturn(true);
        assertEquals(4, handler.insertItem(0, new ItemStack(Items.STICK, 4), false).getCount());
        Mockito.when(otherPipe.isInvalid()).thenReturn(false);
        Mockito.when(otherPipe.isFaceBlocked(EnumFacing.EAST)).thenReturn(true);
        assertEquals(4, handler.insertItem(0, new ItemStack(Items.STICK, 4), false).getCount());
    }

    @Test
    void abortsOnDualConveyorsOrRejectedNeighborFilterAndDispatchesTileConveyor() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        TestRoboticArm pipeConv = new TestRoboticArm(EnumFacing.EAST, 64,
                CoverConveyor.ConveyorMode.IMPORT, TransferMode.TRANSFER_ANY);
        TestRoboticArm tileConv = new TestRoboticArm(EnumFacing.WEST, 64,
                CoverConveyor.ConveyorMode.EXPORT, TransferMode.TRANSFER_ANY);
        tileConv.setDistributionMode(DistributionMode.ROUND_ROBIN_PRIO);
        CoverItemFilter reject = ItemHandlerTestSupport.filterCover(ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND);
        CoverHolder holder = wireNeighborCoverHolder(h, EnumFacing.EAST, EnumFacing.WEST);
        ItemStackHandler destA = new ItemStackHandler(1);
        ItemStackHandler destB = new ItemStackHandler(1);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST))
                .thenReturn(Arrays.asList(h.route(destA, EnumFacing.WEST), h.route(destB, EnumFacing.SOUTH)));

        Mockito.when(h.covers.getCoverAtSide(EnumFacing.EAST)).thenReturn(pipeConv);
        Mockito.when(holder.getCoverAtSide(EnumFacing.WEST)).thenReturn(tileConv);
        assertEquals(4, h.handler.insertItem(0, new ItemStack(Items.STICK, 4), false).getCount());

        Mockito.when(h.covers.getCoverAtSide(EnumFacing.EAST)).thenReturn(null);
        Mockito.when(holder.getCoverAtSide(EnumFacing.WEST)).thenReturn(reject);
        assertEquals(4, h.handler.insertItem(0, new ItemStack(Items.STICK, 4), false).getCount());

        Mockito.when(holder.getCoverAtSide(EnumFacing.WEST)).thenReturn(tileConv);
        assertTrue(h.handler.insertItem(0, new ItemStack(Items.STICK, 4), false).isEmpty());
        assertEquals(2, destA.getStackInSlot(0).getCount());
        assertEquals(2, destB.getStackInSlot(0).getCount());
    }

    @Test
    void fallsBackToInsertFirstWhenConveyorDirectionDoesNotMatch() {
        ItemNetHandlerRoboticArmTest.TestHarness h = new ItemNetHandlerRoboticArmTest.TestHarness(64, EnumFacing.NORTH);
        TestRoboticArm tileConv = new TestRoboticArm(EnumFacing.WEST, 64,
                CoverConveyor.ConveyorMode.IMPORT, TransferMode.TRANSFER_ANY);
        tileConv.setDistributionMode(DistributionMode.ROUND_ROBIN_PRIO);
        CoverHolder holder = wireNeighborCoverHolder(h, EnumFacing.EAST, EnumFacing.WEST);
        Mockito.when(holder.getCoverAtSide(EnumFacing.WEST)).thenReturn(tileConv);
        ItemStackHandler destA = new ItemStackHandler(1);
        ItemStackHandler destB = new ItemStackHandler(1);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST))
                .thenReturn(Arrays.asList(h.route(destA, EnumFacing.WEST), h.route(destB, EnumFacing.SOUTH)));

        assertTrue(h.handler.insertItem(0, new ItemStack(Items.STICK, 4), false).isEmpty());
        assertEquals(4, destA.getStackInSlot(0).getCount());
        assertTrue(destB.getStackInSlot(0).isEmpty());
    }

    private static CoverHolder wireNeighborCoverHolder(ItemNetHandlerRoboticArmTest.TestHarness h,
                                                       EnumFacing side, EnumFacing opposite) {
        TileEntity neighbor = Mockito.mock(TileEntity.class);
        CoverHolder holder = Mockito.mock(CoverHolder.class);
        Mockito.when(h.pipe.getNeighbor(side)).thenReturn(neighbor);
        Mockito.when(neighbor.getCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER, opposite)).thenReturn(holder);
        return holder;
    }
}
