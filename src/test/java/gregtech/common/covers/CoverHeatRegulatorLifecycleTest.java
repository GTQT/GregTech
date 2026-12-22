package gregtech.common.covers;

import gregtech.api.capability.IHeatable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.pipenet.tile.PipeCoverableImplementation;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator.RedstoneMode;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.function.Consumer;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_COVER_MODE;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class CoverHeatRegulatorLifecycleTest {

    private static final BlockPos POS = new BlockPos(8, 64, 8);
    private static final CoverDefinition REGULATOR = new CoverDefinition(
            new ResourceLocation("gregtech", "test_regulator_load"), CoverHeatRegulator::new, ItemStack.EMPTY);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload event = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(event);
        TaskScheduler.onWorldUnload(event);
    }

    @Test
    void poweredHatchStopsLowAndPassesHighBeforeScheduledInputRead() {
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, POS, WEST, false);
        CoverHeatRegulator cover = new CoverHeatRegulator(REGULATOR, hatch, WEST);
        hatch.addCover(WEST, cover);
        cover.setRedstoneMode(RedstoneMode.LOW);
        world.putState(POS.west(), Blocks.REDSTONE_BLOCK.getDefaultState());
        hatch.onLoad();
        IHeatable input = hatch.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        assertEquals(0, hatch.getInputRedstoneSignal(WEST, true));
        assertEquals(0, input.transferHeat(10, 600));
        assertEquals(0, input.getHeatStored());
        assertEquals(ThermalStatus.REDSTONE_OFF, cover.getThermalStatus(0));
        cover.setRedstoneMode(RedstoneMode.HIGH);
        assertEquals(10, input.transferHeat(10, 600));
        assertEquals(10, cover.getLastPassedHu(0));
    }

    @Test
    void poweredPipeRejectsHeatOnTheLoadTickBeforeItsInputCacheIsReady() {
        MetaTileEntityHeatHatch sink = placeHeatHatch(world, POS.east(), WEST, false);
        TestConductor pipe = placeConductor(world, POS, 100, WEST, EAST);
        PipeCoverableImplementation host = pipe.getCoverableImplementation();
        CoverHeatRegulator cover = new CoverHeatRegulator(REGULATOR, host, WEST);
        host.addCover(WEST, cover);
        cover.setRedstoneMode(RedstoneMode.LOW);
        world.putState(POS.west(), Blocks.REDSTONE_BLOCK.getDefaultState());
        pipe.onLoad();
        IHeatable inlet = pipe.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        assertEquals(0, host.getInputRedstoneSignal(WEST, true));
        assertEquals(0, inlet.transferHeat(10, 600));
        assertEquals(100, pipe.remainingTransferHu());
        assertEquals(0, sink.getCapability(CAPABILITY_HEAT_CONTAINER, WEST).getHeatStored());
        assertEquals(0, cover.getLastPassedHu(0));
        cover.setRedstoneMode(RedstoneMode.HIGH);
        assertEquals(10, inlet.transferHeat(10, 600));
    }

    @Test
    void replacementPipeReadsLivePowerWhileTheTransferredCoverHasAnEmptyCache() {
        TestConductor pipe = placeConductor(world, POS, 100, WEST);
        PipeCoverableImplementation original = pipe.getCoverableImplementation();
        CoverHeatRegulator cover = new CoverHeatRegulator(REGULATOR, original, WEST);
        original.addCover(WEST, cover);
        cover.setRedstoneMode(RedstoneMode.LOW);
        world.putState(POS.west(), Blocks.REDSTONE_BLOCK.getDefaultState());
        original.updateInputRedstoneSignals();
        assertEquals(15, original.getInputRedstoneSignal(WEST, true));
        PipeCoverableImplementation replacement = new PipeCoverableImplementation(pipe);
        original.transferDataTo(replacement);
        CoverHeatRegulator restored = (CoverHeatRegulator) replacement.getCoverAtSide(WEST);
        assertEquals(0, replacement.getInputRedstoneSignal(WEST, true));
        assertEquals(RedstoneMode.LOW, restored.getRedstoneMode());
        assertFalse(restored.isPassAllowed());
        assertEquals(0, restored.filterHeatOffer(10, 600, 0, false));
    }

    @Test
    void runtimeModeUpdatesReachTrackingClientAndOnlyRedrawOnConnectivityChanges() {
        CoverableView client = host(new QueuedUnloadTestWorld(true), POS);
        CoverHeatRegulator remote = new CoverHeatRegulator(REGULATOR, client, WEST);
        doThrow(AssertionError.class).when(client).writeCoverData(any(), eq(UPDATE_COVER_MODE), any());
        int[] renders = { 0 };
        doAnswer(call -> { renders[0]++; return null; }).when(client).scheduleRenderUpdate();
        CoverableView server = host(world, POS);
        CoverHeatRegulator local = new CoverHeatRegulator(REGULATOR, server, WEST);
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            doAnswer(call -> {
                call.<Consumer<PacketBuffer>>getArgument(2).accept(packet);
                return null;
            }).when(server).writeCoverData(same(local), eq(UPDATE_COVER_MODE), any());
            for (RedstoneMode mode : new RedstoneMode[] { RedstoneMode.HIGH, RedstoneMode.LOW, RedstoneMode.IGNORE }) {
                local.setRedstoneMode(mode);
                assertEquals(1, packet.readableBytes());
                remote.readCustomData(UPDATE_COVER_MODE, packet);
                assertEquals(0, packet.readableBytes());
                assertEquals(mode, remote.getRedstoneMode());
                assertEquals(mode == RedstoneMode.IGNORE ? 2 : 1, renders[0]);
            }
            remote.setRedstoneMode(RedstoneMode.HIGH);
        } finally {
            packet.release();
        }
    }

    @Test
    void onlyConnectionTransitionsNotifyNeighborsAndNeverObservers() {
        for (BlockPos pos : new BlockPos[] { POS, new BlockPos(8, 64, 0) }) {
            CoverHeatRegulator cover = new CoverHeatRegulator(REGULATOR, host(world, pos), WEST);
            Neighbor neighbor = new Neighbor();
            world.putState(pos.west(), neighbor.getDefaultState());
            cover.setRedstoneMode(RedstoneMode.HIGH);
            assertEquals(1, neighbor.notifications);
            cover.setRedstoneMode(RedstoneMode.LOW);
            assertEquals(1, neighbor.notifications);
            cover.setRedstoneMode(RedstoneMode.IGNORE);
            assertEquals(2, neighbor.notifications);
            assertEquals(0, neighbor.observations);
            assertFalse(world.serverChunks.chunkExists(0, -1));
        }
    }

    private static CoverableView host(QueuedUnloadTestWorld world, BlockPos pos) {
        world.putState(pos, Blocks.STONE.getDefaultState());
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(world);
        when(view.getPos()).thenReturn(pos);
        return view;
    }

    private static final class Neighbor extends Block {
        int notifications, observations;
        Neighbor() { super(Material.IRON); }
        @Override
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block changed, BlockPos from) {
            notifications++;
        }

        @Override
        public void observedNeighborChange(IBlockState state, World world, BlockPos pos, Block changed, BlockPos from) {
            observations++;
        }
    }
}
