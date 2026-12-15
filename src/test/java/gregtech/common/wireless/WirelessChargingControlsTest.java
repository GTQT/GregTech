package gregtech.common.wireless;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static gregtech.common.wireless.WirelessChargingTestSupport.OrderTrackingItem;
import static gregtech.common.wireless.WirelessChargingTestSupport.chargeOf;
import static gregtech.common.wireless.WirelessChargingTestSupport.chargeWithOverrides;
import static gregtech.common.wireless.WirelessChargingTestSupport.fundedCleanChannel;
import static gregtech.common.wireless.WirelessChargingTestSupport.minimalPlayer;
import static gregtech.common.wireless.WirelessChargingTestSupport.realElectricStack;
import static gregtech.common.wireless.WirelessChargingTestSupport.stackWithElectricItem;
import static org.junit.jupiter.api.Assertions.assertEquals;

class WirelessChargingControlsTest {

    @BeforeAll
    static void init() {
        WirelessChargingTestSupport.bootstrap();
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1, 2 })
    void slotMasksRestrictChargingToConfiguredInventoryRegions(int slotMask) {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 1_000_000L, true, slotMask);
        EntityPlayer player = minimalPlayer(UUID.randomUUID(), false, false);
        player.inventory.currentItem = 2;
        ItemStack mainhand = realElectricStack(1_000L, 0L, null);
        ItemStack offhand = realElectricStack(1_000L, 0L, null);
        ItemStack armor = realElectricStack(1_000L, 0L, null);
        ItemStack backpack = realElectricStack(1_000L, 0L, null);
        player.inventory.mainInventory.set(2, mainhand);
        player.inventory.offHandInventory.set(0, offhand);
        player.inventory.armorInventory.set(0, armor);
        player.inventory.mainInventory.set(10, backpack);

        WirelessEnergyServiceImpl.chargePlayerItems(channel, player);

        assertEquals(1_000L, chargeOf(mainhand));
        assertEquals(1_000L, chargeOf(offhand));
        assertEquals(slotMask >= 1 ? 1_000L : 0L, chargeOf(armor));
        assertEquals(slotMask >= 2 ? 1_000L : 0L, chargeOf(backpack));
    }

    @Test
    void scanOrderFollowsPriorityAndNeverDoubleScansCurrentItem() {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 10_000L, true, 2);
        EntityPlayer player = minimalPlayer(UUID.randomUUID(), false, false);
        player.inventory.currentItem = 3;
        List<String> order = new ArrayList<>();
        OrderTrackingItem main = new OrderTrackingItem("mainhand", 100L, 500L, order);
        OrderTrackingItem off = new OrderTrackingItem("offhand", 100L, 500L, order);
        OrderTrackingItem armor0 = new OrderTrackingItem("armor0", 100L, 500L, order);
        OrderTrackingItem inv0 = new OrderTrackingItem("inv0", 100L, 500L, order);
        OrderTrackingItem inv4 = new OrderTrackingItem("inv4", 100L, 500L, order);
        player.inventory.mainInventory.set(3, stackWithElectricItem(main));
        player.inventory.offHandInventory.set(0, stackWithElectricItem(off));
        player.inventory.armorInventory.set(0, stackWithElectricItem(armor0));
        player.inventory.mainInventory.set(0, stackWithElectricItem(inv0));
        player.inventory.mainInventory.set(4, stackWithElectricItem(inv4));

        WirelessEnergyServiceImpl.chargePlayerItems(channel, player);

        assertEquals(Arrays.asList("mainhand", "offhand", "armor0", "inv0", "inv4"), order);
        assertEquals(1, main.realCalls);
        assertEquals(100L, main.getCharge());
        assertEquals(BigInteger.valueOf(9_500L), channel.getStored());
    }

    @Test
    void twoEnabledChannelsProvideIndependentPerTickBudgets() {
        UUID playerId = UUID.randomUUID();
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(playerId, "Team");
        WirelessEnergyChannel ch0 = network.getDefaultChannel();
        ch0.insert(5_000_000L);
        ch0.setWirelessChargingEnabled(true);
        WirelessEnergyChannel ch1 = network.createChannel("Aux");
        ch1.insert(5_000_000L);
        ch1.setWirelessChargingEnabled(true);
        EntityPlayer player = minimalPlayer(playerId, false, false);
        ItemStack battery = realElectricStack(10_000_000L, 0L, null);
        player.inventory.mainInventory.set(0, battery);

        chargeWithOverrides(network, Collections.singletonList(player));

        assertEquals(2_000_000L, chargeOf(battery));
        assertEquals(BigInteger.valueOf(4_000_000L), ch0.getStored());
        assertEquals(BigInteger.valueOf(4_000_000L), ch1.getStored());
    }

    @Test
    void twoPlayersOnSameNetworkEachReceiveIndependentBudget() {
        UUID networkId = UUID.randomUUID();
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(networkId, "Team");
        network.getDefaultChannel().insert(5_000_000L);
        network.getDefaultChannel().setWirelessChargingEnabled(true);
        EntityPlayer playerA = minimalPlayer(UUID.randomUUID(), false, false);
        EntityPlayer playerB = minimalPlayer(UUID.randomUUID(), false, false);
        ItemStack stackA = realElectricStack(10_000_000L, 0L, null);
        ItemStack stackB = realElectricStack(10_000_000L, 0L, null);
        playerA.inventory.mainInventory.set(0, stackA);
        playerB.inventory.mainInventory.set(0, stackB);

        chargeWithOverrides(network, Arrays.asList(playerA, playerB));

        assertEquals(1_000_000L, chargeOf(stackA));
        assertEquals(1_000_000L, chargeOf(stackB));
        assertEquals(BigInteger.valueOf(3_000_000L), network.getDefaultChannel().getStored());
    }

    @Test
    void spectatorAndDeadPlayersAreSkippedWhileCreativeStillCharges() {
        UUID networkId = UUID.randomUUID();
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(networkId, "Team");
        network.getDefaultChannel().insert(5_000_000L);
        network.getDefaultChannel().setWirelessChargingEnabled(true);
        EntityPlayer spectator = minimalPlayer(UUID.randomUUID(), true, false);
        EntityPlayer deadFlag = minimalPlayer(UUID.randomUUID(), false, false);
        deadFlag.isDead = true;
        EntityPlayer zeroHealth = minimalPlayer(UUID.randomUUID(), false, false);
        zeroHealth.setHealth(0.0F);
        EntityPlayer creative = minimalPlayer(UUID.randomUUID(), false, true);
        List<EntityPlayer> players = Arrays.asList(spectator, deadFlag, zeroHealth, creative);
        for (EntityPlayer p : players) p.inventory.mainInventory.set(0, realElectricStack(10_000_000L, 0L, null));

        chargeWithOverrides(network, players);

        assertEquals(0L, chargeOf(spectator.getHeldItemMainhand()));
        assertEquals(0L, chargeOf(deadFlag.getHeldItemMainhand()));
        assertEquals(0L, chargeOf(zeroHealth.getHeldItemMainhand()));
        assertEquals(1_000_000L, chargeOf(creative.getHeldItemMainhand()));
        assertEquals(BigInteger.valueOf(4_000_000L), network.getDefaultChannel().getStored());
    }
}
