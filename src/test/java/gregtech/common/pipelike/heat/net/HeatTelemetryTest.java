package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.heat.IHeatPriorityProvider;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

import static gregtech.common.pipelike.heat.net.HeatNetSharedBottleneckTest.handler;
import static gregtech.common.pipelike.heat.net.HeatNetSharedBottleneckTest.route;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatTelemetryTest {

    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private final long tick = world.getTotalWorldTime();
    private final boolean previousGt6 = ConfigHolder.machines.gt6StylePipesCables;

    @AfterEach
    void unload() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload event = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(event);
        TaskScheduler.onWorldUnload(event);
    }

    @ParameterizedTest
    @CsvSource({ "2048,0.125,100,87.5,true", "100,0,50,50,false" })
    void worldSettlementDistinguishesPipeLimitsFromEquilibrium(int stored, float loss, int spent, double gain,
                                                               boolean unmet) {
        ConfigHolder.machines.gt6StylePipesCables = true;
        BlockPos hub = new BlockPos(8, 64, 8);
        HeatContainerHandler out = HeatRegulatorBoundaryTest.container(placeHeatHatch(world, hub.west(), EAST, true));
        out.enableSensibleHeat(4).setHeatStored(stored);
        placeHeatHatch(world, hub.east(2), WEST, false);
        TestConductor trunk = placeConductor(world, hub, 100, WEST, EAST);
        TestConductor end = placeConductor(world, hub.east(), 100, WEST, EAST);
        trunk.getNodeData().setHeatLossPerBlock(loss);
        out.update();
        HeatNet.settleWorld(world);
        assertFlow(trunk, tick, spent, WEST, EAST);
        assertFlow(end, tick, gain, WEST, EAST);
        assertEquals(100 - gain, end.remainingTransferHu(), 1e-9);
        assertEquals(unmet ? bit(EAST) : 0, end.getHeatTelemetry().getUnmetDemandMask(tick));
    }

    @Test
    void chargesEachUniqueSegmentAtItsOwnInputAndTurnsAtTheElbow() {
        TestConductor entry = pipe(0, 0, 1200, 0.25f);
        TestConductor elbow = pipe(1, 0, 1200, 0.5f);
        TestConductor end = pipe(1, -1, 1200, 0);
        HeatNetHandler inlet = handler(entry, route(sink(36), 0.375f, entry, elbow, elbow, end));
        assertEquals(96, inlet.transferHeat(96, 900));
        assertFlow(entry, tick, 96, WEST, EAST);
        assertFlow(elbow, tick, 72, WEST, NORTH);
        assertFlow(end, tick, 36, SOUTH, EAST);
        assertEquals(0, end.getHeatTelemetry().getUnmetDemandMask(tick));
        assertEquals(28, elbow.remainingTransferHu());
    }

    @Test
    void readsDoNotResetBudgetsOrLoseThePreviousTickWhileTheNextOneIsActive() {
        TestConductor pipe = pipe(0, 0, 1200, 0);
        HeatNetHandler inlet = handler(pipe, route(sink(100), 1, pipe));
        HeatNetHandler.Telemetry flow = pipe.getHeatTelemetry();
        assertEquals(94, inlet.transferHeat(94, 900));
        assertFalse(flow.isThrottled(tick));
        assertEquals(0, flow.getTransferredHu(tick + 1));
        assertEquals(1, inlet.transferHeat(1, 900));
        assertTrue(flow.isThrottled(tick));
        assertEquals(5, pipe.remainingTransferHu());

        world.getWorldInfo().setWorldTotalTime(tick + 1);
        assertEquals(7, inlet.transferHeat(7, 900));
        assertFlow(pipe, tick, 95, WEST, EAST);
        assertFlow(pipe, tick + 1, 7, WEST, EAST);
        assertFalse(flow.isThrottled(tick + 1));
        assertEquals(93, pipe.remainingTransferHu());
        assertEquals(0, flow.getInMask(tick + 2) | flow.getOutMask(tick + 2) | flow.getUnmetDemandMask(tick + 2));
    }

    @Test
    void aSuccessfulSteelBranchCannotEraseTheCopperRejection() {
        TestConductor hub = pipe(0, 0, 1200, 0);
        TestConductor copper = pipe(0, -1, 1000, 0);
        TestConductor steel = pipe(1, 0, 1200, 0);
        HeatNetHandler inlet = handler(hub, route(sink(60), 1, hub, copper), route(sink(60), 1, hub, steel));
        assertEquals(60, inlet.transferHeat(100, 1073));
        assertEquals(RecipeFailureCode.NONE, inlet.getLastTransferFailure());
        assertTrue(copper.getHeatTelemetry().isOverheated(tick));
        assertFalse(copper.getHeatTelemetry().isOverheated(tick + 1));
        assertFalse(hub.getHeatTelemetry().isOverheated(tick));
        assertEquals(0, copper.getHeatTelemetry().getTransferredHu(tick));
        assertEquals(0, copper.getHeatTelemetry().getOutMask(tick));
        assertFlow(hub, tick, 60, WEST, EAST);
        assertFlow(steel, tick, 60, WEST, EAST);
    }

    @ParameterizedTest
    @CsvSource({ "673,483,200,100,50,false", "483,673,0,100,50,false", "673,673,50,100,50,false",
            "673,673,50,20,20,true", "673,673,200,150,100,true" })
    void flagsOnlyPermittedShortfalls(int sourceK, int limitK, int flux, int offer, int gain, boolean unmet) {
        TestConductor entry = pipe(0, 0, 1200, 0);
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, entry.getPos().east(), WEST, false);
        HeatContainerHandler input = HeatRegulatorBoundaryTest.container(hatch);
        input.setHeatStored(718); // The LV hatch reaches 483 K at exactly 768 HU.
        if (flux > 0) HeatRegulatorBoundaryTest.attachRealRegulator(hatch, WEST, flux).setMaxAllowedTargetTempK(limitK);
        assertEquals(gain, handler(entry, route(input, 1, entry)).transferHeat(offer, sourceK));
        assertEquals(718 + gain, input.getHeatStored());
        assertEquals(unmet ? bit(EAST) : 0, entry.getHeatTelemetry().getUnmetDemandMask(tick));
    }

    @Test
    void lowerPrioritySinkWithNoAllocationStillReportsItsUnmetFace() {
        TestConductor entry = pipe(0, 0, 1200, 0);
        TestConductor end = pipe(0, -1, 1200, 0);
        Sink starved = sink(50);
        Mockito.when(starved.getThermalPriority()).thenReturn(ThermalPriority.WASTE_HEAT);
        HeatNetHandler inlet = handler(entry, route(sink(100), 1, entry), route(starved, 1, entry, end));
        assertEquals(100, inlet.transferHeat(100, 900));
        assertEquals(0, entry.getHeatTelemetry().getUnmetDemandMask(tick));
        assertEquals(bit(EAST), end.getHeatTelemetry().getUnmetDemandMask(tick));
        assertEquals(0, end.getHeatTelemetry().getOutMask(tick));
        assertEquals(100, end.remainingTransferHu());
    }

    @Test
    void separateCallsMergeEdgesAndCountOnlyAcceptedHeatEvenWithAnOmittedEntry() {
        TestConductor entry = pipe(0, 0, 1200, 0);
        TestConductor end = pipe(0, -1, 1200, 0);
        Sink partial = sink(50);
        Mockito.when(partial.transferHeat(50, 900)).thenReturn(12L);
        assertEquals(12, handler(entry, route(partial, 1, end)).transferHeat(50, 900));
        assertFlow(entry, tick, 12, WEST, NORTH);
        assertFlow(end, tick, 12, SOUTH, EAST);
        assertEquals(bit(EAST), end.getHeatTelemetry().getUnmetDemandMask(tick));
        HeatNet second = handler(entry, route(sink(25), 1, entry)).getNet();
        assertEquals(25, new HeatNetHandler(second, entry, SOUTH).transferHeat(25, 900));
        assertEquals(37, entry.getHeatTelemetry().getTransferredHu(tick));
        assertEquals(bit(WEST) | bit(SOUTH), entry.getHeatTelemetry().getInMask(tick));
        assertEquals(bit(EAST) | bit(NORTH), entry.getHeatTelemetry().getOutMask(tick));
    }

    private TestConductor pipe(int x, int z, int limit, float loss) {
        TestConductor pipe = new TestConductor(limit, 100, loss);
        world.putTile(new BlockPos(x, 64, z), pipe);
        return pipe;
    }

    private interface Sink extends IHeatable, IHeatPriorityProvider {}

    private static Sink sink(long demand) {
        Sink sink = Mockito.mock(Sink.class);
        Mockito.when(sink.canAcceptHeat()).thenReturn(true);
        Mockito.when(sink.getHeatCapacity()).thenReturn(demand);
        Mockito.when(sink.getHeatDemandHu()).thenReturn((double) demand);
        Mockito.when(sink.getThermalPriority()).thenReturn(ThermalPriority.ACTIVE_PROCESS);
        Mockito.when(sink.getHeatWeight()).thenReturn(1);
        Mockito.when(sink.transferHeat(Mockito.anyLong(), Mockito.anyInt())).thenAnswer(call -> call.getArgument(0));
        return sink;
    }

    private static int bit(EnumFacing side) {
        return 1 << side.getIndex();
    }

    private static void assertFlow(TestConductor pipe, long tick, double hu, EnumFacing in, EnumFacing out) {
        HeatNetHandler.Telemetry telemetry = pipe.getHeatTelemetry();
        assertEquals(hu, telemetry.getTransferredHu(tick), 1e-9);
        assertEquals(bit(in), telemetry.getInMask(tick));
        assertEquals(bit(out), telemetry.getOutMask(tick));
    }
}
