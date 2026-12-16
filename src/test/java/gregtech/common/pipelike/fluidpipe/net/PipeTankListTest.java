package gregtech.common.pipelike.fluidpipe.net;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.MarkerMaterials;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.MarkerMaterialRegistry;
import gregtech.common.pipelike.fluidpipe.tile.TileEntityFluidPipeTickable;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class PipeTankListTest {

    private static MarkerMaterialRegistry prevMarkerRegistry;
    private static Material prevStone;
    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void registerFluids() {
        prevMarkerRegistry = GregTechAPI.markerMaterialRegistry;
        if (GregTechAPI.markerMaterialRegistry == null) GregTechAPI.markerMaterialRegistry = MarkerMaterialRegistry.getInstance();
        prevStone = Materials.Stone;
        if (Materials.Stone == null) Materials.Stone = MarkerMaterials.Empty;
        water = RecipeUnitTestFixtures.testFluid("gt_unit_pipe_tank_water");
        oil = RecipeUnitTestFixtures.testFluid("gt_unit_pipe_tank_oil");
    }

    @AfterAll
    static void restoreStatics() {
        Materials.Stone = prevStone;
        GregTechAPI.markerMaterialRegistry = prevMarkerRegistry;
    }

    private static RecordingFluidPipe createPipe(int capacity, boolean blocked) {
        return new RecordingFluidPipe(capacity, blocked);
    }

    @Test
    void tankPropertiesCacheAndIteratorExposeAllTanks() {
        FluidTank first = new FluidTank(new FluidStack(water, 120), 500);
        FluidTank second = new FluidTank(500);
        PipeTankList list = new PipeTankList(createPipe(500, false), EnumFacing.NORTH, first, second);

        IFluidTankProperties[] props = list.getTankProperties();
        List<FluidTank> iterated = new ArrayList<>();
        for (FluidTank tank : list) {
            iterated.add(tank);
        }

        assertSame(props, list.getTankProperties());
        assertEquals(2, props.length);
        assertEquals(500, props[0].getCapacity());
        assertEquals(120, props[0].getContents().amount);
        assertNull(props[1].getContents());
        assertEquals(2, iterated.size());
        assertSame(first, iterated.get(0));
        assertSame(second, iterated.get(1));
    }

    @Test
    void fillRejectsBlockedFaceInvalidResourceNullTanksAndFullChannels() {
        RecordingFluidPipe blockedPipe = createPipe(500, true);
        PipeTankList blocked = new PipeTankList(blockedPipe, EnumFacing.EAST, new FluidTank(500));
        RecordingFluidPipe openPipe = createPipe(500, false);
        PipeTankList nullTanks = new PipeTankList(openPipe, EnumFacing.EAST, (FluidTank[]) null);
        PipeTankList occupied = new PipeTankList(openPipe, EnumFacing.EAST, new FluidTank(new FluidStack(oil, 500), 500));

        assertEquals(0, blocked.fill(new FluidStack(water, 100), true));
        assertEquals(0, occupied.fill(null, true));
        assertEquals(0, occupied.fill(new FluidStack(water, 0), true));
        assertEquals(0, nullTanks.fill(new FluidStack(water, 100), true));
        assertEquals(0, occupied.fill(new FluidStack(water, 100), true));
        assertEquals(0, occupied.fill(new FluidStack(oil, 100), true));
        assertEquals(0, blockedPipe.receivedCount);
        assertEquals(0, openPipe.receivedCount);
    }

    @Test
    void fillPrefersMatchingChannelReusesZeroAmountTankAndRespectsSimulation() {
        RecordingFluidPipe pipe = createPipe(400, false);
        FluidTank burnedZero = new FluidTank(400);
        burnedZero.setFluid(new FluidStack(oil, 0));
        FluidTank existing = new FluidTank(new FluidStack(water, 150), 400);
        PipeTankList list = new PipeTankList(pipe, EnumFacing.SOUTH, burnedZero, existing);

        assertEquals(250, list.fill(new FluidStack(water, 300), false));
        assertEquals(150, existing.getFluidAmount());
        assertEquals(0, pipe.receivedCount);
        assertEquals(250, list.fill(new FluidStack(water, 300), true));
        assertEquals(400, existing.getFluidAmount());
        assertEquals(1, pipe.receivedCount);
        assertEquals(1, pipe.hazardCount);

        assertEquals(400, list.fill(new FluidStack(oil, 600), false));
        assertEquals(400, list.fill(new FluidStack(oil, 600), true));
        assertEquals(400, burnedZero.getFluidAmount());
        assertEquals(2, pipe.receivedCount);
        assertEquals(2, pipe.hazardCount);
    }

    @Test
    void drainHandlesEmptyInvalidStacksSimulationAndMultiTankLookup() {
        FluidTank t0 = new FluidTank(new FluidStack(oil, 100), 400);
        FluidTank t1 = new FluidTank(new FluidStack(water, 250), 400);
        PipeTankList list = new PipeTankList(createPipe(400, false), EnumFacing.UP, t0, t1);

        assertNull(list.drain(0, true));
        assertNull(list.drain(-10, true));
        assertNull(list.drain((FluidStack) null, true));
        assertNull(list.drain(new FluidStack(water, 0), true));

        FluidStack query = new FluidStack(water, 120);
        assertEquals(120, list.drain(query, false).amount);
        assertEquals(250, t1.getFluidAmount());
        assertEquals(120, list.drain(query, true).amount);
        assertEquals(120, query.amount);
        assertEquals(130, t1.getFluidAmount());

        FluidStack drainedFirst = list.drain(150, true);
        assertEquals(oil, drainedFirst.getFluid());
        assertEquals(100, drainedFirst.amount);
        assertEquals(130, list.drain(200, true).amount);
        assertNull(list.drain(100, true));
        assertNull(list.drain(new FluidStack(water, 50), true));
    }

    @Property
    void fillAndDrainConserveFluidAcrossMultiTankList(
            @ForAll @IntRange(min = 1, max = 500) int capacity,
            @ForAll @IntRange(min = 1, max = 800) int offerWater,
            @ForAll @IntRange(min = 1, max = 800) int offerOil,
            @ForAll @IntRange(min = 1, max = 800) int drainReq) {
        registerFluids();
        try {
            FluidTank t0 = new FluidTank(capacity);
            FluidTank t1 = new FluidTank(capacity);
            PipeTankList list = new PipeTankList(createPipe(capacity, false), EnumFacing.WEST, t0, t1);
            int simW = list.fill(new FluidStack(water, offerWater), false);
            int filledW = list.fill(new FluidStack(water, offerWater), true);
            int filledO = list.fill(new FluidStack(oil, offerOil), true);
            assertEquals(simW, filledW);
            assertEquals(Math.min(capacity, offerWater), filledW);
            assertEquals(Math.min(capacity, offerOil), filledO);
            FluidStack drainedW = list.drain(new FluidStack(water, drainReq), true);
            int drainedAmount = drainedW == null ? 0 : drainedW.amount;
            assertEquals(Math.min(filledW, drainReq), drainedAmount);
            assertEquals(filledW - drainedAmount + filledO, t0.getFluidAmount() + t1.getFluidAmount());
        } finally {
            restoreStatics();
        }
    }

    private static final class RecordingFluidPipe extends TileEntityFluidPipeTickable {

        private final int capacity;
        private final boolean blocked;
        int receivedCount;
        int hazardCount;

        RecordingFluidPipe(int capacity, boolean blocked) { this.capacity = capacity; this.blocked = blocked; }

        @Override public boolean isFaceBlocked(EnumFacing side) { return blocked; }
        @Override public int getCapacityPerTank() { return capacity; }
        @Override public void receivedFrom(EnumFacing facing) { receivedCount++; }
        @Override public void checkAndDestroy(FluidStack stack) { hazardCount++; }
    }
}
