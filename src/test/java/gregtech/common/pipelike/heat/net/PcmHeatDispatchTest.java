package gregtech.common.pipelike.heat.net;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.heat.HeatBodySpec;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.HeatConductorTestSupport.TestConductor;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.attachRealRegulator;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.container;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.NORTH;
import static net.minecraft.util.EnumFacing.SOUTH;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class PcmHeatDispatchTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private final SensibleHeatLedger bed = new SensibleHeatLedger(HeatBodySpec.pcm(2, 850, 100, 2, 1000));
    private boolean previousGt6;
    private HeatContainerHandler west;
    private HeatContainerHandler north;
    private PcmHatch sink;
    private TestConductor pipe;
    private HeatNetHandler inlet;
    private CoverHeatRegulator cover;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
        west = container(placeHeatHatch(world, HUB.west(), EAST, true));
        north = container(placeHeatHatch(world, HUB.north(), SOUTH, true));
        sink = new PcmHatch(bed);
        world.placeMte(HUB.east(), sink);
        pipe = placeConductor(world, HUB, 512, WEST, NORTH, EAST);
        cover = attachRealRegulator(pipe.getCoverableImplementation(), EAST, 512);
        cover.setMaxAllowedTargetTempK(850);
        cover.setHysteresisK(10);
        inlet = (HeatNetHandler) pipe.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @Test
    void physicalGradientChargesTheEntireRegulatedPlateau() {
        bed.restore(1114, 0);
        prepareSource(west, 873, 4);
        west.update();
        HeatNet.settleWorld(world);
        assertEquals(1114 + 4 * (873 - 850), bed.storedHu());
        world.getWorldInfo().setWorldTotalTime(1);
        west.update();
        HeatNet.settleWorld(world);
        assertEquals(1214, bed.storedHu());
        assertEquals(1948, west.getHeatStored());
        assertEquals(504, cover.getRemainingQuota(1));
        assertEquals(0, inlet.transferHeat(1, 873));
        assertEquals(1214, bed.storedHu());
    }

    @Test
    void wholeSourceAtMeltingPointCanPreheatButCannotMelt() {
        bed.restore(Math.nextUp(1113.0), 0);
        assertEquals(0, inlet.transferHeat(1, 850));
        assertEquals(Math.nextUp(1113.0), bed.storedHu());
        bed.restore(1094, 0);
        assertEquals(20, inlet.transferHeat(200, 850));
        assertEquals(1114, bed.storedHu());
        assertEquals(0, inlet.transferHeat(200, 850));
        assertEquals(492, cover.getRemainingQuota(0));
        assertEquals(50, inlet.transferHeat(50, 873));
        assertEquals(0, inlet.transferHeat(200, 850));
        assertEquals(1164, bed.storedHu());
        assertEquals(442, pipe.remainingTransferHu());
        assertEquals(442, cover.getRemainingQuota(0));
    }

    @Test
    void receiverLatchesAtLiquidBoundaryAndReopensExactlyAt840K() {
        cover.setMaxAllowedTargetTempK(1000);
        CoverHeatRegulator face = attachRealRegulator(sink, WEST, 512);
        face.setMaxAllowedTargetTempK(850);
        face.setHysteresisK(10);
        bed.restore(1114, 0);
        assertEquals(100, inlet.transferHeat(200, 873));
        assertEquals(SensibleHeatLedger.maximumHu(bed.spec(), 850), bed.storedHu());
        bed.change(-1);
        world.getWorldInfo().setWorldTotalTime(1);
        assertEquals(0, inlet.transferHeat(100, 873));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, face.getThermalStatus(1));
        bed.restore(1095, 0);
        assertEquals(0, inlet.transferHeat(100, 873));
        bed.change(-1);
        assertEquals(SensibleHeatLedger.minimumHu(bed.spec(), 840), bed.storedHu());
        assertEquals(120, inlet.transferHeat(200, 873));
        assertEquals(1214, bed.storedHu());
    }

    @Test
    void excessivePhysicalTemperatureWarnsEvenWithALowerRegulatorCeiling() {
        bed.restore(1214, 0);
        assertEquals(0, inlet.transferHeat(40, 873));
        assertEquals(ThermalStatus.TEMP_CEILING, cover.getThermalStatus(0));
        assertEquals(0, inlet.transferHeat(40, 1001));
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, inlet.getLastTransferFailure());
        assertEquals(1000, inlet.getLastTransferOverheatLimit());
        assertEquals(1001, inlet.getOverheatWarning().getSourceTemperature());
        assertEquals(1001, sink.input.getLastOverheatAttemptTemperature());
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, cover.getThermalStatus(0));
        assertEquals(512, cover.getRemainingQuota(0));
        assertEquals(512, pipe.remainingTransferHu());
        assertEquals(1214, bed.storedHu());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void equalKelvinLimitsHaveDistinctSolidAndLiquidBudgets(boolean hotFirst) {
        bed.restore(1113, 0);
        prepareSource(west, 850, 8);
        prepareSource(north, 873, 8);
        (hotFirst ? north : west).update();
        (hotFirst ? west : north).update();
        HeatNet.settleWorld(world);
        assertEquals(2047, west.getHeatStored());
        assertEquals(1948, north.getHeatStored());
        assertEquals(1214, bed.storedHu());
        assertEquals(411, pipe.remainingTransferHu());
        assertEquals(411, cover.getRemainingQuota(0));
    }

    private static void prepareSource(HeatContainerHandler source, int rating, double conductance) {
        source.setMaxTemperature(rating);
        source.enableSensibleHeat(conductance);
        source.setHeatStored(2048);
    }

    static final class PcmHatch extends MetaTileEntityHeatHatch {

        private final SensibleHeatLedger bed;
        private final HeatContainerHandler input = new HeatContainerHandler(this, 1514, 1000, 512, 0) {
            @Override public SensibleHeatLedger getSensibleHeatLedger() { return bed; }
            @Override public long getHeatStored() { return (long) bed.storedHu(); }
            @Override public boolean canAcceptHeat() { return bed.remainingHu() > 0; }
            @Override public double inputBudget() { return Math.min(512, bed.remainingHu()); }

            @Override
            public double receiveHeat(double offer, double sourceK, int limitK, boolean simulate) {
                double accepted = Math.min(offer, inputBudget());
                return simulate ? accepted : bed.change(accepted);
            }
        };

        PcmHatch(SensibleHeatLedger bed) {
            super(new ResourceLocation("gregtech", "test_pcm_hatch"), GTValues.MV, false);
            this.bed = bed;
            setFrontFacing(WEST);
        }

        @Override
        public <T> T getCapability(Capability<T> capability, EnumFacing side) {
            return capability == CAPABILITY_HEAT_CONTAINER && (side == null || side == WEST) ?
                    CAPABILITY_HEAT_CONTAINER.cast(input) : super.getCapability(capability, side);
        }
    }
}
