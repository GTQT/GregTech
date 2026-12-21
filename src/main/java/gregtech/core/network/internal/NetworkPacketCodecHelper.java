package gregtech.core.network.internal;

import gregtech.api.network.IClientExecutor;
import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.core.network.InboundPacketBuffer;

import net.minecraft.network.PacketBuffer;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;

/**
 * Pure Java 8 packet registration validation and wire-framing helper with zero static initialization.
 */
public final class NetworkPacketCodecHelper {

    public static final int VALIDATION_OK = 0;
    public static final int VALIDATION_PAST_PRE_INIT = 1;
    public static final int VALIDATION_NULL_CLASS = 2;
    public static final int VALIDATION_BOTH_EXECUTORS = 3;
    public static final int VALIDATION_NO_EXECUTOR = 4;

    private NetworkPacketCodecHelper() {}

    public static int validateRegistration(boolean pastPreInit, @Nullable Class<? extends IPacket> packetClass) {
        if (pastPreInit) {
            return VALIDATION_PAST_PRE_INIT;
        }
        if (packetClass == null) {
            return VALIDATION_NULL_CLASS;
        }
        boolean hasServerExecutor = IServerExecutor.class.isAssignableFrom(packetClass);
        boolean hasClientExecutor = IClientExecutor.class.isAssignableFrom(packetClass);
        if (hasServerExecutor && hasClientExecutor) {
            return VALIDATION_BOTH_EXECUTORS;
        }
        if (!hasServerExecutor && !hasClientExecutor) {
            return VALIDATION_NO_EXECUTOR;
        }
        return VALIDATION_OK;
    }

    @NotNull
    public static PacketBuffer encodePacket(@NotNull PacketHandler packetHandler, @NotNull IPacket packet) {
        if (packet == null) {
            throw new IllegalArgumentException("Packet cannot be null");
        }
        int id = packetHandler.getPacketId(packet.getClass());
        if (id < 0) {
            throw new IllegalArgumentException("Unregistered packet class: " + packet.getClass().getName());
        }
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeVarInt(id);
            packet.encode(buf);
            return buf;
        } catch (RuntimeException ex) {
            buf.release();
            throw ex;
        }
    }

    @NotNull
    public static IPacket decodePacket(@NotNull PacketHandler packetHandler, @NotNull ByteBuf rawPayload,
                                       @NotNull Class<?> executor) throws NoSuchMethodException,
                                                                   InvocationTargetException,
                                                                   InstantiationException,
                                                                   IllegalAccessException {
        PacketBuffer payload = new InboundPacketBuffer(rawPayload);
        int id = payload.readVarInt();
        Class<? extends IPacket> clazz = packetHandler.getPacketClass(id);
        if (clazz == null || !executor.isAssignableFrom(clazz)) {
            throw new IllegalArgumentException("Unexpected packet id " + id + " for " + executor.getSimpleName());
        }
        IPacket packet = clazz.getConstructor().newInstance();
        packet.decode(payload);
        if (payload.readableBytes() != 0) {
            throw new DecoderException("Trailing bytes for " + clazz.getName() + ": " + payload.readableBytes());
        }
        return packet;
    }
}
