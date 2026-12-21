package gregtech.common.pipelike.fluidpipe.tile;

import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.properties.FluidPipeProperties;
import gregtech.api.util.world.DummySaveHandler;
import gregtech.common.pipelike.fluidpipe.net.PipeTankList;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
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
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.EnumMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TileEntityFluidPipeDirtyTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Fluid water;
    private static Fluid oil;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void initStatics() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        water = RecipeUnitTestFixtures.testFluid("gt_unit_pipe_tile_dirty_water");
        oil = RecipeUnitTestFixtures.testFluid("gt_unit_pipe_tile_dirty_oil");
    }

    @AfterAll
    static void restoreStatics() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void tickablePipeTankListMarksDirtyOncePerMutationAndStopsWhenInvalid() {
        ProbeServerWorld world = new ProbeServerWorld();
        ProbeTickPipe pipe = new ProbeTickPipe(world, 100, 2);
        PipeTankList list = pipe.getTankList(EnumFacing.NORTH);

        assertEquals(500, list.fill(new FluidStack(water, 500), true));
        assertEquals(1, world.chunkDirtyCalls);
        assertEquals(300, list.fill(new FluidStack(water, 300), true));
        assertEquals(2, world.chunkDirtyCalls);
        assertEquals(200, list.drain(200, true).amount);
        assertEquals(3, world.chunkDirtyCalls);
        assertEquals(100, list.drain(new FluidStack(water, 100), true).amount);
        assertEquals(4, world.chunkDirtyCalls);

        pipe.getFluidTanks()[1].fill(new FluidStack(oil, 250), true);
        assertEquals(5, world.chunkDirtyCalls);
        pipe.invalidate();
        pipe.getFluidTanks()[1].drain(100, true);
        assertEquals(5, world.chunkDirtyCalls);
    }

    @Test
    void multiChannelDistributionCoalescesToSingleDirtyMarkAndSkipsRollback() {
        ProbeServerWorld world = new ProbeServerWorld();
        ProbeTickPipe pipe = new ProbeTickPipe(world, 100, 2);
        pipe.connect(EnumFacing.EAST);
        FluidTank sinkTank = new FluidTank(4000);
        pipe.putNeighbor(EnumFacing.EAST, new HandlerTile(sinkTank));
        ((PipeFluidTank) pipe.getFluidTanks()[0]).setFluidSilent(new FluidStack(water, 600));
        ((PipeFluidTank) pipe.getFluidTanks()[1]).setFluidSilent(new FluidStack(oil, 600));

        pipe.update();
        assertEquals(1, world.chunkDirtyCalls);

        IFluidHandler rejecting = mock(IFluidHandler.class);
        when(rejecting.fill(any(FluidStack.class), eq(false))).thenReturn(200);
        when(rejecting.fill(any(FluidStack.class), eq(true))).thenReturn(0);
        pipe.putNeighbor(EnumFacing.EAST, new HandlerTile(rejecting));
        pipe.update();
        assertEquals(1, world.chunkDirtyCalls);
    }

    @Test
    void nbtLoadStaysCleanWhileHazardVoidingMarksDirty() {
        ProbeServerWorld world = new ProbeServerWorld();
        ProbeTickPipe reloaded = new ProbeTickPipe(world, 100, 2);
        reloaded.readFluidsFromNBT(new NBTTagCompound());
        assertEquals(0, world.chunkDirtyCalls);

        NBTTagList fluidsTag = new NBTTagList();
        fluidsTag.appendTag(new FluidStack(water, 400).writeToNBT(new NBTTagCompound()));
        NBTTagCompound nullEntry = new NBTTagCompound();
        nullEntry.setBoolean("isNull", true);
        fluidsTag.appendTag(nullEntry);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("Fluids", fluidsTag);

        reloaded.readFluidsFromNBT(tag);
        assertEquals(400, reloaded.getFluidTanks()[0].getFluidAmount());
        assertNull(reloaded.getFluidTanks()[1].getFluid());
        assertEquals(0, world.chunkDirtyCalls);

        FluidStack hazardStack = new FluidStack(water, 100);
        reloaded.destroyPipe(hazardStack, false, true, false, false, false);
        assertEquals(90, hazardStack.amount);
        assertEquals(1, world.chunkDirtyCalls);

        FluidStack emptyStack = new FluidStack(water, 0);
        reloaded.destroyPipe(emptyStack, false, true, false, false, false);
        assertEquals(1, world.chunkDirtyCalls);
    }

    private static final class HandlerTile extends TileEntity {

        private final IFluidHandler handler;

        HandlerTile(IFluidHandler handler) { this.handler = handler; }

        @Override public boolean hasCapability(@NotNull Capability<?> cap, @Nullable EnumFacing f) { return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY; }
        @Override public @Nullable <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing f) { return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(handler) : null; }
    }

    private static final class ProbeTickPipe extends TileEntityFluidPipeTickable {

        private final FluidPipeProperties props;
        private final EnumMap<EnumFacing, TileEntity> neighbors = new EnumMap<>(EnumFacing.class);
        private int connectedMask;

        ProbeTickPipe(World world, int throughput, int tanks) {
            this.props = new FluidPipeProperties(1000, throughput, true, true, true, false, false, tanks);
            setWorld(world);
            setPos(new BlockPos(32, 64, -16));
        }

        void connect(EnumFacing f) { connectedMask |= 1 << f.getIndex(); }
        void putNeighbor(EnumFacing f, TileEntity t) { neighbors.put(f, t); }
        @Override public FluidPipeProperties getNodeData() { return props; }
        @Override public long getOffsetTimer() { return TileEntityFluidPipe.FREQUENCY; }
        @Override public boolean isConnected(EnumFacing s) { return s != null && (connectedMask & (1 << s.getIndex())) != 0; }
        @Override public boolean isFaceBlocked(EnumFacing s) { return false; }
        @Override public boolean isNeighborLoaded(@NotNull EnumFacing f) { return neighbors.containsKey(f); }
        @Override public @Nullable TileEntity getNeighbor(@NotNull EnumFacing f) { return neighbors.get(f); }
        @Override public void checkAndDestroy(@NotNull FluidStack stack) {}
        @Override public void doExplosion(float explosionPower) {}
    }

    private static final class ProbeServerWorld extends World {

        int chunkDirtyCalls;

        ProbeServerWorld() {
            super(new DummySaveHandler(),
                    new WorldInfo(new WorldSettings(0L, GameType.SURVIVAL, false, false, WorldType.DEFAULT), "probe"),
                    new WorldProviderSurface(), new Profiler(), false);
        }

        @Override protected IChunkProvider createChunkProvider() { throw new UnsupportedOperationException(); }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        @Override public void markChunkDirty(BlockPos pos, TileEntity tile) { chunkDirtyCalls++; }
    }
}
