package gregtech.common.wireless;

import gregtech.api.capability.IElectricItem;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static gregtech.common.wireless.WirelessChargingTestSupport.chargeOf;
import static gregtech.common.wireless.WirelessChargingTestSupport.chargeWithOverrides;
import static gregtech.common.wireless.WirelessChargingTestSupport.minimalPlayer;
import static gregtech.common.wireless.WirelessChargingTestSupport.realElectricStack;
import static gregtech.common.wireless.WirelessChargingTestSupport.stackWithElectricItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WirelessChargingReservationLifecycleTest {

    @BeforeAll
    static void init() {
        WirelessChargingTestSupport.bootstrap();
    }

    @Test
    void deletingChannelWithPendingReservationIsBlockedAndConservesRefund() {
        UUID playerId = UUID.randomUUID();
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(playerId, "Team");
        WirelessEnergyChannel aux = network.createChannel("Aux");
        aux.insert(100L);
        aux.setWirelessChargingEnabled(true);
        int auxId = aux.getChannelId();
        AtomicBoolean deletedMidCharge = new AtomicBoolean(true);
        AtomicBoolean emptyMidCharge = new AtomicBoolean(true);
        IElectricItem item = callbackItem(100L, 40L, () -> {
            deletedMidCharge.set(network.deleteChannel(auxId));
            emptyMidCharge.set(network.isEmptyForCleanup());
        });
        EntityPlayer player = minimalPlayer(playerId, false, false);
        player.inventory.mainInventory.set(0, stackWithElectricItem(item));

        chargeWithOverrides(network, Collections.singletonList(player));

        assertFalse(deletedMidCharge.get());
        assertFalse(emptyMidCharge.get());
        assertEquals(40L, item.getCharge());
        assertSame(aux, network.getChannel(auxId));
        assertEquals(BigInteger.valueOf(60L), aux.getStored());
        assertEquals(BigInteger.valueOf(60L), WirelessEnergyNetwork.readFromNBT(network.writeToNBT()).getChannel(auxId).getStored());
        assertTrue(network.deleteChannel(auxId));
        assertEquals(BigInteger.valueOf(60L), network.getDefaultChannel().getStored());
    }

    @Test
    void callbackDeletingSiblingChannelDoesNotThrowOrChargeRemovedChannel() {
        UUID playerId = UUID.randomUUID();
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(playerId, "Team");
        network.getDefaultChannel().insert(100L);
        network.getDefaultChannel().setWirelessChargingEnabled(true);
        WirelessEnergyChannel aux = network.createChannel("Aux");
        aux.insert(500L);
        aux.setWirelessChargingEnabled(true);
        EntityPlayer player = minimalPlayer(playerId, false, false);
        ItemStack stack = realElectricStack(1_000L, 0L, (s, c) -> network.deleteChannel(aux.getChannelId()));
        player.inventory.mainInventory.set(0, stack);

        chargeWithOverrides(network, Collections.singletonList(player));

        assertNull(network.getChannel(aux.getChannelId()));
        assertEquals(100L, chargeOf(stack));
        assertEquals(BigInteger.valueOf(500L), network.getDefaultChannel().getStored());
    }

    private static IElectricItem callbackItem(long simulated, long actual, Runnable onRealCharge) {
        long[] stored = new long[1];
        IElectricItem item = mock(IElectricItem.class);
        when(item.chargeable()).thenReturn(true);
        when(item.getCharge()).thenAnswer(inv -> stored[0]);
        when(item.charge(anyLong(), anyInt(), anyBoolean(), eq(true))).thenReturn(simulated);
        when(item.charge(anyLong(), anyInt(), anyBoolean(), eq(false))).thenAnswer(inv -> {
            onRealCharge.run();
            stored[0] += actual;
            return actual;
        });
        return item;
    }
}
