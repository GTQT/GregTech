package gregtech.common.wireless;

import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.world.WorldEvent;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Collections;
import java.util.UUID;

import static gregtech.common.wireless.WirelessChargingTestSupport.NonDischargeableCoreItem;
import static gregtech.common.wireless.WirelessChargingTestSupport.chargeOf;
import static gregtech.common.wireless.WirelessChargingTestSupport.fundedCleanChannel;
import static gregtech.common.wireless.WirelessChargingTestSupport.minimalPlayer;
import static gregtech.common.wireless.WirelessChargingTestSupport.realElectricStack;
import static gregtech.common.wireless.WirelessChargingTestSupport.stackWithElectricItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessEnergyServiceTransferTest {

    private static final UUID OWNER = new UUID(0L, 202L);
    private static final UUID OTHER = new UUID(0L, 203L);
    private static final TransferContext CTX = TransferContext.MACHINE;

    private LongDistanceTestWorld overworld;
    private WirelessEnergyServiceImpl service;

    @BeforeAll
    static void bootstrap() {
        WirelessChargingTestSupport.bootstrap();
    }

    @BeforeEach
    void setUp() {
        overworld = new LongDistanceTestWorld(false);
        service = new WirelessEnergyServiceImpl();
        WirelessTeamResolver.setOverride(OWNER, OWNER);
        WirelessTeamResolver.setOverride(OTHER, OTHER);
    }

    @AfterEach
    void tearDown() {
        service.onWorldUnload(new WorldEvent.Unload(overworld));
        WirelessEnergySavedData.clearInstance();
        WirelessTeamResolver.clearOverrides();
    }

    @Test
    void insertOverloadsHandleNoOpMissingChannelWithoutLeakingEmptyNetwork() {
        assertEquals(TransferResult.Status.NO_NETWORK, service.insert(OWNER, 50L, CTX).getStatus());
        service.onWorldLoad(new WorldEvent.Load(overworld));

        assertEquals(BigInteger.ZERO, service.insert(OWNER, -5L, CTX).getAmount());
        assertEquals(BigInteger.ZERO, service.insert(OWNER, BigInteger.valueOf(-5L), CTX).getAmount());
        assertEquals(TransferResult.Status.NO_NETWORK, service.insert(OWNER, 99, 100L, CTX).getStatus());
        assertNull(WirelessEnergySavedData.getInstance().getNetwork(OWNER));

        assertEquals(40L, service.insert(OWNER, 40L, CTX).getAmountLong());
        assertEquals(BigInteger.valueOf(60L), service.insert(OWNER, BigInteger.valueOf(60L), CTX).getAmount());
        assertEquals(TransferResult.Status.NO_NETWORK, service.insert(OWNER, 99, 10L, CTX).getStatus());
        assertEquals(BigInteger.valueOf(100L), service.getView(OWNER).getStored());
    }

    @Test
    void extractOverloadsHandleMissingInsufficientAndExactAmounts() {
        assertEquals(TransferResult.Status.NO_NETWORK, service.extract(OWNER, 10L, CTX).getStatus());
        service.onWorldLoad(new WorldEvent.Load(overworld));
        TransferResult nonPositive = service.extract(OWNER, -1L, CTX);
        assertEquals(TransferResult.Status.SUCCESS, nonPositive.getStatus());
        assertEquals(BigInteger.ZERO, nonPositive.getAmount());
        assertEquals(TransferResult.Status.NO_NETWORK, service.extract(OWNER, 10L, CTX).getStatus());

        int aux = service.createChannel(OWNER, "Aux");
        service.insert(OWNER, BigInteger.valueOf(100L), CTX);
        assertEquals(TransferResult.Status.NO_NETWORK, service.extract(OWNER, 99, 10L, CTX).getStatus());
        assertEquals(TransferResult.Status.INSUFFICIENT_ENERGY, service.extract(OWNER, aux, 1L, CTX).getStatus());
        assertEquals(30L, service.extract(OWNER, 30L, CTX).getAmountLong());
        assertEquals(BigInteger.valueOf(70L), service.extract(OWNER, BigInteger.valueOf(70L), CTX).getAmount());
        assertEquals(BigInteger.ZERO, service.getView(OWNER).getStored());
    }

    @Test
    void extractUpToOverloadsHandleEmptyPartialExactAndDeletedDefaultChannel() {
        assertEquals(TransferResult.Status.NO_NETWORK, service.extractUpTo(OWNER, 10L, CTX).getStatus());
        service.onWorldLoad(new WorldEvent.Load(overworld));
        TransferResult nonPositive = service.extractUpTo(OWNER, -1L, CTX);
        assertEquals(TransferResult.Status.SUCCESS, nonPositive.getStatus());
        assertEquals(BigInteger.ZERO, nonPositive.getAmount());
        assertEquals(TransferResult.Status.NO_NETWORK, service.extractUpTo(OWNER, 10L, CTX).getStatus());

        int aux = service.createChannel(OWNER, "Aux");
        assertEquals(TransferResult.Status.NO_NETWORK, service.extractUpTo(OWNER, 99, 10L, CTX).getStatus());
        assertEquals(TransferResult.Status.INSUFFICIENT_ENERGY, service.extractUpTo(OWNER, aux, 10L, CTX).getStatus());

        service.insert(OWNER, 0, 50L, CTX);
        TransferResult exact = service.extractUpTo(OWNER, 20L, CTX);
        TransferResult partial = service.extractUpTo(OWNER, BigInteger.valueOf(100L), CTX);
        assertEquals(TransferResult.Status.SUCCESS, exact.getStatus());
        assertEquals(20L, exact.getAmountLong());
        assertEquals(TransferResult.Status.PARTIAL, partial.getStatus());
        assertEquals(BigInteger.valueOf(30L), partial.getAmount());

        assertTrue(service.deleteChannel(OWNER, 0));
        assertEquals(TransferResult.Status.NO_NETWORK, service.insert(OWNER, 0, 10L, CTX).getStatus());
    }

    @Test
    void chargeNetworkPlayersSkipsWrongTeamDisabledAndZeroBalanceChannels() {
        WirelessEnergyNetwork network = new WirelessEnergyNetwork(OWNER, "Team");
        network.getDefaultChannel().setWirelessChargingEnabled(true);
        WirelessEnergyChannel disabled = network.createChannel("Off");
        disabled.insert(5_000L);
        EntityPlayer stranger = minimalPlayer(OTHER, false, false);
        ItemStack strangerStack = realElectricStack(10_000L, 0L, null);
        stranger.inventory.mainInventory.set(0, strangerStack);
        EntityPlayer member = minimalPlayer(OWNER, false, false);
        ItemStack memberStack = realElectricStack(10_000L, 0L, null);
        member.inventory.mainInventory.set(0, memberStack);

        WirelessEnergyServiceImpl.chargeNetworkPlayers(network, Collections.singletonList(stranger));
        WirelessEnergyServiceImpl.chargeNetworkPlayers(network, Collections.singletonList(member));

        assertEquals(0L, chargeOf(strangerStack));
        assertEquals(0L, chargeOf(memberStack));
        assertEquals(BigInteger.valueOf(5_000L), disabled.getStored());
    }

    @Test
    void chargePlayerItemsClampsSlotMaskAndOutOfRangeCurrentItem() {
        EntityPlayer lowMaskPlayer = minimalPlayer(OWNER, false, false);
        ItemStack lowMain = realElectricStack(500L, 0L, null);
        ItemStack lowArmor = realElectricStack(500L, 0L, null);
        lowMaskPlayer.inventory.currentItem = 0;
        lowMaskPlayer.inventory.mainInventory.set(0, lowMain);
        lowMaskPlayer.inventory.armorInventory.set(0, lowArmor);
        WirelessEnergyServiceImpl.chargePlayerItems(fundedCleanChannel(0, 10_000L, true, -3), lowMaskPlayer);
        assertEquals(500L, chargeOf(lowMain));
        assertEquals(0L, chargeOf(lowArmor));

        EntityPlayer highMaskPlayer = minimalPlayer(OWNER, false, false);
        ItemStack slotZero = realElectricStack(500L, 0L, null);
        ItemStack highArmor = realElectricStack(500L, 0L, null);
        highMaskPlayer.inventory.currentItem = 9;
        highMaskPlayer.inventory.mainInventory.set(0, slotZero);
        highMaskPlayer.inventory.armorInventory.set(0, highArmor);
        WirelessEnergyServiceImpl.chargePlayerItems(fundedCleanChannel(1, 10_000L, true, 99), highMaskPlayer);
        assertEquals(500L, chargeOf(slotZero));
        assertEquals(500L, chargeOf(highArmor));
    }

    @Test
    void chargePlayerItemsStopsWhenBudgetRunsOutBeforeLaterSlots() {
        WirelessEnergyChannel channel = fundedCleanChannel(0, 100L, true, 2);
        EntityPlayer player = minimalPlayer(OWNER, false, false);
        player.inventory.currentItem = 0;
        ItemStack main = realElectricStack(100L, 0L, null);
        ItemStack offhand = realElectricStack(100L, 0L, null);
        ItemStack armor = realElectricStack(100L, 0L, null);
        ItemStack inv = realElectricStack(100L, 0L, null);
        player.inventory.mainInventory.set(0, main);
        player.inventory.offHandInventory.set(0, offhand);
        player.inventory.armorInventory.set(0, armor);
        player.inventory.mainInventory.set(5, inv);

        WirelessEnergyServiceImpl.chargePlayerItems(channel, player);

        assertEquals(100L, chargeOf(main));
        assertEquals(0L, chargeOf(offhand));
        assertEquals(0L, chargeOf(armor));
        assertEquals(0L, chargeOf(inv));
        assertEquals(BigInteger.ZERO, channel.getStored());
    }

    @Test
    void chargeStackReturnsRemainingForBoundaryAndEmptyChannelCases() {
        WirelessEnergyChannel empty = fundedCleanChannel(0, 0L, true, 0);
        ItemStack battery = stackWithElectricItem(new NonDischargeableCoreItem(100L, 0L, true, false));
        ItemStack full = stackWithElectricItem(new NonDischargeableCoreItem(100L, 100L, true, false));

        assertEquals(0L, WirelessEnergyServiceImpl.chargeStack(empty, battery, 0L));
        assertEquals(50L, WirelessEnergyServiceImpl.chargeStack(empty, ItemStack.EMPTY, 50L));
        assertEquals(50L, WirelessEnergyServiceImpl.chargeStack(empty, new ItemStack(Items.STICK), 50L));
        assertEquals(50L, WirelessEnergyServiceImpl.chargeStack(empty, full, 50L));
        assertEquals(50L, WirelessEnergyServiceImpl.chargeStack(empty, battery, 50L));
    }
}
