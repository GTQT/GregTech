package gregtech.common.pipelike.heat.net;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.HeatContainerHandler;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;

import static gregtech.common.pipelike.heat.net.HeatNetPhase2ADeltaRegressionTest.attachRegulator;
import static gregtech.common.pipelike.heat.net.HeatNetPhase2ADeltaRegressionTest.container;
import static gregtech.common.pipelike.heat.net.HeatNetPhase2ADeltaRegressionTest.placeBareSteelPipe;
import static gregtech.common.pipelike.heat.net.HeatNetPhase2ADeltaRegressionTest.placeHatch;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static net.minecraft.util.EnumFacing.DOWN;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.UP;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatNetPhase2ABipartiteRegressionTest {

    private static final BlockPos ORIGIN = new BlockPos(8, 64, 8);
    private static final BlockPos IDLE_ORIGIN = new BlockPos(32, 64, 32);
    private final List<QueuedUnloadTestWorld> worlds = new ArrayList<>();
    private boolean previousGt6;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        for (QueuedUnloadTestWorld world : worlds) {
            WorldEvent.Unload unload = new WorldEvent.Unload(world);
            HeatNet.onWorldUnload(unload);
            TaskScheduler.onWorldUnload(unload);
        }
        worlds.clear();
    }

    @Test
    void twoWholeSourcesFeedingThreeEqualSinksNeverDeadlockAtOneHuPerSource() {
        double eff = 1.0 - 0.015f;
        EnumFacing[][] sinkSides = { { NORTH, SOUTH, UP }, { SOUTH, UP, NORTH }, { UP, NORTH, SOUTH } };
        for (boolean firstBeforeSecond : new boolean[] { true, false }) {
            for (EnumFacing[] sides : sinkSides) {
                QueuedUnloadTestWorld world = newWorld();
                HeatContainerHandler srcA = seedRegulatedMvOut(world, ORIGIN.west(), EAST, 1L);
                HeatContainerHandler srcB = seedRegulatedMvOut(world, ORIGIN.east(), WEST, 1L);
                placeBareSteelPipe(world, ORIGIN, WEST, EAST, NORTH, SOUTH, UP);
                HeatContainerHandler[] sinks = placeSinksAt(world, ORIGIN, sides);
                runTicks(world, 200L, firstBeforeSecond ? srcA : srcB, firstBeforeSecond ? srcB : srcA);
                assertEquals(200L, 5000L - srcA.getHeatStored());
                assertEquals(200L, 5000L - srcB.getHeatStored());
                assertSinkWindow(sinks, 400.0 * eff, 133.0 * eff, 134.0 * eff);
            }
        }
    }

    @Test
    void twoSourcesAtTwoHuEachIntoThreeEqualSinksStayBalancedOverTwoHundredTicks() {
        double eff = 1.0 - 0.015f;
        for (boolean firstBeforeSecond : new boolean[] { true, false }) {
            QueuedUnloadTestWorld world = newWorld();
            HeatContainerHandler srcA = seedRegulatedMvOut(world, ORIGIN.west(), EAST, 2L);
            HeatContainerHandler srcB = seedRegulatedMvOut(world, ORIGIN.east(), WEST, 2L);
            placeBareSteelPipe(world, ORIGIN, WEST, EAST, NORTH, SOUTH, UP);
            HeatContainerHandler[] sinks = placeSinksAt(world, ORIGIN, NORTH, SOUTH, UP);
            runTicks(world, 200L, firstBeforeSecond ? srcA : srcB, firstBeforeSecond ? srcB : srcA);
            assertEquals(400L, 5000L - srcA.getHeatStored());
            assertEquals(400L, 5000L - srcB.getHeatStored());
            assertSinkWindow(sinks, 800.0 * eff, 266.0 * eff, 267.0 * eff);
        }
    }

    @Test
    void fourSourcesAtThreeHuEachIntoFourEqualSinksDeliverFullTwelveHundredHuEvenly() {
        double eff = (1.0 - 0.015f) * (1.0 - 0.015f);
        QueuedUnloadTestWorld world = newWorld();
        HeatContainerHandler[] srcs = buildFourByFour(world, 3L, 120);
        HeatContainerHandler[] sinks = placeSinksAt(world, ORIGIN.east(), NORTH, SOUTH, UP, DOWN);
        runTicks(world, 100L, srcs);
        for (HeatContainerHandler s : srcs) assertEquals(300L, 5000L - s.getHeatStored());
        assertSinkWindow(sinks, 1200.0 * eff, 299.0 * eff, 301.0 * eff);
    }

    @Test
    void fourWholeSourcesSharingThreeHuTrunkIntoFourEqualSinksCoordinateWithinComponentOnly() {
        double eff = (1.0 - 0.015f) * (1.0 - 0.015f);
        QueuedUnloadTestWorld world = newWorld();
        HeatContainerHandler[] srcs = buildFourByFour(world, 400L, 3);
        HeatContainerHandler[] sinks = placeSinksAt(world, ORIGIN.east(), NORTH, SOUTH, UP, DOWN);
        HeatContainerHandler idle = seedRegulatedMvOut(world, IDLE_ORIGIN.west(), EAST, 400L);
        placeBareSteelPipe(world, IDLE_ORIGIN, WEST, EAST);
        container(placeHatch(world, IDLE_ORIGIN.east(), WEST, GTValues.MV, false)).changeHeatExact(8191.4);

        HeatNetHandler.Dispatch dispatch = new HeatNetHandler.Dispatch();
        Object ufRef = null;
        Object compRef = null;
        for (long tick = 1L; tick <= 100L; tick++) {
            world.getWorldInfo().setWorldTotalTime(tick);
            dispatch.enqueue(idle);
            for (HeatContainerHandler s : srcs) dispatch.enqueue(s);
            dispatch.settle(world);
            if (tick == 1L) {
                ufRef = dispatch.ufParentRef();
                compRef = dispatch.componentPoolRef();
            } else {
                assertSame(ufRef, dispatch.ufParentRef());
                assertSame(compRef, dispatch.componentPoolRef());
            }
        }
        assertEquals(0L, 5000L - idle.getHeatStored());
        for (HeatContainerHandler s : srcs) assertEquals(75L, 5000L - s.getHeatStored());
        assertSinkWindow(sinks, 300.0 * eff, 75.0 * eff, 75.0 * eff);
    }

    private static void runTicks(QueuedUnloadTestWorld world, long ticks, HeatContainerHandler... srcs) {
        for (long tick = 1L; tick <= ticks; tick++) {
            world.getWorldInfo().setWorldTotalTime(tick);
            for (HeatContainerHandler s : srcs) s.update();
            HeatNet.settleWorld(world);
        }
    }

    private static void assertSinkWindow(HeatContainerHandler[] sinks, double expectedTotal, double minEach, double maxEach) {
        double sum = 0.0;
        for (HeatContainerHandler r : sinks) {
            double stored = r.getSensibleHeatLedger().storedHu();
            assertTrue(stored >= minEach - 1e-9 && stored <= maxEach + 1e-9);
            sum += stored;
        }
        assertEquals(expectedTotal, sum, 1e-9);
    }

    private static HeatContainerHandler[] buildFourByFour(QueuedUnloadTestWorld world, long srcFlux, int trunkCap) {
        HeatContainerHandler[] srcs = {
                seedRegulatedMvOut(world, ORIGIN.north(), SOUTH, srcFlux),
                seedRegulatedMvOut(world, ORIGIN.south(), NORTH, srcFlux),
                seedRegulatedMvOut(world, ORIGIN.up(), DOWN, srcFlux),
                seedRegulatedMvOut(world, ORIGIN.down(), UP, srcFlux)
        };
        TestConductor inPipe = placeConductor(world, ORIGIN, trunkCap, NORTH, SOUTH, UP, DOWN, EAST);
        inPipe.getNodeData().setMaxTemperature(1350).setHeatLossPerBlock(0.015f);
        inPipe.onLoad();
        placeBareSteelPipe(world, ORIGIN.east(), WEST, NORTH, SOUTH, UP, DOWN);
        return srcs;
    }

    private QueuedUnloadTestWorld newWorld() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        worlds.add(world);
        return world;
    }

    private static HeatContainerHandler seedRegulatedMvOut(QueuedUnloadTestWorld world, BlockPos pos,
                                                           EnumFacing facing, long fluxHuPerTick) {
        MetaTileEntityHeatHatch hatch = placeHatch(world, pos, facing, GTValues.MV, true);
        attachRegulator(hatch, facing, fluxHuPerTick, 2200);
        HeatContainerHandler emitter = container(hatch);
        emitter.setHeatStored(5000L);
        emitter.setTemperature(873);
        return emitter;
    }

    private static HeatContainerHandler[] placeSinksAt(QueuedUnloadTestWorld world, BlockPos center,
                                                       EnumFacing... sides) {
        HeatContainerHandler[] sinks = new HeatContainerHandler[sides.length];
        for (int i = 0; i < sides.length; i++) {
            sinks[i] = container(placeHatch(world, center.offset(sides[i]), sides[i].getOpposite(), GTValues.MV, false));
        }
        return sinks;
    }
}
