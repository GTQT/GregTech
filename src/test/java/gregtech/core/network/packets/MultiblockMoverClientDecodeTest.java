package gregtech.core.network.packets;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

class MultiblockMoverClientDecodeTest {

    @Test
    void clientDecodeRejectsInvalidCountAndOutOfRangeRelativeCoordinate() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            writeHeader(buf);
            buf.writeVarInt(1);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Client().decode(buf));

            buf.clear();
            writeHeader(buf);
            buf.writeVarInt(1);
            buf.writeShort(1025).writeShort(0).writeShort(0);
            buf.writeInt(0).writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Client().decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void clientDecodeRejectsInvalidFlagsAndInvalidMetaTileFacing() {
        Bootstrap.register();
        int stoneId = Block.getStateId(Blocks.STONE.getDefaultState());
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            writeHeader(buf);
            buf.writeVarInt(1);
            buf.writeShort(0).writeShort(0).writeShort(0);
            buf.writeInt(stoneId).writeByte(MultiblockMoverCodecHelper.FLAG_PAINTING_COLOR);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Client().decode(buf));

            buf.clear();
            writeHeader(buf);
            buf.writeVarInt(1);
            buf.writeShort(0).writeShort(0).writeShort(0);
            buf.writeInt(stoneId).writeByte(MultiblockMoverCodecHelper.FLAG_META_TILE);
            MultiblockMoverCodecHelper.writeResourceLocation(buf, new ResourceLocation("gregtech", "ebf"));
            buf.writeByte(6);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Client().decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void clientDecodeRejectsInvalidStateIdAndMissingFacingOrColor() {
        Bootstrap.register();
        int stoneId = Block.getStateId(Blocks.STONE.getDefaultState());
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            writeHeader(buf);
            buf.writeVarInt(1);
            buf.writeShort(0).writeShort(0).writeShort(0);
            buf.writeInt(-1).writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Client().decode(buf));

            buf.clear();
            writeHeader(buf);
            buf.writeVarInt(1);
            buf.writeShort(0).writeShort(0).writeShort(0);
            buf.writeInt(stoneId).writeByte(MultiblockMoverCodecHelper.FLAG_META_TILE
                    | MultiblockMoverCodecHelper.FLAG_PAINTING_COLOR);
            MultiblockMoverCodecHelper.writeResourceLocation(buf, new ResourceLocation("gregtech", "ebf"));
            buf.writeByte(2);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Client().decode(buf));
        } finally {
            buf.release();
        }
    }

    private static void writeHeader(PacketBuffer buf) {
        buf.writeBoolean(false);
        buf.writeUniqueId(new UUID(1L, 2L));
        buf.writeInt(0);
        buf.writeBlockPos(BlockPos.ORIGIN);
        buf.writeByte(0);
    }
}
