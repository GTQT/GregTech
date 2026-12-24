package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.heat.HeatBodySpec;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.net.PcmHeatDispatchTest.PcmHatch;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.attachRealRegulator;
import static gregtech.common.pipelike.heat.net.HeatRegulatorBoundaryTest.container;
import static gregtech.testutil.HeatConductorTestSupport.placeConductor;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.EAST;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class PcmHeatBoundaryTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private final SensibleHeatLedger bed = new SensibleHeatLedger(HeatBodySpec.pcm(2, 850, 100, 2, 1000));
    private boolean previousGt6;
    private TestConductor pipe;
    private CoverHeatRegulator cover;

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

    private HeatNetHandler connect() {
        pipe = placeConductor(world, HUB, 512, WEST, EAST);
        cover = attachRealRegulator(pipe.getCoverableImplementation(), EAST, 512);
        cover.setMaxAllowedTargetTempK(850);
        cover.setHysteresisK(10);
        return (HeatNetHandler) pipe.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
    }

    private HeatNetHandler connectBed() {
        world.placeMte(HUB.east(), new PcmHatch(bed));
        return connect();
    }

    static Stream<Arguments> lastUnits() {
        return Stream.of(Arguments.of(1164.0, Math.ulp(1164.0) / 8, 0.0f),
                Arguments.of(Math.nextUp(1213.0), 0.0, 0.0f),
                Arguments.of(1213.01, 0.0, 0.01f),
                Arguments.of(1214 - (1.0 - 0.01f) + 9.99e-10, 0.0, 0.01f));
    }

    @ParameterizedTest
    @MethodSource("lastUnits")
    void finalWholeUnitFillsButNeverExceedsTheLatentCeiling(double initial, double correction, float loss) {
        HeatNetHandler inlet = connectBed();
        pipe.getNodeData().setHeatLossPerBlock(loss);
        bed.restore(initial, correction);
        if (initial == 1164) assertEquals(49, inlet.transferHeat(49, 873));
        world.getWorldInfo().setWorldTotalTime(1);
        assertEquals(1, inlet.transferHeat(1, 873));
        assertEquals(1214, bed.storedHu());
        assertEquals(0, bed.compensationHu());
        assertEquals(511, pipe.remainingTransferHu());
        assertEquals(511, cover.getRemainingQuota(1));
        world.getWorldInfo().setWorldTotalTime(2);
        assertEquals(0, inlet.transferHeat(1, 873));
        assertEquals(ThermalStatus.TEMP_CEILING, cover.getThermalStatus(2));
        bed.change(-1);
        assertEquals(0, inlet.transferHeat(1, 873));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, cover.getThermalStatus(2));
        bed.restore(1094, Math.ulp(1094.0) / 8);
        assertEquals(0, inlet.transferHeat(1, 873));
        bed.restore(1094, 0);
        assertEquals(840, bed.temperatureK());
        assertEquals(1, inlet.transferHeat(1, 873));
        assertEquals(1094 + (1.0 - loss), bed.storedHu());
    }

    @Test
    void positiveCorrectionBeyondTheStepToleranceLatchesBeforeAllocation() {
        HeatNetHandler inlet = connectBed();
        double nearStop = 1213.0 + 1e-9;
        bed.restore(nearStop, Math.ulp(nearStop) / 8);
        assertEquals(0, inlet.transferHeat(1, 873));
        assertEquals(ThermalStatus.TEMP_CEILING, cover.getThermalStatus(0));
        bed.change(-1);
        assertEquals(0, inlet.transferHeat(1, 873));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, cover.getThermalStatus(0));
        assertEquals(512, cover.getRemainingQuota(0));
        assertEquals(512, pipe.remainingTransferHu());
    }

    @Test
    void solidBoundaryNeverRoundsUpOrLatchesTheLiquidCeiling() {
        HeatNetHandler inlet = connectBed();
        bed.restore(Math.nextUp(1113.0), 0);
        assertEquals(0, inlet.transferHeat(1, 850));
        assertEquals(Math.nextUp(1113.0), bed.storedHu());
        bed.restore(1113, Math.ulp(1.0) / 8);
        assertEquals(0, inlet.transferHeat(1, 850));
        bed.restore(1114, 0);
        assertEquals(0, inlet.transferHeat(1, 850));
        assertEquals(ThermalStatus.IDLE, cover.getThermalStatus(0));
        assertEquals(512, cover.getRemainingQuota(0));
        assertEquals(1, inlet.transferHeat(1, 873));
        assertEquals(1115, bed.storedHu());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void pcmEmitterStopsAtFirstContactWithMeltingOrRatedReceiver(boolean working) {
        SensibleHeatLedger donor = new SensibleHeatLedger(bed.spec());
        donor.restore(working ? 1194 : 1234, 0);
        HeatContainerHandler source = emitter(donor);
        SensibleHeatLedger target = bed;
        if (working) {
            HeatContainerHandler hatch = container(placeHeatHatch(world, HUB.east(), WEST, false));
            hatch.setMaxTemperature(850);
            hatch.setHeatStored(1516);
            target = hatch.getSensibleHeatLedger();
            connect();
        } else {
            bed.restore(1164, 0);
            connectBed();
        }
        double before = donor.storedHu();
        for (int tick = 1; tick <= 2; tick++) {
            world.getWorldInfo().setWorldTotalTime(tick);
            HeatNet.enqueueSource(world, source);
            HeatNet.settleWorld(world);
            assertEquals(before - 20, donor.storedHu());
            assertEquals(working ? 1536 : 1184, target.storedHu());
            assertEquals(850, donor.temperatureK());
            assertEquals(850, target.temperatureK());
            assertEquals(tick == 1 ? 492 : 512, cover.getRemainingQuota(tick));
        }
    }

    private HeatContainerHandler emitter(SensibleHeatLedger donor) {
        MetaTileEntityHeatHatch output = placeHeatHatch(world, HUB.west(), EAST, true);
        return new HeatContainerHandler(output, 1514, 1000, 0, 512) {
            @Override public SensibleHeatLedger getSensibleHeatLedger() { return donor; }
            @Override public boolean canOutputHeat(EnumFacing side) { return side == EAST && donor.storedHu() > 0; }
            @Override public double getConductance() { return 8; }
            @Override public double outputBudget() { return Math.min(512, donor.storedHu()); }
            @Override public void debitOutput(double spent) { assertEquals(-spent, donor.change(-spent)); }
        };
    }
}
