package gregtech.core.network.internal;

import gregtech.api.network.IPacket;

import net.minecraft.util.IntIdentityHashBiMap;

public class PacketHandler {

    private static final PacketHandler INSTANCE = new PacketHandler(10);

    private final IntIdentityHashBiMap<Class<? extends IPacket>> packetMap;

    PacketHandler(int initialCapacity) {
        packetMap = new IntIdentityHashBiMap<>(initialCapacity);
    }

    protected static PacketHandler getInstance() {
        return INSTANCE;
    }

    private int ID = 1;

    public void reservePacketId(int expectedId) {
        if (ID != expectedId) {
            throw new IllegalStateException("Expected to reserve packet ID " + expectedId + ", next ID is " + ID);
        }
        ID++;
    }

    public void registerPacket(Class<? extends IPacket> packetClass) {
        if (packetClass == null) {
            throw new IllegalArgumentException("Packet class cannot be null");
        }
        if (packetMap.getId(packetClass) != -1) {
            throw new IllegalArgumentException("Packet already registered: " + packetClass.getName());
        }
        packetMap.put(packetClass, ID++);
    }

    public int getPacketId(Class<? extends IPacket> packetClass) {
        return packetMap.getId(packetClass);
    }

    public Class<? extends IPacket> getPacketClass(int packetId) {
        return packetMap.get(packetId);
    }
}
