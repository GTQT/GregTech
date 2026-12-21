package gregtech.core.network.packets;

import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;
import gregtech.common.items.behaviors.multiblock.mover.MultiblockSnapshot.PreviewBlock;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockMoverCodecTest {

    @Test
    void directionAndCoordinateBoundsRejectIntegerMinValueOverflow() {
        assertEquals(-1, MultiblockMoverCodecHelper.normalizeDirection(-5));
        assertEquals(1, MultiblockMoverCodecHelper.normalizeDirection(0));
        assertEquals(1, MultiblockMoverCodecHelper.normalizeDirection(9));
        assertTrue(MultiblockMoverCodecHelper.isValidDirection(-1));
        assertTrue(MultiblockMoverCodecHelper.isValidDirection(1));
        assertFalse(MultiblockMoverCodecHelper.isValidDirection(0));
        assertFalse(MultiblockMoverCodecHelper.isValidDirection(2));

        assertTrue(MultiblockMoverCodecHelper.isValidRelativePosition(-1024, 0, 1024));
        assertTrue(MultiblockMoverCodecHelper.isValidRelativePosition(1024, -1024, -1024));
        assertFalse(MultiblockMoverCodecHelper.isValidRelativePosition(1025, 0, 0));
        assertFalse(MultiblockMoverCodecHelper.isValidRelativePosition(0, -1025, 0));
        assertFalse(MultiblockMoverCodecHelper.isValidRelativePosition(0, 0, Integer.MIN_VALUE));
        assertFalse(MultiblockMoverCodecHelper.isValidRelativePosition(Integer.MIN_VALUE, 0, 0));
    }

    @Test
    void previewFlagsNeverSetPaintingBitWithoutMetaTileBit() {
        assertEquals(0, MultiblockMoverCodecHelper.encodePreviewFlags(false, false, -1));
        assertEquals(1, MultiblockMoverCodecHelper.encodePreviewFlags(true, false, 0xFF00));
        assertEquals(0, MultiblockMoverCodecHelper.encodePreviewFlags(false, false, 0));
        assertEquals(2, MultiblockMoverCodecHelper.encodePreviewFlags(false, true, -1));
        assertEquals(6, MultiblockMoverCodecHelper.encodePreviewFlags(false, true, 0));
        assertEquals(7, MultiblockMoverCodecHelper.encodePreviewFlags(true, true, 0x123456));

        for (int valid : new int[] { 0, 1, 2, 3, 6, 7 }) {
            MultiblockMoverCodecHelper.validatePreviewFlags(valid);
        }
        for (int invalid : new int[] { -1, 4, 5, 8, 15 }) {
            assertThrows(IllegalArgumentException.class,
                    () -> MultiblockMoverCodecHelper.validatePreviewFlags(invalid));
        }
    }

    @Test
    void facingRotationAndPreviewCountValidationEnforcesProtocolLimits() {
        for (int f = 0; f <= 5; f++) {
            MultiblockMoverCodecHelper.validateFacing(f);
        }
        assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.validateFacing(-1));
        assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.validateFacing(6));
        for (int r = 0; r <= 3; r++) {
            MultiblockMoverCodecHelper.validateRotationId(r);
        }
        assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.validateRotationId(-1));
        assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.validateRotationId(4));

        MultiblockMoverCodecHelper.validatePreviewCount(0, 0);
        MultiblockMoverCodecHelper.validatePreviewCount(2, 22);
        MultiblockMoverCodecHelper.validatePreviewCount(16384, 16384 * 11);
        MultiblockMoverCodecHelper.validatePreviewCount(1, MultiblockMoverCodecHelper.MAX_PAYLOAD_BYTES);
        assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.validatePreviewCount(-1, 100));
        assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.validatePreviewCount(16385, 999999));
        assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.validatePreviewCount(2, 21));
        assertThrows(IllegalArgumentException.class,
                () -> MultiblockMoverCodecHelper.validatePreviewCount(1, MultiblockMoverCodecHelper.MAX_PAYLOAD_BYTES + 1));
    }

    @Test
    void resourceLocationCodecRoundTripsAndRejectsEmptyOrOversizedIds() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            ResourceLocation exactMax = new ResourceLocation("gt", String.join("", Collections.nCopies(125, "x")));
            MultiblockMoverCodecHelper.writeResourceLocation(buf, exactMax);
            assertEquals(exactMax, MultiblockMoverCodecHelper.readResourceLocation(buf));
            assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.readResourceLocation(buf));

            buf.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.readResourceLocation(buf));
            buf.clear();
            buf.writeByte(129);
            assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.readResourceLocation(buf));
            buf.clear();
            buf.writeByte(10).writeBytes(new byte[3]);
            assertThrows(IllegalArgumentException.class, () -> MultiblockMoverCodecHelper.readResourceLocation(buf));
            String longPath = String.join("", Collections.nCopies(126, "a"));
            assertThrows(IllegalArgumentException.class,
                    () -> MultiblockMoverCodecHelper.writeResourceLocation(buf, new ResourceLocation("gt", longPath)));
        } finally {
            buf.release();
        }
    }

    @Test
    void serverPacketEncodesHandFlagAndRejectsInvalidDecodeInputs() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            PacketMultiblockMover.Server.switchMode(EnumHand.OFF_HAND).encode(buf);
            assertEquals(1, buf.readByte());
            assertTrue(buf.readBoolean());
            buf.clear();
            PacketMultiblockMover.Server.switchMode(EnumHand.MAIN_HAND).encode(buf);
            assertEquals(1, buf.readByte());
            assertFalse(buf.readBoolean());
            buf.clear();
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Server().encode(buf));
            buf.clear();
            buf.writeByte(0);
            buf.writeUniqueId(UUID.randomUUID());
            buf.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Server().decode(buf));
            buf.clear();
            buf.writeByte(9);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Server().decode(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void clientStartPacketRoundTripsPlainMetaTileAndPaintedBlocks() {
        Bootstrap.register();
        int stoneId = Block.getStateId(Blocks.STONE.getDefaultState());
        PreviewBlock plainWithColor = new PreviewBlock(new BlockPos(-2, 0, 3), stoneId, false, null, -1, 0xABCDEF);
        PreviewBlock mteUnpainted = new PreviewBlock(BlockPos.ORIGIN, stoneId, true,
                new ResourceLocation("gregtech", "ebf"), 2, -1);
        PreviewBlock mtePainted = new PreviewBlock(new BlockPos(1, 2, -1), stoneId, false,
                new ResourceLocation("gregtech", "hatch"), 5, 0x336699);

        PacketMultiblockMover.Client original = PacketMultiblockMover.Client.start(
                new UUID(11L, 22L), -1, new BlockPos(10, 64, -20), RotationStep.CLOCKWISE_90,
                Arrays.asList(plainWithColor, mteUnpainted, mtePainted));
        PacketBuffer first = new PacketBuffer(Unpooled.buffer());
        PacketBuffer second = new PacketBuffer(Unpooled.buffer());
        try {
            original.encode(first);
            PacketMultiblockMover.Client decoded = new PacketMultiblockMover.Client();
            decoded.decode(first);
            assertFalse(first.isReadable());
            decoded.encode(second);
            first.readerIndex(0);
            assertEquals(first, second);
        } finally {
            first.release();
            second.release();
        }
    }

    @Test
    void clientPacketRejectsNullSessionOutOfBoundsCoordAndInvalidFacing() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Client().encode(buf));
            PreviewBlock badCoord = new PreviewBlock(new BlockPos(Integer.MIN_VALUE, 0, 0), 0, false, null, -1, -1);
            PacketMultiblockMover.Client badCoordPkt = PacketMultiblockMover.Client.start(
                    new UUID(1L, 2L), 0, BlockPos.ORIGIN, RotationStep.NONE, Collections.singletonList(badCoord));
            assertThrows(IllegalArgumentException.class, () -> badCoordPkt.encode(buf));

            buf.clear();
            PreviewBlock badFacing = new PreviewBlock(BlockPos.ORIGIN, 0, false,
                    new ResourceLocation("gregtech", "mte"), 6, -1);
            PacketMultiblockMover.Client badFacingPkt = PacketMultiblockMover.Client.start(
                    new UUID(1L, 2L), 0, BlockPos.ORIGIN, RotationStep.NONE, Collections.singletonList(badFacing));
            assertThrows(IllegalArgumentException.class, () -> badFacingPkt.encode(buf));

            buf.clear();
            buf.writeBoolean(false);
            buf.writeUniqueId(new UUID(1L, 2L));
            buf.writeInt(0);
            buf.writeBlockPos(BlockPos.ORIGIN);
            buf.writeByte(4);
            assertThrows(IllegalArgumentException.class, () -> new PacketMultiblockMover.Client().decode(buf));
        } finally {
            buf.release();
        }
    }
}
