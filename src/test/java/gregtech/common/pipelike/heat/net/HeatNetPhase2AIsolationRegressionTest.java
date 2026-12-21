package gregtech.common.pipelike.heat.net;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.electric.MetaTileEntityElectricHeater;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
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
class HeatNetPhase2AIsolationRegressionTest {

    private static final BlockPos SUBNET_A = new BlockPos(8, 64, 8);
    private static final BlockPos SUBNET_B = new BlockPos(24, 64, 24);
    private static final BlockPos SUBNET_C = new BlockPos(40, 64, 40);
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
    void disconnectedInterleavedHeterogeneousSubnetsShareOneHuQuotasWithoutCrossLeakage() {
        double eff = 1.0 - 0.015f;
        int[][] orders = { { 0, 1, 2, 3 }, { 1, 0, 3, 2 }, { 2, 3, 0, 1 }, { 3, 2, 1, 0 } };
        for (int[] order : orders) {
            QueuedUnloadTestWorld world = newWorld();
            HeatContainerHandler a1 = seedOut(world, SUBNET_A.west(), EAST, GTValues.MV, 5000L, 873, "a1", 500);
            HeatContainerHandler a2 = seedOut(world, SUBNET_A.south(), NORTH, GTValues.MV, 5000L, 873, "a2", 700);
            placeBareSteelPipe(world, SUBNET_A, WEST, SOUTH, EAST);
            MetaTileEntityHeatHatch recvA = placeHatch(world, SUBNET_A.east(), WEST, GTValues.MV, false);
            attachRegulator(recvA, WEST, 1L, 2200);

            HeatContainerHandler b1 = seedOut(world, SUBNET_B.west(), EAST, GTValues.MV, 5000L, 873, "b1", 600);
            HeatContainerHandler b2 = seedOut(world, SUBNET_B.south(), NORTH, GTValues.MV, 5000L, 873, "b2", 800);
            placeBareSteelPipe(world, SUBNET_B, WEST, SOUTH, EAST);
            MetaTileEntityHeatHatch recvB = placeHatch(world, SUBNET_B.east(), WEST, GTValues.MV, false);
            attachRegulator(recvB, WEST, 1L, 2200);

            HeatContainerHandler idle = seedOut(world, SUBNET_C.west(), EAST, GTValues.LV, 5000L, 673, "idle", 2200);
            placeBareSteelPipe(world, SUBNET_C, WEST, EAST);
            HeatContainerHandler nearlyFull = container(placeHatch(world, SUBNET_C.east(), WEST, GTValues.LV, false));
            nearlyFull.changeHeatExact(2047.4);

            HeatContainerHandler[] emitters = { a1, b1, a2, b2 };
            for (long tick = 1L; tick <= 200L; tick++) {
                world.getWorldInfo().setWorldTotalTime(tick);
                idle.update();
                for (int idx : order) emitters[idx].update();
                HeatNet.settleWorld(world);
            }
            assertEquals(100L, 5000L - a1.getHeatStored());
            assertEquals(100L, 5000L - a2.getHeatStored());
            assertEquals(100L, 5000L - b1.getHeatStored());
            assertEquals(100L, 5000L - b2.getHeatStored());
            assertEquals(200.0 * eff, container(recvA).getSensibleHeatLedger().storedHu(), 1e-9);
            assertEquals(200.0 * eff, container(recvB).getSensibleHeatLedger().storedHu(), 1e-9);
        }
    }

    @Test
    void disconnectedResidualCarryNeverGrantsZeroPlannedWasteRouteOrStrandsSensibleLowerTierCeiling() {
        QueuedUnloadTestWorld world = newWorld();
        HeatContainerHandler idle1 = seedOut(world, SUBNET_A.west(), EAST, GTValues.LV, 100L, 673, "i1", 2200);
        placeBareSteelPipe(world, SUBNET_A, WEST, EAST);
        container(placeHatch(world, SUBNET_A.east(), WEST, GTValues.LV, false)).changeHeatExact(2047.4);
        HeatContainerHandler idle2 = seedOut(world, SUBNET_A.north(3).west(), EAST, GTValues.LV, 100L, 673, "i2", 2200);
        placeBareSteelPipe(world, SUBNET_A.north(3), WEST, EAST);
        container(placeHatch(world, SUBNET_A.north(3).east(), WEST, GTValues.LV, false)).changeHeatExact(2047.4);

        HeatContainerHandler mvSingle = seedOut(world, SUBNET_B.west(), EAST, GTValues.MV, 1L, 873, "mv1", 2200);
        placeBareSteelPipe(world, SUBNET_B, WEST, NORTH, EAST);
        PrioritySink active = placePriority(world, SUBNET_B.north(), SOUTH, GTValues.MV, ThermalPriority.ACTIVE_PROCESS, "act");
        PrioritySink waste = placePriority(world, SUBNET_B.east(), WEST, GTValues.MV, ThermalPriority.WASTE_HEAT, "wst");
        attachRegulator(waste, WEST, 400L, 500);

        HeatContainerHandler ulv473a = placeSensibleHatch(world, SUBNET_C.west(), EAST, GTValues.ULV, "h473a", 200.0);
        HeatContainerHandler ulv473b = placeHeater(world, SUBNET_C.north(), SOUTH, GTValues.ULV, "h473b");
        HeatContainerHandler mv873 = placeHeater(world, SUBNET_C.south(), NORTH, GTValues.MV, "h873");
        TestConductor trunkC = placeBareSteelPipe(world, SUBNET_C, WEST, NORTH, SOUTH, EAST);
        HeatContainerHandler mvSink = container(placeHatch(world, SUBNET_C.east(), WEST, GTValues.MV, false));
        double ceil473Hu = SensibleHeatLedger.maximumHu(mvSink.getSensibleHeatLedger().spec(), 473);
        mvSink.changeHeatExact(SensibleHeatLedger.maximumHu(mvSink.getSensibleHeatLedger().spec(), 470));

        HeatNetHandler.Dispatch dispatch = new HeatNetHandler.Dispatch();
        world.getWorldInfo().setWorldTotalTime(1L);
        for (HeatContainerHandler s : new HeatContainerHandler[] { idle1, idle2, mvSingle, mv873, ulv473a, ulv473b }) dispatch.enqueue(s);
        dispatch.settle(world);
        assertEquals(1.0 - 0.015f, container(active).getSensibleHeatLedger().storedHu(), 1e-9);
        assertEquals(0.0, container(waste).getSensibleHeatLedger().storedHu(), 1e-9);
        assertEquals(ceil473Hu, mvSink.getSensibleHeatLedger().storedHu(), 1e-9);
        assertTrue(hasPooledCeiling(dispatch, 473.0));

        world.getWorldInfo().setWorldTotalTime(2L);
        for (HeatContainerHandler src : new HeatContainerHandler[] { mv873, ulv473a, ulv473b }) dispatch.enqueue(src);
        dispatch.settle(world);
        assertEquals(0.0, trunkC.remainingTransferHu(), 1e-9);
        assertEquals(ceil473Hu + 120.0 * (1.0 - 0.015f), mvSink.getSensibleHeatLedger().storedHu(), 1e-9);
    }

    private static boolean hasPooledCeiling(HeatNetHandler.Dispatch dispatch, double limitK) {
        for (HeatNetHandler.CeilingKey key : dispatch.ceilingPoolRef()) {
            if (key != null && Double.compare(key.limitK, limitK) == 0) return true;
        }
        return false;
    }

    private QueuedUnloadTestWorld newWorld() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        worlds.add(world);
        return world;
    }

    private static HeatContainerHandler seedOut(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing, int tier,
                                                long hu, int tempK, String id, int capK) {
        MetaTileEntityHeatHatch hatch = placeHatch(world, pos, facing, tier, true);
        attachRegulator(hatch, facing, 400L, capK);
        HeatContainerHandler emitter = container(hatch);
        emitter.setHeatStored(hu);
        emitter.setTemperature(tempK);
        return emitter;
    }

    private static HeatContainerHandler placeSensibleHatch(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing,
                                                           int tier, String id, double conductance) {
        HeatContainerHandler emitter = container(placeHatch(world, pos, facing, tier, true));
        emitter.enableSensibleHeat(conductance, GTValues.V[tier]);
        emitter.setHeatStored(emitter.getHeatCapacity());
        return emitter;
    }

    private static HeatContainerHandler placeHeater(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing, int tier,
                                                    String id) {
        MetaTileEntityElectricHeater heater = new MetaTileEntityElectricHeater(new ResourceLocation("gregtech", id), tier);
        heater.setFrontFacing(facing);
        world.placeMte(pos, heater);
        HeatContainerHandler emitter = container(heater);
        emitter.setHeatStored(emitter.getHeatCapacity());
        return emitter;
    }

    private static PrioritySink placePriority(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing, int tier, ThermalPriority prio, String id) {
        PrioritySink hatch = new PrioritySink(id, tier, prio);
        hatch.setFrontFacing(facing);
        world.placeMte(pos, hatch);
        return hatch;
    }

    private static final class PrioritySink extends MetaTileEntityHeatHatch {
        private final ThermalPriority priority;
        PrioritySink(String id, int tier, ThermalPriority priority) { super(new ResourceLocation("gregtech", id), tier, false); this.priority = priority; }
        @Override public ThermalPriority getThermalPriority() { return priority; }
    }
}
