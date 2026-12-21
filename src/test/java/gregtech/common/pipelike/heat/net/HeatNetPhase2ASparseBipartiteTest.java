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
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatNetPhase2ASparseBipartiteTest {

    private static final BlockPos ORIGIN = new BlockPos(8, 64, 8);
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
    void twoWholeSourcesWithOneTemperatureExcludedEdgeNeverWasteSharedQuota() {
        double eff2 = (1.0 - 0.015f) * (1.0 - 0.015f);
        for (boolean aBeforeB : new boolean[] { true, false }) {
            for (boolean xOnNorth : new boolean[] { true, false }) {
                QueuedUnloadTestWorld world = newWorld();
                HeatContainerHandler srcA = seedOut(world, ORIGIN.north(), SOUTH, 2200);
                HeatContainerHandler srcB = seedOut(world, ORIGIN.south(), NORTH, 500);
                TestConductor p1 = placeBareSteelPipe(world, ORIGIN, NORTH, SOUTH, EAST);
                attachRegulator(p1.getCoverableImplementation(), EAST, 1L, 2200);
                placeBareSteelPipe(world, ORIGIN.east(), WEST, NORTH, SOUTH);
                EnumFacing xSide = xOnNorth ? NORTH : SOUTH;
                EnumFacing ySide = xOnNorth ? SOUTH : NORTH;
                HeatContainerHandler sinkX = container(
                        placeHatch(world, ORIGIN.east().offset(xSide), xSide.getOpposite(), GTValues.MV, false));
                HeatContainerHandler sinkY = container(
                        placeHatch(world, ORIGIN.east().offset(ySide), ySide.getOpposite(), GTValues.MV, false));
                sinkY.changeHeatExact(4096.0);
                for (long tick = 1L; tick <= 200L; tick++) {
                    world.getWorldInfo().setWorldTotalTime(tick);
                    (aBeforeB ? srcA : srcB).update();
                    (aBeforeB ? srcB : srcA).update();
                    HeatNet.settleWorld(world);
                }
                long spentA = 5000L - srcA.getHeatStored();
                long spentB = 5000L - srcB.getHeatStored();
                assertEquals(200L, spentA + spentB);
                assertTrue(spentA >= 100L && spentB >= 50L);
                double gainedX = sinkX.getSensibleHeatLedger().storedHu();
                double gainedY = sinkY.getSensibleHeatLedger().storedHu() - 4096.0;
                assertEquals(200.0 * eff2, gainedX + gainedY, 1e-9);
                assertTrue(gainedX >= 100.0 * eff2 - 1e-9 && gainedY >= 50.0 * eff2 - 1e-9);
            }
        }
    }

    @Test
    void cappedSourceAloneNeverLeaksAcrossExcludedHotSinkEdge() {
        QueuedUnloadTestWorld world = newWorld();
        HeatContainerHandler srcB = seedOut(world, ORIGIN.south(), NORTH, 500);
        TestConductor p1 = placeBareSteelPipe(world, ORIGIN, SOUTH, EAST);
        attachRegulator(p1.getCoverableImplementation(), EAST, 1L, 2200);
        placeBareSteelPipe(world, ORIGIN.east(), WEST, NORTH);
        HeatContainerHandler sinkY = container(placeHatch(world, ORIGIN.east().north(), SOUTH, GTValues.MV, false));
        sinkY.changeHeatExact(4096.0);
        for (long tick = 1L; tick <= 20L; tick++) {
            world.getWorldInfo().setWorldTotalTime(tick);
            srcB.update();
            HeatNet.settleWorld(world);
        }
        assertEquals(5000L, srcB.getHeatStored());
        assertEquals(4096.0, sinkY.getSensibleHeatLedger().storedHu(), 1e-9);
    }

    private QueuedUnloadTestWorld newWorld() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        worlds.add(world);
        return world;
    }

    private static HeatContainerHandler seedOut(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing, int capK) {
        MetaTileEntityHeatHatch hatch = placeHatch(world, pos, facing, GTValues.MV, true);
        attachRegulator(hatch, facing, 400L, capK);
        HeatContainerHandler emitter = container(hatch);
        emitter.setHeatStored(5000L);
        emitter.setTemperature(873);
        return emitter;
    }
}
