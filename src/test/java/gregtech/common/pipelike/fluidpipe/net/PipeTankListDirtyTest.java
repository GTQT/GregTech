package gregtech.common.pipelike.fluidpipe.net;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.pipelike.fluidpipe.tile.TileEntityFluidPipeTickable;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PipeTankListDirtyTest {

    private static IModuleManager prevModuleManager;
    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void registerFluids() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_pipe_dirty_water");
        oil = RecipeUnitTestFixtures.testFluid("gt_unit_pipe_dirty_oil");
    }

    @AfterAll
    static void restoreStatics() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void executedFillMarksChunkDirtyWithoutNeighborOrClientStorms() {
        DirtyProbeWorld world = new DirtyProbeWorld(false);
        ProbeFluidPipe pipe = new ProbeFluidPipe(world, 500, false);
        FluidTank t0 = new FluidTank(500);
        t0.setFluid(new FluidStack(oil, 0));
        FluidTank t1 = new FluidTank(500);
        PipeTankList list = new PipeTankList(pipe, EnumFacing.NORTH, t0, t1);

        assertEquals(200, list.fill(new FluidStack(water, 200), true));
        assertEquals(water, t0.getFluid().getFluid());
        assertEquals(1, world.chunkDirtyCalls);
        assertEquals(300, list.fill(new FluidStack(water, 400), true));
        assertEquals(2, world.chunkDirtyCalls);
        assertEquals(150, list.fill(new FluidStack(oil, 150), true));
        assertEquals(3, world.chunkDirtyCalls);
        assertEquals(0, world.comparatorCalls);
        assertEquals(0, world.blockUpdateCalls);
    }

    @Test
    void simulatedAndZeroDeltaFillsNeverMarkChunkDirty() {
        DirtyProbeWorld world = new DirtyProbeWorld(false);
        ProbeFluidPipe open = new ProbeFluidPipe(world, 500, false);
        ProbeFluidPipe blocked = new ProbeFluidPipe(world, 500, true);
        ProbeFluidPipe zeroCap = new ProbeFluidPipe(world, 0, false);
        PipeTankList list = new PipeTankList(open, EnumFacing.EAST, new FluidTank(new FluidStack(water, 500), 500));
        PipeTankList emptyList = new PipeTankList(open, EnumFacing.EAST, new FluidTank(500));

        assertEquals(200, emptyList.fill(new FluidStack(water, 200), false));
        assertEquals(0, list.fill(new FluidStack(water, 100), true));
        assertEquals(0, list.fill(new FluidStack(oil, 100), true));
        assertEquals(0, list.fill(null, true));
        assertEquals(0, list.fill(new FluidStack(water, 0), true));
        assertEquals(0, new PipeTankList(blocked, EnumFacing.WEST, new FluidTank(500))
                .fill(new FluidStack(water, 100), true));
        assertEquals(0, new PipeTankList(zeroCap, EnumFacing.WEST, new FluidTank(500))
                .fill(new FluidStack(water, 100), true));
        assertEquals(0, world.chunkDirtyCalls);
    }

    @Test
    void executedDrainMarksChunkDirtyWhileSimulatedZeroAndNullStayClean() {
        DirtyProbeWorld world = new DirtyProbeWorld(false);
        ProbeFluidPipe pipe = new ProbeFluidPipe(world, 500, false);
        FluidTank zeroRemnant = new FluidTank(500);
        zeroRemnant.setFluid(new FluidStack(oil, 0));
        FluidTank loaded = new FluidTank(new FluidStack(water, 300), 500);
        PipeTankList list = new PipeTankList(pipe, EnumFacing.UP, zeroRemnant, loaded);
        PipeTankList nullList = new PipeTankList(pipe, EnumFacing.UP, (FluidTank[]) null);

        assertEquals(100, list.drain(100, false).amount);
        assertEquals(100, list.drain(new FluidStack(water, 100), false).amount);
        assertNull(list.drain(0, true));
        assertNull(list.drain(new FluidStack(oil, 50), true));
        assertNull(nullList.drain(50, true));
        assertNull(nullList.drain(new FluidStack(water, 50), true));
        assertEquals(0, world.chunkDirtyCalls);

        assertEquals(120, list.drain(120, true).amount);
        assertEquals(1, world.chunkDirtyCalls);
        assertEquals(180, list.drain(new FluidStack(water, 200), true).amount);
        assertEquals(2, world.chunkDirtyCalls);
        assertNull(list.drain(50, true));
        assertEquals(2, world.chunkDirtyCalls);
    }

    @Test
    void clientWorldNeverMarksChunkDirtyOnFillOrDrain() {
        DirtyProbeWorld clientWorld = new DirtyProbeWorld(true);
        ProbeFluidPipe pipe = new ProbeFluidPipe(clientWorld, 500, false);
        PipeTankList list = new PipeTankList(pipe, EnumFacing.SOUTH, new FluidTank(500));

        assertEquals(250, list.fill(new FluidStack(water, 250), true));
        assertEquals(100, list.drain(100, true).amount);
        assertEquals(100, list.drain(new FluidStack(water, 100), true).amount);
        assertEquals(0, clientWorld.chunkDirtyCalls);
    }

    @Property
    void dirtyCallCountMatchesPositiveExecutedMutations(
            @ForAll @IntRange(min = 1, max = 500) int capacity,
            @ForAll @IntRange(min = 1, max = 700) int offer,
            @ForAll @IntRange(min = 1, max = 700) int drainReq,
            @ForAll boolean doFill,
            @ForAll boolean doDrain) {
        registerFluids();
        try {
            DirtyProbeWorld world = new DirtyProbeWorld(false);
            ProbeFluidPipe pipe = new ProbeFluidPipe(world, capacity, false);
            PipeTankList list = new PipeTankList(pipe, EnumFacing.WEST, new FluidTank(capacity));
            int filled = list.fill(new FluidStack(water, offer), doFill);
            int expected = (doFill && filled > 0) ? 1 : 0;
            FluidStack drained = list.drain(drainReq, doDrain);
            if (doDrain && drained != null && drained.amount > 0) expected++;
            assertEquals(expected, world.chunkDirtyCalls);
        } finally {
            restoreStatics();
        }
    }

    private static final class ProbeFluidPipe extends TileEntityFluidPipeTickable {

        private final int capacity;
        private final boolean blocked;

        ProbeFluidPipe(World world, int capacity, boolean blocked) {
            this.capacity = capacity;
            this.blocked = blocked;
            setWorld(world);
            setPos(new BlockPos(16, 64, -32));
        }

        @Override public int getCapacityPerTank() { return capacity; }
        @Override public boolean isFaceBlocked(EnumFacing side) { return blocked; }
        @Override public void checkAndDestroy(@NotNull FluidStack stack) {}
    }

    private static final class DirtyProbeWorld extends World {

        int chunkDirtyCalls;
        int comparatorCalls;
        int blockUpdateCalls;

        DirtyProbeWorld(boolean remote) {
            super(new DummySaveHandler(),
                    new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "dirty"),
                    new WorldProviderSurface(), new Profiler(), remote);
        }

        @Override protected IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        @Override public void markChunkDirty(BlockPos pos, TileEntity tile) { chunkDirtyCalls++; }
        @Override public void updateComparatorOutputLevel(BlockPos pos, Block block) { comparatorCalls++; }
        @Override public void notifyBlockUpdate(BlockPos pos, IBlockState o, IBlockState n, int f) { blockUpdateCalls++; }
    }
}
