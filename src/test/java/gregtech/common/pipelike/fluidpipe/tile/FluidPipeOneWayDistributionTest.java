package gregtech.common.pipelike.fluidpipe.tile;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.properties.FluidPipeProperties;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.fluidpipe.net.PipeTankList;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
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

class FluidPipeOneWayDistributionTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Fluid water;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void registerFluid() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        water = RecipeUnitTestFixtures.testFluid("gt_unit_oneway_pipe_water");
    }

    @AfterAll
    static void restoreStatics() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    @Test
    void blockedFaceDistributesFluidOutWhileRejectingInflowThroughPipeTankList() {
        TestTickableFluidPipe pipe = new TestTickableFluidPipe(100);
        pipe.connect(EnumFacing.WEST);
        pipe.connect(EnumFacing.EAST);
        pipe.block(EnumFacing.EAST);

        FluidTank downstream = new FluidTank(4000);
        pipe.putNeighbor(EnumFacing.EAST, new TankTile(downstream));

        PipeTankList blockedFaceIn = pipe.getTankList(EnumFacing.EAST);
        PipeTankList openFaceIn = pipe.getTankList(EnumFacing.WEST);

        assertEquals(0, blockedFaceIn.fill(new FluidStack(water, 500), true));
        assertEquals(1200, openFaceIn.fill(new FluidStack(water, 1200), true));
        assertEquals(1200, pipe.getFluidTanks()[0].getFluidAmount());

        // First tick aligns oldLastReceivedFrom with lastReceivedFrom; second tick distributes out.
        pipe.update();
        pipe.update();

        // Throughput=100 => capacity=2000, per-push budget = capacity / 2 = 1000.
        assertEquals(1000, downstream.getFluidAmount());
        assertEquals(200, pipe.getFluidTanks()[0].getFluidAmount());
    }

    @Test
    void distributionStillHonorsDisconnectedUnloadedAndBackflowGuards() {
        TestTickableFluidPipe pipe = new TestTickableFluidPipe(100);
        pipe.connect(EnumFacing.WEST);
        pipe.connect(EnumFacing.NORTH);
        pipe.block(EnumFacing.EAST);
        pipe.block(EnumFacing.NORTH);
        pipe.setNeighborLoaded(EnumFacing.NORTH, false);

        FluidTank disconnectedEast = new FluidTank(4000);
        FluidTank unloadedNorth = new FluidTank(4000);
        FluidTank sourceWest = new FluidTank(4000);
        pipe.putNeighbor(EnumFacing.EAST, new TankTile(disconnectedEast));
        pipe.putNeighbor(EnumFacing.NORTH, new TankTile(unloadedNorth));
        pipe.putNeighbor(EnumFacing.WEST, new TankTile(sourceWest));

        assertEquals(800, pipe.getTankList(EnumFacing.WEST).fill(new FluidStack(water, 800), true));
        pipe.update();
        pipe.update();

        assertEquals(0, disconnectedEast.getFluidAmount());
        assertEquals(0, unloadedNorth.getFluidAmount());
        assertEquals(0, sourceWest.getFluidAmount());
        assertEquals(800, pipe.getFluidTanks()[0].getFluidAmount());
    }

    private static final class TankTile extends TileEntity {

        private final FluidTank tank;

        TankTile(FluidTank tank) {
            this.tank = tank;
        }

        @Override
        public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        }

        @Nullable
        @Override
        public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
            if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
                return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(tank);
            }
            return null;
        }
    }

    private static final class TestTickableFluidPipe extends TileEntityFluidPipeTickable {

        private final FluidPipeProperties properties;
        private final EnumMap<EnumFacing, TileEntity> neighbors = new EnumMap<>(EnumFacing.class);
        private int connectedMask;
        private int blockedMask;
        private int loadedMask = 0b111111;

        TestTickableFluidPipe(int throughput) {
            this.properties = new FluidPipeProperties(1000, throughput, true, true, true, false);
            setWorld(new HeadlessServerWorld());
        }

        void connect(EnumFacing facing) { connectedMask |= 1 << facing.getIndex(); }
        void block(EnumFacing facing) { blockedMask |= 1 << facing.getIndex(); }
        void setNeighborLoaded(EnumFacing facing, boolean loaded) {
            if (loaded) loadedMask |= 1 << facing.getIndex(); else loadedMask &= ~(1 << facing.getIndex());
        }
        void putNeighbor(EnumFacing facing, TileEntity tile) { neighbors.put(facing, tile); }
        @Override public FluidPipeProperties getNodeData() { return properties; }
        @Override public long getOffsetTimer() { return TileEntityFluidPipe.FREQUENCY; }
        @Override public boolean isConnected(EnumFacing s) { return s != null && (connectedMask & (1 << s.getIndex())) != 0; }
        @Override public boolean isFaceBlocked(EnumFacing s) { return s != null && (blockedMask & (1 << s.getIndex())) != 0; }
        @Override public boolean isNeighborLoaded(EnumFacing f) { return f != null && (loadedMask & (1 << f.getIndex())) != 0; }
        @Override public @Nullable TileEntity getNeighbor(@NotNull EnumFacing f) { return neighbors.get(f); }
        @Override public void checkAndDestroy(@NotNull FluidStack stack) {}
    }
}
