package gregtech.common.pipelike.itempipe.net;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.pipenet.tile.PipeCoverableImplementation;
import gregtech.api.unification.material.properties.ItemPipeProperties;
import gregtech.api.util.FacingPos;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverRoboticArm;
import gregtech.common.covers.DistributionMode;
import gregtech.common.covers.TransferMode;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemNetHandlerRoboticArmTest {

    static Item testItem;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
        if (testItem == null) {
            testItem = new Item();
        }
    }

    @Test
    void simulateNeverMutatesBufferOrPipeQuota() {
        TestHarness h = new TestHarness(64, EnumFacing.NORTH);
        ItemStack stack = new ItemStack(testItem, 64);

        for (long tick : new long[] { 0L, 20L, 40L }) {
            h.time[0] = tick;
            assertEquals(64, h.handler.insertItem(0, stack.copy(), true).getCount());
            assertEquals(0, h.arm.getBuffer());
            assertEquals(0L, h.arm.getExactWindowTick());
            assertEquals(0, h.pipe.getTransferredItems());
            assertTrue(h.dest.getStackInSlot(0).isEmpty());
        }
    }

    @Test
    void simulateFirstLowBandwidthExactModeUnblocksAfterElapsedWindows() {
        TestHarness h = new TestHarness(64, EnumFacing.NORTH);
        ItemStack stack = new ItemStack(testItem, 64);

        h.time[0] = 40L;
        assertEquals(64, h.handler.insertItem(0, stack.copy(), true).getCount());
        h.time[0] = 60L;
        assertTrue(h.handler.insertItem(0, stack.copy(), true).isEmpty());
        assertEquals(0, h.arm.getBuffer());
        assertEquals(0L, h.arm.getExactWindowTick());

        assertTrue(h.handler.insertItem(0, stack.copy(), false).isEmpty());
        assertEquals(64, h.dest.getStackInSlot(0).getCount());
        assertEquals(0, h.arm.getBuffer());
        assertEquals(80L, h.arm.getExactWindowTick());
        h.time[0] = 80L;
        assertEquals(64, h.handler.insertItem(0, stack.copy(), true).getCount());
        h.time[0] = 140L;
        assertTrue(h.handler.insertItem(0, stack.copy(), false).isEmpty());
        assertEquals(128, h.dest.getStackInSlot(0).getCount() + h.dest.getStackInSlot(1).getCount());
    }

    @Test
    void sameTickDirectCallsCannotBypassPipeQuotaDuringExactBuffering() {
        TestHarness h = new TestHarness(64, EnumFacing.NORTH);
        ItemStack stack = new ItemStack(testItem, 64);

        for (int slot = 0; slot < 4; slot++) {
            assertEquals(64, h.handler.insertItem(slot, stack.copy(), false).getCount());
        }
        assertEquals(16, h.arm.getBuffer());
        assertEquals(16, h.pipe.getTransferredItems());
        assertEquals(20L, h.arm.getExactWindowTick());
        assertTrue(h.dest.getStackInSlot(0).isEmpty());
    }

    @Test
    void globalRoundRobinRespectsExactQuotaEvenWhenIgnoreLimitProbes() {
        TestHarness h = new TestHarness(64, EnumFacing.NORTH);
        TestRoboticArm sourceConveyor = new TestRoboticArm(EnumFacing.EAST, 64,
                CoverRoboticArm.ConveyorMode.IMPORT, TransferMode.TRANSFER_ANY);
        sourceConveyor.setDistributionMode(DistributionMode.ROUND_ROBIN_GLOBAL);
        Mockito.when(h.covers.getCoverAtSide(EnumFacing.EAST)).thenReturn(sourceConveyor);
        ItemNetHandler roundRobinHandler = new ItemNetHandler(h.net, h.pipe, EnumFacing.EAST);

        ItemStackHandler fallback = new ItemStackHandler(2);
        ItemRoutePath exactPath = h.route(h.dest, EnumFacing.NORTH);
        ItemRoutePath fallbackPath = h.route(fallback, EnumFacing.SOUTH);
        List<ItemRoutePath> routes = Arrays.asList(exactPath, fallbackPath);
        Mockito.when(h.net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST)).thenReturn(routes);

        ItemStack stack = new ItemStack(testItem, 64);
        assertEquals(48, roundRobinHandler.insertItem(0, stack.copy(), false).getCount());
        assertTrue(h.dest.getStackInSlot(0).isEmpty());
        assertEquals(16, fallback.getStackInSlot(0).getCount());
        assertEquals(0, h.pipe.getTransferred().getInt(exactPath.toFacingPos()));

        h.time[0] = 60L;
        fallback.setStackInSlot(0, new ItemStack(testItem, 64));
        fallback.setStackInSlot(1, new ItemStack(testItem, 64));
        assertEquals(64, roundRobinHandler.insertItem(0, stack.copy(), true).getCount());
        h.time[0] = 80L;
        assertTrue(roundRobinHandler.insertItem(0, stack.copy(), false).isEmpty());
        assertEquals(64, h.dest.getStackInSlot(0).getCount());
    }

    static final class TestHarness {

        final long[] time = { 0L };
        private final long[] pipeWindow = { 0L };
        private final long[] lastTransferWindowEnd = { -1L };
        private final int[] transferredCount = { 0 };
        private final Object2IntMap<FacingPos> transferredMap = new Object2IntOpenHashMap<>();
        final PipeCoverableImplementation covers = Mockito.mock(PipeCoverableImplementation.class);
        final ItemPipeNet net = Mockito.mock(ItemPipeNet.class);
        final ItemStackHandler dest = new ItemStackHandler(2);
        final TileEntityItemPipe pipe = Mockito.mock(TileEntityItemPipe.class);
        final TestRoboticArm arm;
        final ItemNetHandler handler;

        TestHarness(int exactRate, EnumFacing targetSide) {
            Mockito.when(pipe.isValidTile()).thenReturn(true);
            Mockito.when(pipe.isNeighborLoaded(Mockito.any())).thenReturn(true);
            Mockito.when(pipe.getWorldTime()).thenAnswer(inv -> time[0]);
            Mockito.when(pipe.getLastTransferWindowEnd()).thenAnswer(inv -> lastTransferWindowEnd[0]);
            Mockito.when(pipe.getTransferred()).thenReturn(transferredMap);
            Mockito.when(pipe.getPipePos()).thenReturn(BlockPos.ORIGIN);
            Mockito.when(pipe.getCoverableImplementation()).thenReturn(covers);
            Mockito.when(pipe.getTransferredItems()).thenAnswer(inv -> { rollPipeWindow(); return transferredCount[0]; });
            Mockito.doAnswer(inv -> {
                rollPipeWindow();
                int amt = inv.getArgument(0, Integer.class);
                transferredCount[0] += amt;
                if (amt > 0) {
                    lastTransferWindowEnd[0] = pipeWindow[0] + 20L;
                }
                return null;
            }).when(pipe).addTransferredItems(Mockito.anyInt());
            this.arm = new TestRoboticArm(targetSide, exactRate, CoverConveyor.ConveyorMode.EXPORT,
                    TransferMode.TRANSFER_EXACT);
            Mockito.when(covers.getCoverAtSide(targetSide)).thenReturn(arm);
            this.handler = new ItemNetHandler(net, pipe, EnumFacing.EAST);
            Mockito.when(net.getNetData(BlockPos.ORIGIN, EnumFacing.EAST))
                    .thenReturn(Collections.singletonList(route(dest, targetSide)));
        }

        private void rollPipeWindow() {
            long dif = time[0] - pipeWindow[0];
            if (dif >= 20L || dif < 0L) { transferredCount[0] = 0; pipeWindow[0] = time[0]; }
        }

        ItemRoutePath route(IItemHandler target, EnumFacing face) {
            return new ItemRoutePath(pipe, face, 1, new ItemPipeProperties(1, 0.25F), Collections.emptyList()) {
                @Override public IItemHandler getHandler() { return target; }
                @Override public FacingPos toFacingPos() { return new FacingPos(BlockPos.ORIGIN, face); }
            };
        }
    }

    static final class TestRoboticArm extends CoverRoboticArm {

        TestRoboticArm(EnumFacing side, int exactRate, CoverConveyor.ConveyorMode conveyorMode,
                       TransferMode mode) {
            super(new CoverDefinition(new ResourceLocation("gregtech", "test_arm"), (d, v, s) -> null,
                    ItemStack.EMPTY), Mockito.mock(CoverableView.class), side, 1, 64);
            this.conveyorMode = conveyorMode;
            this.transferMode = mode;
            this.itemFilterContainer.setMaxTransferSize(mode.maxStackSize);
            this.itemFilterContainer.setTransferSize(exactRate);
            this.exactWindowTick = 0L;
        }

        @Override public <T> T getCapability(Capability<T> cap, T def) { return def; }
    }
}
