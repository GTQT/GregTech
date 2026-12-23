package gregtech.common.covers;

import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.util.TaskScheduler;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityHeatHatch;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeatConductorTestSupport;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.event.world.WorldEvent;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.testutil.HeatConductorTestSupport.placeHeatHatch;
import static net.minecraft.util.EnumFacing.WEST;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith({ HeadlessMteTestExtension.class, HeatConductorTestSupport.class })
class CoverHeatRegulatorHysteresisTest {

    private static final CoverDefinition REGULATOR = new CoverDefinition(
            new ResourceLocation("gregtech", "test_heat_band"), CoverHeatRegulator::new, ItemStack.EMPTY);
    private final QueuedUnloadTestWorld world = new QueuedUnloadTestWorld();
    private CoverHeatRegulator cover;
    private HeatContainerHandler input;

    @BeforeEach
    void setUp() {
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, new BlockPos(8, 64, 8), WEST, false);
        input = (HeatContainerHandler) hatch.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        cover = new CoverHeatRegulator(REGULATOR, hatch, WEST);
        hatch.addCover(WEST, cover);
        cover.setMaxAllowedTargetTempK(483);
        cover.setMaxFluxHuPerTick(100);
    }

    @AfterEach
    void tearDown() {
        WorldEvent.Unload unload = new WorldEvent.Unload(world);
        HeatNet.onWorldUnload(unload);
        TaskScheduler.onWorldUnload(unload);
    }

    @Test
    void loweringTheStopReclampsTheBandAtAmbient() {
        assertEquals(0, cover.getHysteresisK());
        assertEquals(483, cover.getResumeTempK());
        cover.setHysteresisK(Integer.MAX_VALUE);
        assertEquals(190, cover.getHysteresisK());
        assertEquals(293, cover.getResumeTempK());
        cover.setMaxAllowedTargetTempK(350);
        assertEquals(57, cover.getHysteresisK());
        assertEquals(293, cover.getResumeTempK());
        cover.setHysteresisK(-1);
        assertEquals(0, cover.getHysteresisK());
        assertEquals(350, cover.getResumeTempK());
    }

    @Test
    void legacyNbtKeepsImmediateRefillBelowTheCeiling() {
        NBTTagCompound old = new NBTTagCompound();
        old.setInteger("MaxTargetTempK", 483);
        old.setLong("MaxFluxHu", 100);
        cover.setHysteresisK(95);
        cover.readFromNBT(old);
        assertEquals(0, cover.getHysteresisK());
        input.setHeatStored(767);
        assertEquals(1, input.transferHeat(20, 600));
        assertEquals(0, input.transferHeat(20, 600));
        input.changeHeatExact(-1);
        assertEquals(1, input.transferHeat(20, 600));
        assertEquals(98, cover.getRemainingQuota(0));
    }

    @Test
    void reachingStopLatchesBeforeCoolingAndSurvivesReloadInsideTheBand() {
        cover.setHysteresisK(95);
        input.setHeatStored(767);
        assertEquals(1, input.transferHeat(10, 600));
        assertEquals(483, input.getSensibleHeatLedger().temperatureK());
        input.changeHeatExact(-1);
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertEquals(95, tag.getInteger("HysteresisK"));
        assertTrue(tag.getBoolean("TempLatched"));
        MetaTileEntityHeatHatch hatch = placeHeatHatch(world, new BlockPos(8, 64, 10), WEST, false);
        CoverHeatRegulator restored = new CoverHeatRegulator(REGULATOR, hatch, WEST);
        restored.readFromNBT(tag);
        hatch.addCover(WEST, restored);
        HeatContainerHandler sink = (HeatContainerHandler) hatch.getCapability(CAPABILITY_HEAT_CONTAINER, WEST);
        sink.deserializeNBT(input.serializeNBT());
        assertEquals(0, sink.transferHeat(1, 600));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, restored.getThermalStatus(0));
        assertEquals(100, restored.getRemainingQuota(0));
        assertEquals(0, restored.getLastPassedHu(0));
    }

    @Test
    void simulatedStopNeverLatchesAndDisablingHysteresisClearsARealLatch() {
        cover.setHysteresisK(95);
        input.setHeatStored(768);
        assertEquals(0, input.receiveHeat(1, 600, 673, WEST, true));
        assertEquals(ThermalStatus.IDLE, cover.getThermalStatus(0));
        input.changeHeatExact(-1);
        assertEquals(1, input.transferHeat(1, 600));
        input.changeHeatExact(-1);
        assertEquals(0, input.transferHeat(1, 600));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, cover.getThermalStatus(0));
        cover.setHysteresisK(0);
        assertEquals(ThermalStatus.IDLE, cover.getThermalStatus(0));
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertFalse(tag.getBoolean("TempLatched"));
        assertEquals(1, input.transferHeat(1, 600));
    }

    @Test
    void directWholeInputStopsWithinOneHuWithoutBlockingFractionalOffersAtZeroHysteresis() {
        cover.setMaxAllowedTargetTempK(500);
        input.setHeatStored(834);
        assertEquals(2, input.transferHeat(5, 600));
        assertEquals(0, input.transferHeat(5, 600));
        assertEquals(ThermalStatus.TEMP_CEILING, cover.getThermalStatus(0));
        assertEquals(0.5, input.receiveHeat(0.5, 600, 673, WEST, true));
        input.setHeatStored(834);
        cover.setHysteresisK(112);
        assertEquals(2, input.transferHeat(5, 600));
        input.changeHeatExact(-1);
        assertEquals(0, input.transferHeat(5, 600));
        assertEquals(ThermalStatus.HYSTERESIS_HOLD, cover.getThermalStatus(0));
        input.setHeatStored(384);
        assertEquals(5, input.transferHeat(5, 600));
    }

    @Test
    void simulatedResumeNeverChangesTheLatchOrSpendsFractionalCredit() {
        cover.setHysteresisK(95);
        input.changeHeatExact(767.75);
        assertEquals(0.25, input.receiveHeat(1, 600, 673, WEST, true));
        assertEquals(767.75, input.getSensibleHeatLedger().storedHu());
        assertEquals(100, cover.getRemainingQuota(0));
        assertEquals(ThermalStatus.IDLE, cover.getThermalStatus(0));
        assertEquals(0.25, input.receiveHeat(1, 600, 673, WEST, false));
        input.changeHeatExact(-384);
        assertEquals(388, input.getSensibleHeatLedger().temperatureK());
        assertEquals(0.75, input.receiveHeat(0.75, 600, 673, WEST, true));
        input.changeHeatExact(0.25);
        assertTrue(input.getSensibleHeatLedger().temperatureK() > 388);
        assertEquals(0, input.receiveHeat(0.75, 600, 673, WEST, false));
        assertEquals(0.25, cover.getLastPassedHu(0));
        input.changeHeatExact(-0.25);
        assertEquals(0.75, input.receiveHeat(0.75, 600, 673, WEST, false));
        assertEquals(99, cover.getRemainingQuota(0));
        assertEquals(1, cover.getLastPassedHu(0));
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertFalse(tag.getBoolean("TempLatched"));
    }

    @Test
    void aNonzeroBandDoesNotShiftTheNextCoverInInitialSync() {
        cover.setHysteresisK(95);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            cover.writeInitialSyncData(buf);
            buf.writeByte(5);
            assertTrue(buf.readBoolean());
            assertEquals(100, buf.readVarLong());
            assertEquals(483, buf.readVarInt());
            assertEquals(0, buf.readUnsignedByte());
            assertEquals(5, buf.readUnsignedByte());
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }
}
