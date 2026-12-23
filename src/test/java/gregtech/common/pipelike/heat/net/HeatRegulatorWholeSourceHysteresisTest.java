package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.capability.impl.RecipeFailureCode;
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

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class HeatRegulatorWholeSourceHysteresisTest {

    private static final BlockPos HUB = new BlockPos(8, 64, 8);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private boolean previousGt6;
    private MetaTileEntityHeatHatch emitter;
    private MetaTileEntityHeatHatch sink;
    private HeatContainerHandler source;
    private HeatContainerHandler input;

    @BeforeEach
    void setUp() {
        previousGt6 = ConfigHolder.machines.gt6StylePipesCables;
        ConfigHolder.machines.gt6StylePipesCables = true;
        emitter = placeHeatHatch(world, HUB.west(), EAST, true);
        sink = placeHeatHatch(world, HUB.east(), WEST, false);
        source = container(emitter);
        source.setHeatStored(512);
        source.setTemperature(600);
        input = container(sink);
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.machines.gt6StylePipesCables = previousGt6;
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @ParameterizedTest
    @CsvSource({ "500,0,768,68,true", "500,0,768,68,false", "483,0.05,700,71,true", "483,0.05,700,71,false" })
    void lastDeliverableUnitLatchesUntilExactResume(int stop, float loss, int initial, int debit, boolean face) {
        assertNull(source.getSensibleHeatLedger());
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        pipe.getNodeData().setHeatLossPerBlock(loss);
        CoverHeatRegulator cover = attachRealRegulator(face ? sink : emitter, face ? WEST : EAST, 100);
        cover.setMaxAllowedTargetTempK(stop);
        cover.setHysteresisK(stop - 388);
        input.setHeatStored(initial);
        settle(1);
        double delivered = initial + debit * (1.0 - loss);
        assertEquals(delivered, input.getSensibleHeatLedger().storedHu(), 1e-9);
        assertEquals(512 - debit, source.getHeatStored());
        input.changeHeatExact(-1);
        settle(2);
        assertEquals(delivered - 1, input.getSensibleHeatLedger().storedHu(), 1e-9);
        assertEquals(512 - debit, source.getHeatStored());
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, cover.getThermalStatus(2));
        assertEquals(100, cover.getRemainingQuota(2));
        input.setHeatStored(384);
        assertEquals(388, input.getSensibleHeatLedger().temperatureK());
        settle(3);
        assertEquals(384 + 100 * (1.0 - loss), input.getSensibleHeatLedger().storedHu(), 1e-9);
        assertEquals(412 - debit, source.getHeatStored());
    }

    @Test
    void aFullPeerEmitterIsNeitherAnInletNorATemperatureTarget() {
        MetaTileEntityHeatHatch peer = placeHeatHatch(world, HUB.north(), SOUTH, true);
        HeatContainerHandler output = container(peer);
        output.setHeatStored(output.getHeatCapacity());
        output.setTemperature(600);
        CoverHeatRegulator peerCover = band(attachRealRegulator(peer, SOUTH, 100));
        CoverHeatRegulator shared = band(attachRealRegulator(emitter, EAST, 100));
        placeConductor(world, HUB, 100, WEST, EAST, NORTH);
        settle(1);
        assertEquals(100, input.getHeatStored());
        assertEquals(ThermalStatus.IDLE, peerCover.getThermalStatus(1));
        assertFalse(latched(peerCover));
        output.setTemperature(482);
        assertTrue(shared.allowsHeatTarget(output, false, 1, true));
        assertEquals(0, output.transferHeat(1, 700));
        assertEquals(RecipeFailureCode.NONE, output.getLastThermalFailure());
    }

    @Test
    void overheatedRouteCannotLatchAndHeldRouteCannotMaskItsWarning() {
        input.setMaxTemperature(573);
        input.setHeatStored(1200);
        CoverHeatRegulator hot = band(attachRealRegulator(sink, WEST, 100));
        MetaTileEntityHeatHatch other = placeHeatHatch(world, HUB.north().east(), WEST, false);
        HeatContainerHandler held = container(other);
        CoverHeatRegulator cold = band(attachRealRegulator(other, WEST, 100));
        held.setHeatStored(768);
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, NORTH, EAST);
        TestConductor branch = placeConductor(world, HUB.north(), 100, SOUTH, EAST);
        CoverHeatRegulator shared = band(attachRealRegulator(pipe.getCoverableImplementation(), WEST, 100));
        HeatNetHandler inlet = handler(pipe, route(input, 1, pipe), route(held, 1, pipe, branch));
        assertEquals(0, inlet.transferHeat(4, 600));
        assertFalse(latched(hot));
        assertTrue(latched(cold));
        held.changeHeatExact(-1);
        world.getWorldInfo().setWorldTotalTime(1);
        assertEquals(0, inlet.transferHeat(4, 600));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, cold.getThermalStatus(1));
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, shared.getThermalStatus(1));
        assertEquals(RecipeFailureCode.PIPE_TEMP_MISMATCH, inlet.getLastTransferFailure());
        assertEquals(100, shared.getRemainingQuota(1));
        input.setHeatStored(900);
        assertTrue(shared.allowsHeatTarget(input, false, 1, true));
    }

    @Test
    void mirroredStorageLatchesAtPhysicalCapacityAndStillRejectsOverheatWhileHeld() {
        SensibleHeatLedger mirror = new SensibleHeatLedger(1024, 600);
        HeatContainerHandler storage = mirroredInput(mirror);
        mirror.restore(768, 0);
        CoverHeatRegulator cover = band(attachRealRegulator(sink, WEST, 100));
        cover.setMaxAllowedTargetTempK(600);
        TestConductor pipe = placeConductor(world, HUB, 100, WEST, EAST);
        HeatNetHandler inlet = handler(pipe, route(storage, 1, pipe));
        assertEquals(0, inlet.transferHeat(2, 601));
        assertFalse(latched(cover));
        assertEquals(0, inlet.transferHeat(2, 600));
        assertTrue(latched(cover));
        mirror.change(-1);
        assertEquals(0, storage.receiveHeat(2, 600, 600, WEST, false));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, cover.getThermalStatus(0));
        assertEquals(0, storage.receiveHeat(2, 601, 600, WEST, false));
        assertEquals(601, storage.getLastOverheatAttemptTemperature());
        assertEquals(0, storage.receiveHeat(2, 600, 600, WEST, false));
        assertEquals(ThermalStatus.SOURCE_OVERHEAT, cover.getThermalStatus(0));
    }

    private HeatContainerHandler mirroredInput(SensibleHeatLedger mirror) {
        return new HeatContainerHandler(sink, 0, 293, 0, 0) {
            @Override public long getMaxInputHeatFlow() { return 100; }
            @Override public int getMaxTemperature() { return 600; }
            @Override public long getHeatCapacity() { return 768; }
            @Override public long getHeatStored() { return (long) mirror.storedHu(); }
            @Override public boolean canAcceptHeat() { return getHeatStored() < getHeatCapacity(); }
            @Override public SensibleHeatLedger getSensibleHeatLedger() { return mirror; }
            @Override public double receiveHeat(double offer, double sourceK, int limit, boolean simulate) {
                if (!simulate && sourceK > getMaxTemperature()) rejectOverheat((int) sourceK, 0);
                return 0;
            }
        };
    }

    private static CoverHeatRegulator band(CoverHeatRegulator cover) {
        cover.setMaxAllowedTargetTempK(483);
        cover.setHysteresisK(95);
        return cover;
    }

    private static boolean latched(CoverHeatRegulator cover) {
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        return tag.getBoolean("TempLatched");
    }

    private void settle(long tick) {
        world.getWorldInfo().setWorldTotalTime(tick);
        source.update();
        HeatNet.settleWorld(world);
    }
}
