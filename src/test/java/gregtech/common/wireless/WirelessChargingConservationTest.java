package gregtech.common.wireless;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigInteger;
import java.util.UUID;

import static gregtech.common.wireless.WirelessChargingTestSupport.NonDischargeableCoreItem;
import static gregtech.common.wireless.WirelessChargingTestSupport.fundedCleanChannel;
import static gregtech.common.wireless.WirelessChargingTestSupport.minimalPlayer;
import static gregtech.common.wireless.WirelessChargingTestSupport.realElectricStack;
import static gregtech.common.wireless.WirelessChargingTestSupport.rollWindow;
import static gregtech.common.wireless.WirelessChargingTestSupport.stackWithElectricItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WirelessChargingConservationTest {

    @BeforeAll
    static void init() {
        WirelessChargingTestSupport.bootstrap();
    }

    @Test
    void partialActualChargeRefundsUnusedWithoutInflatingInputStats() {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 1_000L, true, 0);
        IElectricItem item = stubElectricItem(100L, 40L);
        ItemStack stack = stackWithElectricItem(item);

        long remaining = WirelessEnergyServiceImpl.chargeStack(channel, stack, 500L);
        rollWindow(channel);

        assertEquals(460L, remaining);
        assertEquals(BigInteger.valueOf(960L), channel.getStored());
        assertEquals(BigInteger.valueOf(40L), channel.getOutputPerSecond());
        assertEquals(BigInteger.ZERO, channel.getInputPerSecond());
    }

    @Test
    void zeroActualChargeRefundsFullReservationAndLeavesZeroOutputStats() {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 1_000L, true, 0);
        IElectricItem item = stubElectricItem(100L, 0L);
        ItemStack stack = stackWithElectricItem(item);

        long remaining = WirelessEnergyServiceImpl.chargeStack(channel, stack, 500L);
        rollWindow(channel);

        assertEquals(500L, remaining);
        assertEquals(BigInteger.valueOf(1_000L), channel.getStored());
        assertEquals(BigInteger.ZERO, channel.getOutputPerSecond());
        assertEquals(BigInteger.ZERO, channel.getInputPerSecond());
    }

    @ParameterizedTest
    @ValueSource(longs = { -10L, 101L })
    void contractViolationKeepsReservationAndHaltsBudget(long reported) {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 1_000L, true, 0);
        IElectricItem item = stubElectricItem(100L, reported);
        ItemStack stack = stackWithElectricItem(item);

        long remaining = WirelessEnergyServiceImpl.chargeStack(channel, stack, 500L);
        rollWindow(channel);

        assertEquals(0L, remaining);
        assertEquals(BigInteger.valueOf(900L), channel.getStored());
        assertEquals(BigInteger.valueOf(100L), channel.getOutputPerSecond());
        assertEquals(BigInteger.ZERO, channel.getInputPerSecond());
    }

    @Test
    void simulatedAcceptanceAboveRemainingIsClampedToBudget() {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 1_000L, true, 0);
        IElectricItem item = mock(IElectricItem.class);
        when(item.chargeable()).thenReturn(true);
        when(item.charge(anyLong(), anyInt(), anyBoolean(), eq(true))).thenReturn(500L);
        when(item.charge(anyLong(), anyInt(), anyBoolean(), eq(false))).thenAnswer(inv -> inv.getArgument(0));
        ItemStack stack = stackWithElectricItem(item);

        long remaining = WirelessEnergyServiceImpl.chargeStack(channel, stack, 100L);
        rollWindow(channel);

        assertEquals(0L, remaining);
        assertEquals(BigInteger.valueOf(900L), channel.getStored());
        assertEquals(BigInteger.valueOf(100L), channel.getOutputPerSecond());
    }

    @Test
    void balanceDrainedDuringRealChargeListenerCannotOverdrawOrChargeFreeEu() {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 300L, true, 0);
        EntityPlayer player = minimalPlayer(UUID.randomUUID(), false, false);
        ItemStack mainhand = realElectricStack(100L, 0L, (s, c) -> channel.extractUpTo(Long.MAX_VALUE));
        ItemStack offhand = realElectricStack(500L, 0L, null);
        player.inventory.currentItem = 0;
        player.inventory.mainInventory.set(0, mainhand);
        player.inventory.offHandInventory.set(0, offhand);

        WirelessEnergyServiceImpl.chargePlayerItems(channel, player);
        rollWindow(channel);

        IElectricItem mainCap = mainhand.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        IElectricItem offCap = offhand.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertEquals(100L, mainCap.getCharge());
        assertEquals(0L, offCap.getCharge());
        assertEquals(BigInteger.ZERO, channel.getStored());
        assertEquals(BigInteger.valueOf(300L), channel.getOutputPerSecond());
    }

    @Test
    void nonDischargeableMechArmorLikeItemsConserveEuWithoutCallingDischarge() {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 1_000L, true, 0);
        NonDischargeableCoreItem finite = new NonDischargeableCoreItem(500L, 0L, true, false);
        NonDischargeableCoreItem infinite = new NonDischargeableCoreItem(500L, 500L, true, true);
        NonDischargeableCoreItem unchargeable = new NonDischargeableCoreItem(500L, 0L, false, false);
        NonDischargeableCoreItem nearFull = new NonDischargeableCoreItem(500L, 460L, true, false);

        long rem = WirelessEnergyServiceImpl.chargeStack(channel, stackWithElectricItem(finite), 800L);
        rem = WirelessEnergyServiceImpl.chargeStack(channel, stackWithElectricItem(infinite), rem);
        rem = WirelessEnergyServiceImpl.chargeStack(channel, stackWithElectricItem(unchargeable), rem);
        rem = WirelessEnergyServiceImpl.chargeStack(channel, stackWithElectricItem(nearFull), rem);
        rollWindow(channel);

        assertEquals(260L, rem);
        assertEquals(500L, finite.getCharge());
        assertEquals(500L, nearFull.getCharge());
        assertEquals(0L, unchargeable.getCharge());
        assertEquals(BigInteger.valueOf(460L), channel.getStored());
        assertEquals(BigInteger.valueOf(540L), channel.getOutputPerSecond());
        assertEquals(0, finite.dischargeCalls + infinite.dischargeCalls + unchargeable.dischargeCalls
                + nearFull.dischargeCalls);
    }

    @Test
    void refundReservedClampsOutputWindowAtZeroAndIgnoresNonPositiveAmounts() {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 100L, true, 0);
        channel.refundReserved(0L);
        channel.refundReserved(-5L);
        assertFalse(channel.checkAndClearDirty());

        channel.extractUpTo(30L);
        rollWindow(channel);
        channel.refundReserved(20L);
        rollWindow(channel);

        assertEquals(BigInteger.valueOf(90L), channel.getStored());
        assertEquals(BigInteger.ZERO, channel.getOutputPerSecond());
        assertEquals(BigInteger.ZERO, channel.getInputPerSecond());
    }

    private static IElectricItem stubElectricItem(long simulated, long actual) {
        IElectricItem item = mock(IElectricItem.class);
        when(item.chargeable()).thenReturn(true);
        when(item.charge(anyLong(), anyInt(), anyBoolean(), eq(true))).thenReturn(simulated);
        when(item.charge(anyLong(), anyInt(), anyBoolean(), eq(false))).thenReturn(actual);
        return item;
    }
}
