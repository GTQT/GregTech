package gregtech.core.network.packets;

import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler.FluidVeinWorldEntry;
import gregtech.common.gui.widget.prospector.ProspectorMode;
import gregtech.core.network.packets.KeysPressedCodecHelper.DecodedKeys;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketKeysAndMiscCodecTest {

    @Test
    void keysPressedCodecRoundTripsEmptyAndBoundaryEntries() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeVarInt(0);
            assertEquals(0, KeysPressedCodecHelper.decodeKeyEntries(buf, 2).keys.length);
            buf.clear();
            buf.writeVarInt(2);
            KeysPressedCodecHelper.writeKeyEntry(buf, 0, true, false);
            KeysPressedCodecHelper.writeKeyEntry(buf, 1, false, true);
            DecodedKeys decoded = KeysPressedCodecHelper.decodeKeyEntries(buf, 2);
            assertArrayEquals(new int[] { 0, 1 }, decoded.keys);
            assertArrayEquals(new boolean[] { true, false }, decoded.pressed);
            assertArrayEquals(new boolean[] { false, true }, decoded.down);
        } finally {
            buf.release();
        }
    }

    @Test
    void keysPressedCodecRejectsInvalidCountLengthOrKeyIndex() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeVarInt(-1);
            assertThrows(DecoderException.class, () -> KeysPressedCodecHelper.decodeKeyEntries(buf, 11));
            buf.clear();
            buf.writeVarInt(12).writeBytes(new byte[36]);
            assertThrows(DecoderException.class, () -> KeysPressedCodecHelper.decodeKeyEntries(buf, 11));
            buf.clear();
            buf.writeVarInt(1).writeBytes(new byte[2]);
            assertThrows(DecoderException.class, () -> KeysPressedCodecHelper.decodeKeyEntries(buf, 11));
            buf.clear();
            buf.writeVarInt(1);
            KeysPressedCodecHelper.writeKeyEntry(buf, 11, true, true);
            assertThrows(DecoderException.class, () -> KeysPressedCodecHelper.decodeKeyEntries(buf, 11));
        } finally {
            buf.release();
        }
    }

    @Test
    void keysPressedExecuteBeforeDecodeAndHandAndSlotBoundsValidateCorrectly() {
        assertThrows(IllegalStateException.class, () -> new PacketKeysPressed().executeServer(null));
        ByteBuf buf = Unpooled.buffer();
        try {
            assertEquals(-1, KeysPressedCodecHelper.readHandOrdinal(buf, 2));
            buf.writeByte(0).writeByte(1).writeByte(2);
            assertEquals(0, KeysPressedCodecHelper.readHandOrdinal(buf, 2));
            assertEquals(1, KeysPressedCodecHelper.readHandOrdinal(buf, 2));
            assertEquals(-1, KeysPressedCodecHelper.readHandOrdinal(buf, 2));
        } finally {
            buf.release();
        }
        assertFalse(KeysPressedCodecHelper.isValidSlotIndex(-1, 10));
        assertTrue(KeysPressedCodecHelper.isValidSlotIndex(0, 10));
        assertTrue(KeysPressedCodecHelper.isValidSlotIndex(9, 10));
        assertFalse(KeysPressedCodecHelper.isValidSlotIndex(10, 10));
        assertFalse(KeysPressedCodecHelper.isValidSlotIndex(0, 0));
        PacketToolbeltSelectionChange.toClient(0, 0, null);
    }

    @Test
    void itemMouseEventAndReloadShadersPreserveWireBytes() {
        PacketBuffer wire = new PacketBuffer(Unpooled.wrappedBuffer(new byte[] { 1, 9, 42 }));
        PacketBuffer out = new PacketBuffer(Unpooled.buffer());
        try {
            PacketItemMouseEvent mouse = new PacketItemMouseEvent();
            mouse.decode(wire);
            assertFalse(wire.isReadable());
            mouse.encode(out);
            assertEquals(3, out.readableBytes());
            assertEquals(1, out.readByte());
            assertEquals(9, out.readByte());
            assertEquals(42, out.readByte());

            PacketReloadShaders shaders = new PacketReloadShaders();
            shaders.encode(out);
            shaders.decode(out);
            assertFalse(out.isReadable());
        } finally {
            wire.release();
            out.release();
        }
    }

    @Test
    void fluidVeinListRoundTripsWeightSkipsEmptyTagsAndRejectsBadSize() {
        HashMap<FluidVeinWorldEntry, Integer> map = new HashMap<>();
        map.put(new FluidVeinWorldEntry(null, 50, 1000), 12);
        PacketBuffer first = new PacketBuffer(Unpooled.buffer());
        PacketBuffer second = new PacketBuffer(Unpooled.buffer());
        try {
            assertEquals(0, KeysPressedCodecHelper.validateVeinListSize(0, 0));
            assertEquals(3, KeysPressedCodecHelper.validateVeinListSize(3, 3));
            new PacketFluidVeinList(map).encode(first);
            PacketFluidVeinList decoded = new PacketFluidVeinList();
            decoded.decode(first);
            decoded.encode(second);
            assertEquals(1, second.readVarInt());
            assertEquals(12, ByteBufUtils.readTag(second).getInteger("weight"));
            first.clear();
            first.writeVarInt(1);
            ByteBufUtils.writeTag(first, new NBTTagCompound());
            decoded.decode(first);
            second.clear();
            decoded.encode(second);
            assertEquals(0, second.readVarInt());
            first.clear();
            first.writeVarInt(-1);
            assertThrows(DecoderException.class, () -> new PacketFluidVeinList().decode(first));
        } finally {
            first.release();
            second.release();
        }
    }

    @Test
    void uiOpenRejectsNegativeOrOversizedUpdateCountsAndSupportsEmptyUpdates() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        PacketBuffer holder = new PacketBuffer(Unpooled.buffer());
        try {
            new PacketUIOpen(3, holder, 5, Collections.emptyList()).encode(buf);
            new PacketUIOpen().decode(buf);
            assertFalse(buf.isReadable());

            buf.clear();
            buf.writeVarInt(0).writeVarInt(1).writeVarInt(2).writeVarInt(-1);
            assertThrows(DecoderException.class, () -> new PacketUIOpen().decode(buf));
            buf.clear();
            buf.writeVarInt(0).writeVarInt(1).writeVarInt(2).writeVarInt(5).writeBytes(new byte[3]);
            assertThrows(DecoderException.class, () -> new PacketUIOpen().decode(buf));
        } finally {
            buf.release();
            holder.release();
        }
    }

    @Test
    void serverPacketTargetAndProspectingDirectBufferValidateBoundaries() {
        assertEquals(8.0D, ServerPacketTarget.monitorReach(Float.NaN), 1e-9);
        assertEquals(8.0D, ServerPacketTarget.monitorReach(0.5F), 1e-9);
        assertEquals(8.0D + 7.0D * Math.sqrt(2.0D), ServerPacketTarget.monitorReach(12.0F), 1e-9);
        assertTrue(ServerPacketTarget.inReach(0, 0, 0.0D, 0.0D));
        assertFalse(ServerPacketTarget.inReach(0, 0, -1.0D, 8.0D));
        assertFalse(ServerPacketTarget.inReach(0, 0, 1.0D, -8.0D));
        assertFalse(ServerPacketTarget.inReach(0, 0, 1.0D, Double.NaN));

        TileEntity tile = new TileEntity() {};
        assertSame(tile, ServerPacketTargetHelper.resolveLoadedTile(0, 0, "p", BlockPos.ORIGIN, () -> true, () -> tile));
        assertNull(ServerPacketTargetHelper.resolveLoadedTile(0, 1, "p", BlockPos.ORIGIN, () -> true, () -> tile));
        assertNull(ServerPacketTargetHelper.resolveLoadedTile(0, 0, "p", BlockPos.ORIGIN, () -> false, () -> tile));

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            for (int i = 0; i < 6; i++) buf.writeInt(0);
            buf.writeInt(-1);
            assertThrows(DecoderException.class, () -> PacketProspecting.readPacketData(buf));
            buf.clear();
            for (int i = 0; i < 6; i++) buf.writeInt(0);
            buf.writeInt(ProspectorMode.BEDROCK_FLUID.ordinal());
            buf.writeVarInt(4097);
            assertThrows(DecoderException.class, () -> PacketProspecting.readPacketData(buf));
        } finally {
            buf.release();
        }
    }
}
