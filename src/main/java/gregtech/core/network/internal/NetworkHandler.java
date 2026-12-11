package gregtech.core.network.internal;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.modules.ModuleStage;
import gregtech.api.network.IClientExecutor;
import gregtech.api.network.INetworkHandler;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.api.util.GTLog;
import gregtech.core.CoreModule;
import gregtech.core.network.InboundPacketBuffer;

import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.IThreadListener;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLEventChannel;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.NetworkRegistry.TargetPoint;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.CodecException;
import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.InvocationTargetException;

public final class NetworkHandler implements INetworkHandler {

    private static final NetworkHandler INSTANCE = new NetworkHandler();

    private final FMLEventChannel channel;
    private final PacketHandler packetHandler;

    private NetworkHandler() {
        channel = NetworkRegistry.INSTANCE.newEventDrivenChannel(GTValues.MODID);
        channel.register(this);
        packetHandler = PacketHandler.getInstance();
    }

    public static INetworkHandler getInstance() {
        return INSTANCE;
    }

    public void registerPacket(Class<? extends IPacket> packetClass) {
        if (GregTechAPI.moduleManager.hasPassedStage(ModuleStage.PRE_INIT)) {
            CoreModule.logger.error("Could not register packet {}, as packet registration has ended!",
                    packetClass.getName());
            return;
        }

        boolean hasServerExecutor = IServerExecutor.class.isAssignableFrom(packetClass);
        boolean hasClientExecutor = IClientExecutor.class.isAssignableFrom(packetClass);

        if (hasServerExecutor && hasClientExecutor) {
            CoreModule.logger.error(
                    "Could not register packet {}, as it is both a Server and Client executor! Only one allowed. Skipping...",
                    packetClass.getName());
            return;
        }
        if (!hasServerExecutor && !hasClientExecutor) {
            CoreModule.logger.error(
                    "Could not register packet {}, as it does not have an executor! Must have either IServerExecutor OR IClientExecutor. Skipping...",
                    packetClass.getName());
            return;
        }
        packetHandler.registerPacket(packetClass);
    }

    @Override
    public void sendToAll(IPacket packet) {
        channel.sendToAll(toFMLPacket(packet));
    }

    @Override
    public void sendTo(IPacket packet, EntityPlayerMP player) {
        channel.sendTo(toFMLPacket(packet), player);
    }

    @Override
    public void sendToAllAround(IPacket packet, TargetPoint point) {
        channel.sendToAllAround(toFMLPacket(packet), point);
    }

    @Override
    public void sendToAllTracking(IPacket packet, TargetPoint point) {
        channel.sendToAllTracking(toFMLPacket(packet), point);
    }

    @Override
    public void sendToAllTracking(IPacket packet, Entity entity) {
        channel.sendToAllTracking(toFMLPacket(packet), entity);
    }

    @Override
    public void sendToDimension(IPacket packet, int dimensionId) {
        channel.sendToDimension(toFMLPacket(packet), dimensionId);
    }

    @Override
    public void sendToServer(IPacket packet) {
        channel.sendToServer(toFMLPacket(packet));
    }

    @SubscribeEvent
    @SideOnly(Side.CLIENT)
    public void onClientPacket(FMLNetworkEvent.@NotNull ClientCustomPacketEvent event) throws Exception {
        IPacket packet = toGTPacket(event.getPacket(), IClientExecutor.class);
        if (IClientExecutor.class.isAssignableFrom(packet.getClass())) {
            IClientExecutor executor = (IClientExecutor) packet;
            NetHandlerPlayClient handler = (NetHandlerPlayClient) event.getHandler();
            IThreadListener threadListener = FMLCommonHandler.instance().getWorldThread(handler);
            if (threadListener.isCallingFromMinecraftThread()) {
                executor.executeClient(handler);
            } else {
                threadListener.addScheduledTask(() -> executor.executeClient(handler));
            }
        }
    }

    @SubscribeEvent
    public void onServerPacket(FMLNetworkEvent.@NotNull ServerCustomPacketEvent event) throws Exception {
        NetHandlerPlayServer handler = (NetHandlerPlayServer) event.getHandler();
        IServerExecutor executor;
        try {
            executor = (IServerExecutor) toGTPacket(event.getPacket(), IServerExecutor.class);
        } catch (CodecException | IndexOutOfBoundsException | IllegalArgumentException ex) {
            GTLog.logger.error("Rejected malformed GregTech packet from {}", handler.player.getName(), ex);
            return;
        }
        IThreadListener threadListener = FMLCommonHandler.instance().getWorldThread(handler);
        if (threadListener.isCallingFromMinecraftThread()) {
            executeServer(executor, handler);
        } else {
            threadListener.addScheduledTask(() -> executeServer(executor, handler));
        }
    }

    private static void executeServer(IServerExecutor executor, NetHandlerPlayServer handler) {
        try {
            // Widget actions decode their nested payload on the main thread.
            executor.executeServer(handler);
        } catch (CodecException | IndexOutOfBoundsException ex) {
            GTLog.logger.error("Rejected malformed {} from {}", executor.getClass().getName(),
                    handler.player.getName(), ex);
        }
    }

    private @NotNull FMLProxyPacket toFMLPacket(@NotNull IPacket packet) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(packetHandler.getPacketId(packet.getClass()));
        packet.encode(buf);
        return new FMLProxyPacket(buf, GTValues.MODID);
    }

    private @NotNull IPacket toGTPacket(@NotNull FMLProxyPacket proxyPacket, Class<?> executor) throws NoSuchMethodException,
                                                                                    InvocationTargetException,
                                                                                    InstantiationException,
                                                                                    IllegalAccessException {
        PacketBuffer payload = new InboundPacketBuffer(proxyPacket.payload());
        int id = payload.readVarInt();
        var clazz = packetHandler.getPacketClass(id);
        if (clazz == null || !executor.isAssignableFrom(clazz)) {
            throw new IllegalArgumentException("Unexpected packet id " + id + " for " + executor.getSimpleName());
        }
        IPacket packet = clazz.getConstructor().newInstance();
        packet.decode(payload);

        if (payload.readableBytes() != 0) {
            throw new DecoderException(
                    "Trailing bytes for " + clazz.getName() + ": " + payload.readableBytes());
        }
        return packet;
    }
}
