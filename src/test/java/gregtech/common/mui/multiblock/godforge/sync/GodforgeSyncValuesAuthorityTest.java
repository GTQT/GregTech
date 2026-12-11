package gregtech.common.mui.multiblock.godforge.sync;

import gregtech.common.metatileentities.multi.electric.godforge.color.ForgeOfGodsStarColor;
import gregtech.common.metatileentities.multi.electric.godforge.upgrade.ForgeOfGodsUpgrade;
import gregtech.common.metatileentities.multi.electric.godforge.util.ForgeOfGodsData;

import net.minecraft.network.PacketBuffer;

import com.cleanroommc.modularui.utils.serialization.ByteBufAdapters;
import com.cleanroommc.modularui.value.sync.BigIntSyncValue;
import com.cleanroommc.modularui.value.sync.BooleanSyncValue;
import com.cleanroommc.modularui.value.sync.GenericListSyncHandler;
import com.cleanroommc.modularui.value.sync.IntSyncValue;
import com.cleanroommc.modularui.value.sync.LongSyncValue;
import com.cleanroommc.modularui.value.sync.StringSyncValue;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GodforgeSyncValuesAuthorityTest {

    private static void sendServerInt(IntSyncValue syncValue, int forgedValue) throws IOException {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(forgedValue);
        syncValue.readOnServer(0, buf);
    }

    private static void sendServerLong(LongSyncValue syncValue, long forgedValue) throws IOException {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarLong(forgedValue);
        syncValue.readOnServer(0, buf);
    }

    private static void sendServerBool(BooleanSyncValue syncValue, boolean forgedValue) throws IOException {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeBoolean(forgedValue);
        syncValue.readOnServer(0, buf);
    }

    @Test
    void serverAuthoritativeSyncValuesRejectForgedPacketsWhileClientReceivesS2C() throws IOException {
        ForgeOfGodsData serverData = new ForgeOfGodsData();
        serverData.setStellarFuelAmount(12);
        serverData.setInternalBattery(34);
        serverData.setFuelConsumption(500L);
        serverData.setRendererDisabled(false);

        sendServerInt(SyncValues.createS2CIntSync(false,
                serverData::getStellarFuelAmount, serverData::setStellarFuelAmount), 999_999);
        sendServerInt(SyncValues.createS2CIntSync(false,
                serverData::getInternalBattery, serverData::setInternalBattery), 999_999);
        sendServerLong(SyncValues.createS2CLongSync(false,
                serverData::getFuelConsumption, serverData::setFuelConsumption), 1L);
        sendServerBool(SyncValues.createS2CBooleanSync(false,
                serverData::isRendererDisabled, serverData::setRendererDisabled), true);

        assertEquals(12, serverData.getStellarFuelAmount());
        assertEquals(34, serverData.getInternalBattery());
        assertEquals(500L, serverData.getFuelConsumption());
        assertFalse(serverData.isRendererDisabled());

        ForgeOfGodsData clientData = new ForgeOfGodsData();
        PacketBuffer s2cBuf = new PacketBuffer(Unpooled.buffer());
        s2cBuf.writeVarInt(77);
        SyncValues.createS2CIntSync(true, clientData::getInternalBattery, clientData::setInternalBattery)
                .readOnClient(0, s2cBuf);
        assertEquals(77, clientData.getInternalBattery());
    }

    @Test
    void totalPowerAndInversionRejectForgedClientMutations() throws IOException {
        ForgeOfGodsData data = new ForgeOfGodsData();
        PacketBuffer bigIntBuf = new PacketBuffer(Unpooled.buffer());
        ByteBufAdapters.BIG_INT.serialize(bigIntBuf, BigInteger.valueOf(1_000_000_000L));

        BigIntSyncValue totalPower = SyncValues.createTotalPowerSync(data, false);
        totalPower.readOnServer(0, bigIntBuf);
        sendServerBool(new BooleanSyncValue(data::isInversion), true);

        assertEquals(BigInteger.ZERO, data.getTotalPowerConsumed());
        assertFalse(data.isInversion());
    }

    @Test
    void interactiveControlsEnforceUpgradeGatesAndNumericBoundsOnServer() throws IOException {
        ForgeOfGodsData data = new ForgeOfGodsData();

        sendServerInt(SyncValues.createFuelFactorSync(data, false), 9_999);
        assertEquals(5, data.getFuelConsumptionFactor());
        sendServerInt(SyncValues.createFuelFactorSync(data, false), -10);
        assertEquals(1, data.getFuelConsumptionFactor());

        sendServerInt(SyncValues.createMaxBatteryChargeSync(data, false), 500);
        assertEquals(ForgeOfGodsData.DEFAULT_MAX_BATTERY_CHARGE, data.getMaxBatteryCharge());
        data.getUpgrades().unlockUpgrade(ForgeOfGodsUpgrade.REC);
        sendServerInt(SyncValues.createMaxBatteryChargeSync(data, false), -20);
        assertEquals(1, data.getMaxBatteryCharge());

        sendServerBool(SyncValues.createShardEjectionSync(data, false), true);
        assertFalse(data.isGravitonShardEjection());
        data.getUpgrades().unlockUpgrade(ForgeOfGodsUpgrade.END);
        sendServerBool(SyncValues.createShardEjectionSync(data, false), true);
        assertTrue(data.isGravitonShardEjection());
    }

    @Test
    void cosmeticsAndModuleHelpersClampBoundsAndRejectUnknownStarColors() throws IOException {
        ForgeOfGodsData data = new ForgeOfGodsData();

        sendServerInt(SyncValues.createStarRotationSpeedSync(data, false), 500);
        sendServerInt(SyncValues.createStarSizeSync(data, false), -15);
        assertEquals(100, data.getRotationSpeed());
        assertEquals(0, data.getStarSize());

        StringSyncValue colorSync = SyncValues.createSelectedStarColorSync(data, false);
        colorSync.setValue("NonExistentForgedColor", true, false);
        assertEquals(ForgeOfGodsStarColor.DEFAULT.getName(), data.getSelectedStarColor());

        assertEquals(16, SyncValues.clampModuleParallel(999, 16, false));
        assertEquals(1, SyncValues.clampModuleParallel(-5, 16, false));
        assertEquals(16, SyncValues.clampModuleParallel(2, 16, true));
        assertEquals(0, SyncValues.clampModuleParallel(5, 0, false));
        assertEquals(2_000_000_000L, SyncValues.clampModuleProcessingVoltage(1L));
    }

    @Test
    void upgradesListRejectsForgedC2SPacketWhileClientAppliesAuthoritativeS2C() throws IOException {
        ForgeOfGodsData forgedClient = new ForgeOfGodsData();
        forgedClient.unlockAllUpgrades();
        GenericListSyncHandler<?> attackerSync = SyncValues.createUpgradesListSync(forgedClient, true);
        PacketBuffer c2sBuf = new PacketBuffer(Unpooled.buffer());
        attackerSync.write(c2sBuf);

        ForgeOfGodsData serverData = new ForgeOfGodsData();
        GenericListSyncHandler<?> serverSync = SyncValues.createUpgradesListSync(serverData, false);
        serverSync.readOnServer(0, c2sBuf);

        assertFalse(serverData.isUpgradeActive(ForgeOfGodsUpgrade.START));
        assertFalse(serverData.isUpgradeActive(ForgeOfGodsUpgrade.REC));
        assertFalse(serverData.isUpgradeActive(ForgeOfGodsUpgrade.END));
        assertTrue(serverSync.updateCacheFromSource(false));

        serverData.getUpgrades().unlockUpgrade(ForgeOfGodsUpgrade.REC);
        assertTrue(serverSync.updateCacheFromSource(false));
        PacketBuffer s2cBuf = new PacketBuffer(Unpooled.buffer());
        serverSync.write(s2cBuf);
        ForgeOfGodsData legitimateClient = new ForgeOfGodsData();
        SyncValues.createUpgradesListSync(legitimateClient, true).readOnClient(0, s2cBuf);
        assertTrue(legitimateClient.isUpgradeActive(ForgeOfGodsUpgrade.REC));
        assertFalse(legitimateClient.isUpgradeActive(ForgeOfGodsUpgrade.END));
    }
}
