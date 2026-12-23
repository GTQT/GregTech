package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static gregtech.common.pipelike.heat.net.HeatNetSharedBottleneckTest.handler;
import static gregtech.common.pipelike.heat.net.HeatNetSharedBottleneckTest.route;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.attachRealRegulator;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.container;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatRegulatorHysteresisTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void sharedQuotaSurvivesOneBranchClosingOnCommitAndReopeningAtResume(boolean onPipe) {
        MetaTileEntityHeatHatch emitter = placeHeatHatch(world, HUB.west(), EAST, true);
        HeatContainerHandler source = container(emitter).enableSensibleHeat(4);
        source.setHeatStored(2048);
        HeatContainerHandler a = container(placeHeatHatch(world, HUB.north(), SOUTH, false));
        HeatContainerHandler b = container(placeHeatHatch(world, HUB.east(), WEST, false));
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        CoverHeatRegulator cover = onPipe ? attachRealRegulator(pipe.getCoverableImplementation(), WEST, 10) :
                attachRealRegulator(emitter, EAST, 10);
        cover.setMaxAllowedTargetTempK(483);
        cover.setHysteresisK(95);
        a.setHeatStored(764);
        settle(source, 1);
        assertEquals(768, a.getSensibleHeatLedger().storedHu());
        assertEquals(6, b.getSensibleHeatLedger().storedHu());
        a.changeHeatExact(-1);
        settle(source, 2);
        assertEquals(767, a.getSensibleHeatLedger().storedHu());
        assertEquals(16, b.getSensibleHeatLedger().storedHu());
        assertEquals(ThermalStatus.FLUX_CAPPED, cover.getThermalStatus(2));
        assertEquals(0, cover.getRemainingQuota(2));
        a.setHeatStored(384);
        settle(source, 3);
        assertEquals(389, a.getSensibleHeatLedger().storedHu());
        assertEquals(21, b.getSensibleHeatLedger().storedHu());
        assertEquals(2018, source.getHeatStored());
    }

    @Test
    void heldBranchCannotOverwriteFlowToAnotherReceiverInTheSameTick() {
        HeatContainerHandler a = container(placeHeatHatch(world, HUB.north().east(), WEST, false));
        HeatContainerHandler b = container(placeHeatHatch(world, HUB.east(), WEST, false));
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        CoverHeatRegulator cover = attachRealRegulator(pipe.getCoverableImplementation(), WEST, 10);
        cover.setMaxAllowedTargetTempK(483);
        cover.setHysteresisK(95);
        TestConductor branch = placeConductor(world, HUB.north(), 100, SOUTH, EAST);
        HeatNetHandler first = handler(pipe, route(a, 1, pipe, branch));
        HeatNetHandler second = handler(pipe, route(b, 1, pipe));
        a.setHeatStored(768);
        assertEquals(0, first.transferHeat(4, 600));
        a.changeHeatExact(-1);
        world.getWorldInfo().setWorldTotalTime(1);
        assertEquals(4, second.transferHeat(4, 600));
        assertEquals(0, first.transferHeat(4, 600));
        assertEquals(ThermalStatus.PASSING, cover.getThermalStatus(1));
        assertEquals(4, cover.getLastPassedHu(1));
        assertEquals(6, cover.getRemainingQuota(1));
        assertEquals(6, second.transferHeat(8, 600));
        assertEquals(0, first.transferHeat(1, 600));
        assertEquals(ThermalStatus.FLUX_CAPPED, cover.getThermalStatus(1));
    }

    @Test
    void pipeReloadDropsOnlyTheTransientReceiverLatch() {
        HeatContainerHandler input = container(placeHeatHatch(world, HUB.east(), WEST, false));
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        CoverHeatRegulator cover = attachRealRegulator(pipe.getCoverableImplementation(), WEST, 10);
        cover.setMaxAllowedTargetTempK(483);
        cover.setHysteresisK(95);
        HeatNetHandler inlet = handler(pipe, route(input, 1, pipe));
        input.setHeatStored(767);
        assertEquals(1, inlet.transferHeat(4, 600));
        input.changeHeatExact(-1);
        assertEquals(0, inlet.transferHeat(4, 600));
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertFalse(tag.getBoolean("TempLatched"));
        cover.readFromNBT(tag);
        assertEquals(1, inlet.transferHeat(4, 600));
        assertEquals(8, cover.getRemainingQuota(0));
    }

    @Test
    void legacyInputUsesTheActualFaceWithoutSpendingTheFrontQuota() {
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, HUB.east(), SOUTH, false);
        HeatContainerHandler legacy = HeatContainerHandler.receiverContainer(hatch, 1000, 673, 100);
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        HeatNetHandler inlet = handler(pipe, route(legacy, 1, pipe));
        CoverHeatRegulator front = attachRealRegulator(hatch, SOUTH, 1);
        CoverHeatRegulator west = attachRealRegulator(hatch, WEST, 4);
        CoverHeatRegulator upstream = attachRealRegulator(pipe.getCoverableImplementation(), WEST, 10);
        upstream.setMaxAllowedTargetTempK(610);
        west.setMaxAllowedTargetTempK(600);
        west.setHysteresisK(20);
        assertEquals(0, inlet.transferHeat(9, 611));
        assertEquals(ThermalStatus.TEMP_CEILING, upstream.getThermalStatus(0));
        assertEquals(ThermalStatus.TEMP_CEILING, west.getThermalStatus(0));
        assertEquals(4, inlet.transferHeat(9, 600));
        assertEquals(1, front.getRemainingQuota(0));
        assertEquals(0, west.getRemainingQuota(0));
        legacy.setTemperature(590);
        world.getWorldInfo().setWorldTotalTime(1);
        assertEquals(0, inlet.transferHeat(4, 600));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, west.getThermalStatus(1));
        assertEquals(1, legacy.transferHeat(4, 600));
        assertEquals(4, west.getRemainingQuota(1));
        assertEquals(0, front.getRemainingQuota(1));
    }

    @Test
    void legacyReceiverFaceMetersWholeHuAndHoldsAfterCommitWithoutHidingOverheat() {
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, HUB.east(), WEST, false);
        HeatContainerHandler legacy = HeatContainerHandler.receiverContainer(hatch, 1000, 673, 100);
        assertNull(legacy.getSensibleHeatLedger());
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        HeatNetHandler inlet = handler(pipe, route(legacy, 1, pipe));
        CoverHeatRegulator cover = attachRealRegulator(hatch, WEST, 5);
        cover.setMaxAllowedTargetTempK(600);
        cover.setHysteresisK(20);
        assertEquals(0, legacy.transferHeat(9, 601));
        assertEquals(ThermalStatus.TEMP_CEILING, cover.getThermalStatus(0));
        assertEquals(5, inlet.transferHeat(9, 600));
        assertEquals(600, legacy.getTemperature());
        assertEquals(0, cover.getRemainingQuota(0));
        legacy.setTemperature(599);
        world.getWorldInfo().setWorldTotalTime(1);
        assertEquals(0, inlet.transferHeat(5, 600));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, cover.getThermalStatus(1));
        assertEquals(0, inlet.transferHeat(5, 674));
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, inlet.getLastTransferFailure());
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, cover.getThermalStatus(1));
        assertEquals(5, cover.getRemainingQuota(1));
        assertEquals(5, legacy.getHeatStored());
        legacy.setTemperature(580);
        assertEquals(3, inlet.transferHeat(3, 600));
        assertEquals(8, legacy.getHeatStored());
        assertEquals(2, cover.getRemainingQuota(1));
    }

    private void settle(HeatContainerHandler source, long tick) {
        world.getWorldInfo().setWorldTotalTime(tick);
        source.update();
        HeatNet.settleWorld(world);
    }
}
