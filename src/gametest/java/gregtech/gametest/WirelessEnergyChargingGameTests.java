package gregtech.gametest;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.WirelessEnergyService;
import gregtech.api.wireless.WirelessNetworkView;
import gregtech.common.items.MetaItems;
import gregtech.common.wireless.WirelessEnergyServiceImpl;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;

import java.math.BigInteger;
import java.util.UUID;

public final class WirelessEnergyChargingGameTests {

    private static final long INITIAL_BALANCE = 5_000_000L;
    private static final long EXPECTED_TICK_CHARGE = 1_000_000L;
    private static final long VANADIUM_CAPACITY = 10_240_000L;

    @GTGameTest(batch = "world.wireless", timeoutTicks = 40)
    public static void serverTickChargesSingleRateAndBalancesChannel(GTGameTestHelper test) {
        UUID playerId = UUID.fromString("9f4f8c1d-5b67-42b7-93aa-1d7f5f3c8e01");
        WirelessEnergyService service = requireService(test);
        service.insert(playerId, INITIAL_BALANCE, TransferContext.ADMIN);
        test.assertTrue(service.setWirelessCharging(playerId, 0, true, 0), "Wireless charging did not enable");

        ItemStack battery = MetaItems.BATTERY_EV_VANADIUM.getStackForm();
        IElectricItem electric = battery.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        test.assertTrue(electric != null, "Missing IElectricItem capability on BATTERY_EV_VANADIUM");
        test.assertEquals(0L, electric.getCharge(), "Battery should start empty");
        test.assertEquals(VANADIUM_CAPACITY, electric.getMaxCharge(), "Unexpected vanadium battery capacity");

        OnlinePlayer session = attachOnlinePlayer(test, playerId, "GTWirelessRate", battery);
        test.runAtTick(1, () -> {
            try {
                WirelessNetworkView view = service.getView(playerId, 0);
                test.assertEquals(EXPECTED_TICK_CHARGE, electric.getCharge(),
                        "Single server END tick charged wrong EU amount");
                test.assertEquals(BigInteger.valueOf(INITIAL_BALANCE - EXPECTED_TICK_CHARGE), view.getStored(),
                        "Channel balance did not match single-tick charge");
            } finally {
                session.detach();
                service.setWirelessCharging(playerId, 0, false, 0);
            }
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.wireless", timeoutTicks = 40)
    public static void statsWindowUpdatesAtTwentyServerTicks(GTGameTestHelper test) {
        UUID playerId = UUID.fromString("9f4f8c1d-5b67-42b7-93aa-1d7f5f3c8e02");
        WirelessEnergyService service = requireService(test);
        service.insert(playerId, INITIAL_BALANCE, TransferContext.ADMIN);
        test.assertTrue(service.setWirelessCharging(playerId, 0, true, 0), "Wireless charging did not enable");

        ItemStack battery = MetaItems.BATTERY_EV_VANADIUM.getStackForm();
        OnlinePlayer session = attachOnlinePlayer(test, playerId, "GTWirelessStats", battery);
        test.runAtTick(1, () -> {
            session.detach();
            service.setWirelessCharging(playerId, 0, false, 0);
            test.assertEquals(BigInteger.ZERO, service.getView(playerId, 0).getOutputPerSecond(),
                    "outputPerSecond rolled prematurely at tick 1");
        });
        test.runAtTick(10, () -> test.assertEquals(BigInteger.ZERO, service.getView(playerId, 0).getOutputPerSecond(),
                "outputPerSecond rolled prematurely at tick 10"));
        test.runAtTick(19, () -> test.assertEquals(BigInteger.ZERO, service.getView(playerId, 0).getOutputPerSecond(),
                "outputPerSecond rolled prematurely at tick 19"));
        test.runAtTick(20, () -> {
            WirelessNetworkView view = service.getView(playerId, 0);
            test.assertEquals(BigInteger.valueOf(EXPECTED_TICK_CHARGE), view.getOutputPerSecond(),
                    "outputPerSecond did not update at tick 20");
            test.assertEquals(BigInteger.valueOf(INITIAL_BALANCE), view.getInputPerSecond(),
                    "inputPerSecond did not update at tick 20");
        });
        test.succeedWhen(() -> true);
    }

    private static WirelessEnergyService requireService(GTGameTestHelper test) {
        WirelessEnergyService service = WirelessEnergyServiceImpl.getService();
        test.assertTrue(service != null, "WirelessEnergyService not initialized");
        return service;
    }

    private static OnlinePlayer attachOnlinePlayer(GTGameTestHelper test, UUID id, String name, ItemStack mainhand) {
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(), new GameProfile(id, name),
                new PlayerInteractionManager(test.world()));
        BlockPos pos = test.origin();
        player.setPosition(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.inventory.currentItem = 0;
        player.inventory.mainInventory.set(0, mainhand);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        boolean attached = false;
        try {
            channel.attr(NetworkRegistry.FML_MARKER).set(Boolean.TRUE);
            network.setConnectionState(EnumConnectionState.PLAY);
            NetworkDispatcher.allocAndSet(network, server.getPlayerList());
            new NetHandlerPlayServer(server, network, player);
            server.getPlayerList().getPlayers().add(player);
            FMLCommonHandler.instance().firePlayerLoggedIn(player);
            attached = true;
            return new OnlinePlayer(server, player, channel);
        } finally {
            if (!attached) {
                server.getPlayerList().getPlayers().remove(player);
                channel.finishAndReleaseAll();
            }
        }
    }

    private static final class OnlinePlayer {
        private final MinecraftServer server;
        private final EntityPlayerMP player;
        private final EmbeddedChannel channel;

        private OnlinePlayer(MinecraftServer server, EntityPlayerMP player, EmbeddedChannel channel) {
            this.server = server;
            this.player = player;
            this.channel = channel;
        }

        private void detach() {
            server.getPlayerList().getPlayers().remove(player);
            FMLCommonHandler.instance().firePlayerLoggedOut(player);
            channel.finishAndReleaseAll();
        }
    }
}
