package gregtech.common.pipelike.heat.net;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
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
class HeatNetPhase2ADeltaRegressionTest {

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
    void twoProductionMvOutputHatchesShareSubHuRegulatedQuotasFairlyOverTwoHundredTicks() {
        double eff = 1.0 - 0.015f;
        for (long quota = 1L; quota <= 3L; quota++) {
            for (boolean firstBeforeSecond : new boolean[] { true, false }) {
                QueuedUnloadTestWorld world = newWorld();
                HeatContainerHandler s1 = seedMvOut(world, ORIGIN.west(), EAST, "mv_out_1");
                HeatContainerHandler s2 = seedMvOut(world, ORIGIN.south(), NORTH, "mv_out_2");
                placeBareSteelPipe(world, ORIGIN, WEST, SOUTH, EAST);
                MetaTileEntityHeatHatch mvIn = placeHatch(world, ORIGIN.east(), WEST, GTValues.MV, false);
                attachRegulator(mvIn, WEST, quota, 2200);
                for (long tick = 1L; tick <= 200L; tick++) {
                    world.getWorldInfo().setWorldTotalTime(tick);
                    (firstBeforeSecond ? s1 : s2).update();
                    (firstBeforeSecond ? s2 : s1).update();
                    HeatNet.settleWorld(world);
                }
                long spent1 = 5000L - s1.getHeatStored();
                long spent2 = 5000L - s2.getHeatStored();
                assertEquals(100L * quota, spent1);
                assertEquals(100L * quota, spent2);
                assertEquals((spent1 + spent2) * eff, container(mvIn).getSensibleHeatLedger().storedHu(), 1e-9);
            }
        }
    }

    @Test
    void allSixPermutationsOfNestedHeterogeneousTemperatureCeilingsSaturateSharedTrunk() {
        int[][] perms = { { 0, 1, 2 }, { 0, 2, 1 }, { 1, 0, 2 }, { 1, 2, 0 }, { 2, 0, 1 }, { 2, 1, 0 } };
        for (int[] perm : perms) {
            QueuedUnloadTestWorld world = newWorld();
            HeatContainerHandler h303 = placeFullLvHeater(world, ORIGIN.west(), EAST, "h303");
            HeatContainerHandler h304 = placeFullLvHeater(world, ORIGIN.south(), NORTH, "h304");
            HeatContainerHandler hUncapped = placeFullLvHeater(world, ORIGIN.up(), DOWN, "hmax");
            attachRegulator(h303.getMetaTileEntity(), EAST, 400L, 303);
            attachRegulator(h304.getMetaTileEntity(), NORTH, 400L, 304);
            TestConductor trunk = placeBareSteelPipe(world, ORIGIN, WEST, SOUTH, UP, EAST);
            HeatContainerHandler sink = container(placeHatch(world, ORIGIN.east(), WEST, GTValues.LV, false));
            HeatContainerHandler[] sources = { h303, h304, hUncapped };
            world.getWorldInfo().setWorldTotalTime(1L);
            for (int idx : perm) sources[idx].update();
            HeatNet.settleWorld(world);
            assertEquals(0.0, trunk.remainingTransferHu(), 1e-9);
            assertEquals(120.0 * (1.0 - 0.015f), sink.getSensibleHeatLedger().storedHu(), 1e-9);
        }
    }

    @Test
    void largeActiveRouteCountsReusePreallocatedSortAndCeilingPoolsWithoutReallocation() {
        for (int routeCount : new int[] { 32, 64, 128 }) {
            QueuedUnloadTestWorld world = newWorld();
            HeatNetHandler.Dispatch dispatch = new HeatNetHandler.Dispatch();
            int sinks = routeCount / 4;
            HeatContainerHandler[] emitters = buildManifold(world, sinks);
            world.getWorldInfo().setWorldTotalTime(1L);
            for (HeatContainerHandler emitter : emitters) dispatch.enqueue(emitter);
            dispatch.settle(world);
            Object[] orderedRef = (Object[]) dispatch.orderedBufferRef();
            Object[] scratchRef = (Object[]) dispatch.sortScratchRef();
            HeatNetHandler.CeilingKey[] ceilingPoolRef = dispatch.ceilingPoolRef();
            HeatNetHandler.CeilingKey firstKey = ceilingPoolRef[0];
            HeatNetHandler.CeilingKey lastKey = ceilingPoolRef[sinks - 1];
            assertTrue(orderedRef.length >= routeCount && firstKey != null && lastKey != null);
            for (long tick = 2L; tick <= 6L; tick++) {
                world.getWorldInfo().setWorldTotalTime(tick);
                for (HeatContainerHandler emitter : emitters) dispatch.enqueue(emitter);
                dispatch.settle(world);
                assertSame(orderedRef, dispatch.orderedBufferRef());
                assertSame(scratchRef, dispatch.sortScratchRef());
                assertSame(ceilingPoolRef, dispatch.ceilingPoolRef());
                assertSame(firstKey, dispatch.ceilingPoolRef()[0]);
                assertSame(lastKey, dispatch.ceilingPoolRef()[sinks - 1]);
            }
        }
    }

    private HeatContainerHandler[] buildManifold(QueuedUnloadTestWorld world, int sinks) {
        HeatContainerHandler[] emitters = new HeatContainerHandler[4];
        for (int i = 0; i < sinks; i++) {
            BlockPos pipePos = ORIGIN.east(i);
            placeBareSteelPipe(world, pipePos, WEST, EAST, NORTH, SOUTH);
            placeHatch(world, pipePos.south(), NORTH, GTValues.HV, false);
            if (i < 4) emitters[i] = seedMvOut(world, pipePos.north(), SOUTH, "src_" + i);
        }
        return emitters;
    }

    private QueuedUnloadTestWorld newWorld() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
        worlds.add(world);
        return world;
    }

    static HeatContainerHandler seedMvOut(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing, String id) {
        MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(new ResourceLocation("gregtech", id), GTValues.MV, true);
        hatch.setFrontFacing(facing);
        world.placeMte(pos, hatch);
        HeatContainerHandler emitter = container(hatch);
        emitter.setHeatStored(5000L);
        emitter.setTemperature(873);
        return emitter;
    }
    static HeatContainerHandler placeFullLvHeater(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing, String id) {
        MetaTileEntityElectricHeater heater = new MetaTileEntityElectricHeater(new ResourceLocation("gregtech", id), GTValues.LV);
        heater.setFrontFacing(facing);
        world.placeMte(pos, heater);
        HeatContainerHandler emitter = container(heater);
        emitter.setHeatStored(emitter.getHeatCapacity());
        return emitter;
    }
    static TestConductor placeBareSteelPipe(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing... sides) {
        TestConductor pipe = placeConductor(world, pos, 120, sides);
        pipe.getNodeData().setMaxTemperature(1350).setHeatLossPerBlock(0.015f);
        pipe.onLoad();
        return pipe;
    }
    static MetaTileEntityHeatHatch placeHatch(QueuedUnloadTestWorld world, BlockPos pos, EnumFacing facing, int tier, boolean export) {
        MetaTileEntityHeatHatch hatch = new MetaTileEntityHeatHatch(new ResourceLocation("gregtech", "dh_" + pos.getX() + pos.getZ()), tier, export);
        hatch.setFrontFacing(facing);
        world.placeMte(pos, hatch);
        return hatch;
    }
    static void attachRegulator(CoverHolder holder, EnumFacing side, long fluxHuPerTick, int maxTempK) {
        CoverHeatRegulator cover = new CoverHeatRegulator(new CoverDefinition(new ResourceLocation("gregtech", "delta_reg"), CoverHeatRegulator::new, ItemStack.EMPTY), holder, side);
        cover.setMaxFluxHuPerTick(fluxHuPerTick);
        cover.setMaxAllowedTargetTempK(maxTempK);
        holder.addCover(side, cover);
    }
    static HeatContainerHandler container(MetaTileEntity mte) { return (HeatContainerHandler) mte.getCapability(CAPABILITY_HEAT_CONTAINER, null); }
}
