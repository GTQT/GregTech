package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.covers.CoverHeatRegulator.RedstoneMode;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;
import java.util.List;

import static gregtech.common.pipelike.heat.net.HeatNetSharedBottleneckTest.handler;
import static gregtech.common.pipelike.heat.net.HeatNetSharedBottleneckTest.route;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.attachRealRegulator;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.container;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatRegulatorIsolationTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;
    private MetaTileEntityHeatHatch emitter;
    private MetaTileEntityHeatHatch sink;
    private HeatContainerHandler source;
    private TestConductor trunk;
    private TestConductor branch;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
        emitter = placeHeatHatch(world, HUB.west(), EAST, true);
        source = container(emitter).enableSensibleHeat(4);
        source.setHeatStored(2048);
        sink = placeHeatHatch(world, HUB.east(2), WEST, false);
        trunk = placeConductor(world, HUB, 100, WEST, EAST);
        branch = placeConductor(world, HUB.east(), 100, WEST, EAST);
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @Test
    void missingAndInvalidIntermediatePipesLeaveNoOverheatFeedback() {
        TestConductor stale = new TestConductor(1200, 100, 0);
        world.putTile(HUB.north(), stale);
        stale.invalidate();
        CoverHeatRegulator inlet = attachRealRegulator(trunk.getCoverableImplementation(), WEST, 100);
        CoverHeatRegulator receiver = attachRealRegulator(sink, WEST, 100);
        HeatNetHandler broken = handler(trunk, route(container(sink), 1.0f, trunk, null, branch),
                route(container(sink), 1.0f, trunk, stale, branch));
        assertEquals(0, broken.transferHeat(100, 600));
        assertEquals(0, broken.transferHeat(100, 1300));
        assertFalse(trunk.getOverheatWarning().isActive(0));
        assertEquals(RecipeFailureCode.NONE, broken.getLastTransferFailure());
        assertEquals(0, broken.getLastTransferOverheatLimit());
        assertFalse(broken.getOverheatWarning().isActive(0));
        assertEquals(ThermalStatus.IDLE, inlet.getThermalStatus(0));
        assertEquals(ThermalStatus.IDLE, receiver.getThermalStatus(0));
        assertEquals(100, trunk.remainingTransferHu());
        assertEquals(100, branch.remainingTransferHu());
    }

    @Test
    void closedGatesStopRouteAndReceiverLookups() {
        int[] lookups = new int[2];
        HeatRoutePath path = new HeatRoutePath(EAST, new TestConductor[] { trunk, branch }, 2, 1, 100) {
            @Override public IHeatable getHandler() {
                lookups[1]++;
                return container(sink);
            }
        };
        HeatNet net = new HeatNet(WorldHNet.getWorldHNet(world)) {
            @Override public List<HeatRoutePath> getNetData(BlockPos pos) {
                lookups[0]++;
                return Collections.singletonList(path);
            }
        };
        HeatNetHandler inlet = new HeatNetHandler(net, trunk, WEST);
        CoverHeatRegulator gate = attachRealRegulator(trunk.getCoverableImplementation(), WEST, 100);
        gate.setWorkingEnabled(false);
        assertEquals(0, inlet.transferHeat(10, 600));
        assertEquals(0, lookups[0]);
        gate.setWorkingEnabled(true);
        attachRealRegulator(branch.getCoverableImplementation(), WEST, 100).setWorkingEnabled(false);
        assertEquals(0, inlet.transferHeat(10, 600));
        assertEquals(1, lookups[0]);
        assertEquals(0, lookups[1]);
    }

    @Test
    void closedSourceHidesTheDownstreamFluxCap() {
        CoverHeatRegulator gate = attachRealRegulator(emitter, EAST, 100);
        CoverHeatRegulator limit = attachRealRegulator(branch.getCoverableImplementation(), EAST, 0);
        gate.setWorkingEnabled(false);
        settle(0);
        assertEquals(ThermalStatus.MANUAL_OFF, gate.getThermalStatus(0));
        assertEquals(ThermalStatus.IDLE, limit.getThermalStatus(0));
        gate.setWorkingEnabled(true);
        settle(1);
        assertEquals(ThermalStatus.FLUX_CAPPED, limit.getThermalStatus(1));
        assertEquals(2048, source.getHeatStored());
        assertEquals(0, container(sink).getHeatStored());
    }

    @Test
    void closedPipeInletHidesTheReceiversTemperatureCeiling() {
        CoverHeatRegulator gate = attachRealRegulator(trunk.getCoverableImplementation(), WEST, 100);
        CoverHeatRegulator receiver = attachRealRegulator(sink, WEST, 100);
        receiver.setMaxAllowedTargetTempK(293);
        gate.setRedstoneMode(RedstoneMode.HIGH);
        settle(0);
        assertEquals(ThermalStatus.REDSTONE_OFF, gate.getThermalStatus(0));
        assertEquals(ThermalStatus.IDLE, receiver.getThermalStatus(0));
        gate.setRedstoneMode(RedstoneMode.IGNORE);
        settle(1);
        assertEquals(ThermalStatus.TEMP_CEILING, receiver.getThermalStatus(1));
        assertEquals(100, receiver.getRemainingQuota(1));
        assertEquals(2048, source.getHeatStored());
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void closedInternalFaceStopsOverheatFeedbackBeforeTheOutlet(boolean output) {
        CoverHeatRegulator gate = output ? attachRealRegulator(trunk.getCoverableImplementation(), EAST, 100) :
                attachRealRegulator(branch.getCoverableImplementation(), WEST, 100);
        CoverHeatRegulator outlet = attachRealRegulator(branch.getCoverableImplementation(), EAST, 100);
        CoverHeatRegulator receiver = attachRealRegulator(sink, WEST, 100);
        branch.getNodeData().setMaxTemperature(573);
        gate.setWorkingEnabled(false);
        settle(0);
        assertEquals(ThermalStatus.IDLE, outlet.getThermalStatus(0));
        assertEquals(ThermalStatus.IDLE, receiver.getThermalStatus(0));
        gate.setWorkingEnabled(true);
        settle(1);
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, outlet.getThermalStatus(1));
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, receiver.getThermalStatus(1));
        assertEquals(100, branch.remainingTransferHu());
        assertEquals(2048, source.getHeatStored());
    }

    @Test
    void closedDirectSourcePreservesTheReceiversLastReading() {
        MetaTileEntityHeatHatch hot = placeHeatHatch(world, HUB.north(2), EAST, true);
        MetaTileEntityHeatHatch cold = placeHeatHatch(world, HUB.north(2).east(), WEST, false);
        HeatContainerHandler supply = container(hot).enableSensibleHeat(4);
        supply.setHeatStored(2048);
        container(cold).setMaxTemperature(573);
        CoverHeatRegulator gate = attachRealRegulator(hot, EAST, 100);
        CoverHeatRegulator receiver = attachRealRegulator(cold, WEST, 100);
        assertEquals(4, container(cold).receiveHeat(4, 500, 573, WEST, false));
        gate.setWorkingEnabled(false);
        supply.update();
        HeatNet.settleWorld(world);
        assertEquals(ThermalStatus.PASSING, receiver.getThermalStatus(0));
        gate.setWorkingEnabled(true);
        supply.update();
        HeatNet.settleWorld(world);
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, receiver.getThermalStatus(0));
        assertEquals(4, receiver.getLastPassedHu(0));
        assertEquals(96, receiver.getRemainingQuota(0));
        assertEquals(2048, supply.getHeatStored());
    }

    private void settle(long tick) {
        world.getWorldInfo().setWorldTotalTime(tick);
        source.update();
        HeatNet.settleWorld(world);
    }
}
