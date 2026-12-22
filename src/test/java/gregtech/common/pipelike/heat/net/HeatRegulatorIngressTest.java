package gregtech.common.pipelike.heat.net;

import gregtech.api.GTValues;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;
import gregtech.common.covers.CoverHeatRegulator;
import gregtech.common.covers.CoverHeatRegulator.RedstoneMode;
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

import java.util.List;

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
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatRegulatorIngressTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;
    private DualHatch sink;
    private HeatContainerHandler input;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
        sink = new DualHatch();
        world.placeMte(HUB, sink);
        input = container(sink);
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @Test
    void directAndPipedSourcesUseIndependentNonFrontQuotas() {
        CoverHeatRegulator north = attachRealRegulator(sink, NORTH, 7);
        CoverHeatRegulator east = attachRealRegulator(sink, EAST, 11);
        HeatContainerHandler direct = source(HUB.north(), SOUTH);
        HeatContainerHandler piped = source(HUB.east(2), WEST);
        placeConductor(world, HUB.east(), 100, WEST, EAST);
        direct.update();
        piped.update();
        HeatNet.settleWorld(world);
        assertEquals(SOUTH, sink.getFrontFacing());
        assertEquals(18, input.getHeatStored());
        assertEquals(2041, direct.getHeatStored());
        assertEquals(2037, piped.getHeatStored());
        assertEquals(7, north.getLastPassedHu(0));
        assertEquals(11, east.getLastPassedHu(0));
        assertEquals(0, north.getRemainingQuota(0));
        assertEquals(0, east.getRemainingQuota(0));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void bothRoutesRespectTheActualInletTemperatureCeiling(boolean piped) {
        CoverHeatRegulator cover = attachRealRegulator(sink, piped ? EAST : NORTH, 100);
        cover.setMaxAllowedTargetTempK(473);
        HeatContainerHandler emitter = piped ? source(HUB.east(2), WEST) : source(HUB.north(), SOUTH);
        if (piped) placeConductor(world, HUB.east(), 100, WEST, EAST);
        SensibleHeatLedger ledger = input.getSensibleHeatLedger();
        double ceiling = SensibleHeatLedger.maximumHu(ledger.spec(), 473);
        input.changeHeatExact(ceiling - 12);
        emitter.update();
        HeatNet.settleWorld(world);
        assertEquals(ceiling, ledger.storedHu(), 1e-9);
        assertEquals(12, cover.getLastPassedHu(0), 1e-9);
        world.getWorldInfo().setWorldTotalTime(1);
        emitter.update();
        HeatNet.settleWorld(world);
        assertEquals(ThermalStatus.TEMP_CEILING, cover.getThermalStatus(1));
        assertEquals(100, cover.getRemainingQuota(1));
        assertEquals(ceiling, ledger.storedHu(), 1e-9);
    }

    @Test
    void fractionalPrepaymentsStayOnTheirInletThroughManualAndRedstoneStops() {
        CoverHeatRegulator north = attachRealRegulator(sink, NORTH, 1);
        CoverHeatRegulator east = attachRealRegulator(sink, EAST, 1);
        assertEquals(0.25, input.receiveHeat(0.25, 600, 673, NORTH, false));
        assertEquals(0.375, input.receiveHeat(0.375, 600, 673, EAST, false));
        assertEquals(0.25, north.getLastPassedHu(0));
        assertEquals(0.375, east.getLastPassedHu(0));
        north.setWorkingEnabled(false);
        assertEquals(0, input.receiveHeat(0.75, 600, 673, NORTH, false));
        assertEquals(ThermalStatus.MANUAL_OFF, north.getThermalStatus(0));
        north.setWorkingEnabled(true);
        north.setRedstoneMode(RedstoneMode.HIGH);
        assertEquals(0, input.receiveHeat(0.75, 600, 673, NORTH, false));
        assertEquals(ThermalStatus.REDSTONE_OFF, north.getThermalStatus(0));
        north.setRedstoneMode(RedstoneMode.LOW);
        assertEquals(0, north.getRemainingQuota(0));
        assertEquals(0.75, input.receiveHeat(1, 600, 673, NORTH, false));
        assertEquals(0.625, input.receiveHeat(1, 600, 673, EAST, false));
        assertEquals(2, input.getSensibleHeatLedger().storedHu());
        assertEquals(1, north.getLastPassedHu(0));
        assertEquals(1, east.getLastPassedHu(0));
    }

    @Test
    void simulatedLimitAndOverheatCannotReplaceLastRealReading() {
        CoverHeatRegulator cover = attachRealRegulator(sink, EAST, 10);
        assertEquals(4, input.receiveHeat(4, 600, 673, EAST, false));
        assertEquals(6, input.receiveHeat(12, 600, 673, EAST, true));
        assertEquals(0, input.receiveHeat(2, 700, 673, EAST, true));
        assertEquals(ThermalStatus.PASSING, cover.getThermalStatus(0));
        assertEquals(6, cover.getRemainingQuota(0));
        assertEquals(4, cover.getLastPassedHu(0));
        assertEquals(6, input.receiveHeat(12, 600, 673, EAST, false));
        assertEquals(0, input.receiveHeat(1, 600, 673, EAST, false));
        assertEquals(ThermalStatus.FLUX_CAPPED, cover.getThermalStatus(0));
        assertEquals(10, cover.getLastPassedHu(1));
        assertEquals(0, cover.getLastPassedHu(2));
        assertEquals(ThermalStatus.IDLE, cover.getThermalStatus(2));
    }

    @Test
    void switchingGatesPreservesCachedRoutesAndSpentQuota() {
        CoverHeatRegulator cover = attachRealRegulator(sink, EAST, 10);
        placeHeatHatch(world, HUB.east(2), WEST, true);
        BlockPos pos = HUB.east();
        TestConductor pipe = placeConductor(world, pos, 100, EAST, WEST);
        IHeatable inlet = pipe.getCapability(CAPABILITY_HEAT_CONTAINER, EAST);
        HeatNet net = WorldHNet.getWorldHNet(world).getNetFromPos(pos);
        assertEquals(4, inlet.transferHeat(4, 600));
        List<HeatRoutePath> routes = net.getNetData(pos);
        cover.setRedstoneMode(RedstoneMode.HIGH);
        cover.onRedstoneInputSignalChange(0);
        assertEquals(0, inlet.transferHeat(8, 600));
        cover.setRedstoneMode(RedstoneMode.LOW);
        cover.setWorkingEnabled(false);
        assertEquals(0, inlet.transferHeat(8, 600));
        cover.setWorkingEnabled(true);
        assertSame(routes, net.getNetData(pos));
        assertEquals(6, inlet.transferHeat(8, 600));
        assertEquals(10, input.getHeatStored());
        assertEquals(90, pipe.remainingTransferHu());
    }

    private HeatContainerHandler source(BlockPos pos, EnumFacing facing) {
        HeatContainerHandler source = container(placeHeatHatch(world, pos, facing, true)).enableSensibleHeat(4);
        source.setHeatStored(2048);
        return source;
    }

    private static final class DualHatch extends MetaTileEntityHeatHatch {

        DualHatch() {
            super(new ResourceLocation("gregtech", "test_dual_heat_hatch"), GTValues.LV, false);
            setFrontFacing(SOUTH);
            ((HeatContainerHandler) heatable).setSideInputCondition(side -> side == NORTH || side == EAST);
        }

        @Override
        public <T> T getCapability(Capability<T> capability, EnumFacing side) {
            if (capability == CAPABILITY_HEAT_CONTAINER) {
                return side == null || side == NORTH || side == EAST ? CAPABILITY_HEAT_CONTAINER.cast(heatable) : null;
            }
            return super.getCapability(capability, side);
        }
    }
}
