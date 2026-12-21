package gregtech.common.pipelike.heat.net;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.metatileentities.electric.MetaTileEntityElectricHeater;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.item.ItemStack;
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

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatNetPhase2AReviewRegressionTest {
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
    void threeBlockBareSteelPipeWithExitRegulatorNeverViolatesSimulatedQuota() {
        double eff = Math.pow(1.0 - 0.015f, 3);
        for (long quota = 29L; quota <= 33L; quota++) {
            QueuedUnloadTestWorld world = newWorld();
            HeatContainerHandler heater = placeFullLvHeater(world, ORIGIN.west(), EAST, "heater_" + quota);
            placeBareSteelPipe(world, ORIGIN, WEST, EAST);
            placeBareSteelPipe(world, ORIGIN.east(), WEST, EAST);
            TestConductor exitPipe = placeBareSteelPipe(world, ORIGIN.east(2), WEST, EAST);
            HeatContainerHandler hatch = container(placeHatch(world, ORIGIN.east(3), WEST, GTValues.LV, false));
            attachRegulator(exitPipe.getCoverableImplementation(), EAST, quota, 2200);

            for (long tick = 1L; tick <= 6L; tick++) {
                double beforeSource = heater.getSensibleHeatLedger().storedHu();
                double beforeTarget = hatch.getSensibleHeatLedger().storedHu();
                world.getWorldInfo().setWorldTotalTime(tick);
                heater.update();
                HeatNet.settleWorld(world);
                double spent = beforeSource - heater.getSensibleHeatLedger().storedHu();
                double gained = hatch.getSensibleHeatLedger().storedHu() - beforeTarget;
                assertTrue(gained > quota - 1e-9 && gained <= quota, "Quota " + quota + " gained " + gained);
                assertEquals(spent * eff, gained, 1e-9);
            }
        }
    }

    @Test
    void productionMvOutputHatchJoinsUnifiedEndOfTickDispatchWithoutStarvingLvMainLoadBoiler() {
        QueuedUnloadTestWorld world = newWorld();
        MetaTileEntityHeatHatch mvOut = placeHatch(world, ORIGIN.west(), EAST, GTValues.MV, true);
        HeatContainerHandler mvEmitter = container(mvOut);
        mvEmitter.setHeatStored(4000L);
        mvEmitter.setTemperature(873);
        HeatContainerHandler lvHeater = placeFullLvHeater(world, ORIGIN.south(), NORTH, "lv_heater");
        PriorityTierHatch boiler = placePrioritySink(world, ORIGIN.north(), SOUTH, GTValues.LV,
                ThermalPriority.ACTIVE_PROCESS, "lv_main_boiler");
        PriorityTierHatch radiator = placePrioritySink(world, ORIGIN.east(), WEST, GTValues.MV,
                ThermalPriority.WASTE_HEAT, "mv_radiator");
        TestConductor trunk = placeBareSteelPipe(world, ORIGIN, WEST, SOUTH, NORTH, EAST);

        world.getWorldInfo().setWorldTotalTime(1L);
        mvEmitter.update();
        assertEquals(0L, container(radiator).getHeatStored());
        assertEquals(120.0, trunk.remainingTransferHu(), 1e-9);
        lvHeater.update();
        HeatNet.settleWorld(world);
        assertEquals(120.0 * (1.0 - 0.015f), container(boiler).getSensibleHeatLedger().storedHu(), 1e-9);
        assertEquals(0L, container(radiator).getHeatStored());
        assertEquals(0.0, trunk.remainingTransferHu(), 1e-9);
    }

    @Test
    void heterogeneousBranchTemperatureCapsDeliverIdenticalHeatRegardlessOfRegistrationOrder() {
        double[] deliveredAb = runHeterogeneousOrder(true);
        double[] deliveredBa = runHeterogeneousOrder(false);
        assertEquals(120.0 * (1.0 - 0.015f), deliveredAb[0], 1e-9);
        assertEquals(deliveredAb[0], deliveredBa[0], 1e-9);
        assertEquals(deliveredAb[1], deliveredBa[1], 1e-9);
        assertEquals(deliveredAb[2], deliveredBa[2], 1e-9);
    }

    private double[] runHeterogeneousOrder(boolean aFirst) {
        QueuedUnloadTestWorld world = newWorld();
        HeatContainerHandler heaterA = placeFullLvHeater(world, ORIGIN.west(), EAST, "heater_a");
        HeatContainerHandler heaterB = placeFullLvHeater(world, ORIGIN.south(), NORTH, "heater_b");
        attachRegulator(heaterA.getMetaTileEntity(), EAST, 400L, 303);
        TestConductor trunk = placeBareSteelPipe(world, ORIGIN, WEST, SOUTH, EAST);
        HeatContainerHandler sink = container(placeHatch(world, ORIGIN.east(), WEST, GTValues.LV, false));
        world.getWorldInfo().setWorldTotalTime(1L);
        (aFirst ? heaterA : heaterB).update();
        (aFirst ? heaterB : heaterA).update();
        HeatNet.settleWorld(world);
        assertEquals(0.0, trunk.remainingTransferHu(), 1e-9);
        return new double[] { sink.getSensibleHeatLedger().storedHu(),
                2048.0 - heaterA.getSensibleHeatLedger().storedHu(),
                2048.0 - heaterB.getSensibleHeatLedger().storedHu() };
    }

    private QueuedUnloadTestWorld newWorld() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        worlds.add(world);
        return world;
    }

    private static HeatContainerHandler placeFullLvHeater(QueuedUnloadTestWorld world, BlockPos pos,
                                                          EnumFacing facing, String id) {
        MetaTileEntityElectricHeater heater = new MetaTileEntityElectricHeater(new ResourceLocation("gregtech", id), GTValues.LV);
        heater.setFrontFacing(facing);
        world.placeMte(pos, heater);
        HeatContainerHandler emitter = container(heater);
        emitter.setHeatStored(emitter.getHeatCapacity());
        return emitter;
    }

    private static TestConductor placeBareSteelPipe(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing... sides) {
        TestConductor pipe = placeConductor(world, pos, 120, sides);
        pipe.getNodeData().setMaxTemperature(1350).setHeatLossPerBlock(0.015f);
        pipe.onLoad();
        return pipe;
    }

    private static MetaTileEntityHeatHatch placeHatch(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing, int tier, boolean export) {
        MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(new ResourceLocation("gregtech", "h_" + tier + export), tier, export);
        hatch.setFrontFacing(facing);
        world.placeMte(pos, hatch);
        return hatch;
    }

    private static PriorityTierHatch placePrioritySink(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing,
                                                       int tier, ThermalPriority priority, String id) {
        PriorityTierHatch hatch = new PriorityTierHatch(id, tier, priority);
        hatch.setFrontFacing(facing);
        world.placeMte(pos, hatch);
        return hatch;
    }

    private static void attachRegulator(CoverHolder holder, EnumFacing side, long fluxHuPerTick, int maxTempK) {
        CoverHeatRegulator cover = new CoverHeatRegulator(new CoverDefinition(new ResourceLocation("gregtech", "review_reg"), CoverHeatRegulator::new, ItemStack.EMPTY), holder, side);
        cover.setMaxFluxHuPerTick(fluxHuPerTick);
        cover.setMaxAllowedTargetTempK(maxTempK);
        holder.addCover(side, cover);
    }

    private static HeatContainerHandler container(MetaTileEntity mte) { return (HeatContainerHandler) mte.getCapability(CAPABILITY_HEAT_CONTAINER, null); }

    private static final class PriorityTierHatch extends MetaTileEntityHeatHatch {
        private final ThermalPriority priority;
        PriorityTierHatch(String id, int tier, ThermalPriority priority) {
            super(new ResourceLocation("gregtech", id), tier, false);
            this.priority = priority;
        }
        @Override public ThermalPriority getThermalPriority() { return priority; }
    }
}
