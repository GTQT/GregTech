package gregtech.core.network.packets;

import gregtech.api.util.GTLog;
import gregtech.common.gui.widget.prospector.ProspectorMode;
import gregtech.core.network.InboundPacketBuffer;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;

public class PacketProspecting {

    public int chunkX;
    public int chunkZ;
    public int playerChunkX;
    public int playerChunkZ;
    public int posX;
    public int posZ;
    public ProspectorMode mode;
    public HashMap<Integer, String>[][] map;
    public Set<String> ores;

    @SuppressWarnings("unused")
    public PacketProspecting() {}

    public PacketProspecting(int chunkX, int chunkZ, int playerChunkX, int playerChunkZ, int posX, int posZ,
                             ProspectorMode mode) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.playerChunkX = playerChunkX;
        this.playerChunkZ = playerChunkZ;
        this.posX = posX;
        this.posZ = posZ;
        this.mode = mode;
        if (mode == ProspectorMode.BEDROCK_FLUID || mode == ProspectorMode.BEDROCK_ORE) {
            // noinspection unchecked
            map = new HashMap[1][1];
        } else {
            // noinspection unchecked
            map = new HashMap[16][16];
        }

        ores = new HashSet<>();
    }

    public static PacketProspecting readPacketData(PacketBuffer buffer) {
        int chunkX = buffer.readInt();
        int chunkZ = buffer.readInt();
        int playerChunkX = buffer.readInt();
        int playerChunkZ = buffer.readInt();
        int posX = buffer.readInt();
        int posZ = buffer.readInt();
        int mode = buffer.readInt();
        if (mode < 0 || mode >= ProspectorMode.VALUES.length) {
            throw new DecoderException("Invalid prospector mode " + mode);
        }
        PacketProspecting packet = new PacketProspecting(chunkX, chunkZ, playerChunkX, playerChunkZ,
                posX, posZ, ProspectorMode.VALUES[mode]);
        int aSize = packet.map.length;
        int checkOut = 0;
        for (int i = 0; i < aSize; i++)
            for (int j = 0; j < aSize; j++) {
                int kSize = buffer.readVarInt();
                if (kSize < 0 || kSize > 4096 || kSize > buffer.readableBytes() / 3) {
                    throw new DecoderException("Invalid prospecting column size " + kSize);
                }
                if (kSize == 0) continue;
                packet.map[i][j] = new HashMap<>();
                for (int k = 0; k < kSize; k++) {
                    int y = buffer.readShort();
                    String name = buffer.readString(1000);
                    packet.map[i][j].put(y, name);
                    if (packet.mode == ProspectorMode.ORE || y == 1)
                        packet.ores.add(name);
                    checkOut++;
                }
            }
        int checkOut2 = buffer.readInt();
        if (checkOut != checkOut2) {
            throw new DecoderException("Mismatched prospecting entry count: expected " + checkOut2 +
                    ", read " + checkOut);
        }
        return packet;
    }

    public static PacketProspecting readPacketData(NBTTagCompound nbt) {
        if (nbt.hasKey("buffer")) {
            PacketBuffer buffer = new InboundPacketBuffer(Unpooled.wrappedBuffer(nbt.getByteArray("buffer")));
            try {
                PacketProspecting packet = readPacketData(buffer);
                if (buffer.isReadable()) {
                    throw new DecoderException("Trailing bytes in saved prospector map: " + buffer.readableBytes());
                }
                return packet;
            } catch (DecoderException | IndexOutOfBoundsException e) {
                GTLog.logger.error("Invalid saved prospector map", e);
                return null;
            } finally {
                buffer.release();
            }
        }
        return null;
    }

    public NBTTagCompound writePacketData() {
        NBTTagCompound nbt = new NBTTagCompound();
        PacketBuffer buffer = new PacketBuffer(Unpooled.buffer());
        try {
            writePacketData(buffer);
            nbt.setByteArray("buffer", ByteBufUtil.getBytes(buffer));
            return nbt;
        } finally {
            buffer.release();
        }
    }

    public void writePacketData(PacketBuffer buffer) {
        buffer.writeInt(chunkX);
        buffer.writeInt(chunkZ);
        buffer.writeInt(playerChunkX);
        buffer.writeInt(playerChunkZ);
        buffer.writeInt(posX);
        buffer.writeInt(posZ);
        buffer.writeInt(mode.ordinal());
        int aSize = 0;
        if (this.mode == ProspectorMode.ORE)
            aSize = 16;
        else if (this.mode == ProspectorMode.BEDROCK_FLUID || this.mode == ProspectorMode.BEDROCK_ORE)
            aSize = 1;
        int checkOut = 0;
        for (int i = 0; i < aSize; i++)
            for (int j = 0; j < aSize; j++) {
                if (map[i][j] == null)
                    buffer.writeByte(0);
                else {
                    buffer.writeVarInt(map[i][j].keySet().size());
                    for (int key : map[i][j].keySet()) {
                        buffer.writeShort(key);
                        buffer.writeString(map[i][j].get(key));
                        checkOut++;
                    }
                }
            }
        buffer.writeInt(checkOut);
    }

    public void addBlock(int x, int y, int z, String orePrefix) {
        if (this.mode == ProspectorMode.ORE) {
            if (map[x][z] == null)
                map[x][z] = new HashMap<>();
            map[x][z].put(y, orePrefix);
            ores.add(orePrefix);
        } else if (this.mode == ProspectorMode.BEDROCK_FLUID || this.mode == ProspectorMode.BEDROCK_ORE) {
            if (map[x][z] == null)
                map[x][z] = new HashMap<>();
            map[x][z].put(y, orePrefix);
            if (y == 1) {
                ores.add(orePrefix);
            }
        }
    }
}
