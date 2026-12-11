package gregtech.core.network.packets;

import gregtech.common.metatileentities.MetaTileEntityClipboard;
import gregtech.core.network.InboundPacketBuffer;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InboundPacketSafetyTest {

    @Test
    void inboundBufferTranslatesOverlongVarLongAndCorruptNbtToDecoderException() {
        InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.buffer());
        try {
            buf.writeVarLong(Long.MIN_VALUE);
            buf.writeVarLong(Long.MAX_VALUE);
            assertEquals(Long.MIN_VALUE, buf.readVarLong());
            assertEquals(Long.MAX_VALUE, buf.readVarLong());

            buf.writeBytes(new byte[] { -1, -1, -1, -1, -1, -1, -1, -1, -1, -1, 0 });
            assertThrows(DecoderException.class, buf::readVarLong);

            buf.clear();
            buf.writeByte(10); // TAG_Compound
            buf.writeShort(0);
            buf.writeByte(99); // Invalid nested tag id
            assertThrows(DecoderException.class, buf::readCompoundTag);

            buf.clear();
            buf.writeBytes(new byte[] { 10, 0, 1, (byte) 0xFF, 0 }); // Invalid Modified UTF-8 in root name
            assertThrows(DecoderException.class, buf::readCompoundTag);
        } finally {
            buf.release();
        }
    }

    @Test
    void inboundBufferWrapsExcessiveNbtDepthAsDecoderException() throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeByte(10);
            out.writeUTF("");
            for (int depth = 0; depth < 520; depth++) {
                out.writeByte(10);
                out.writeUTF("n");
            }
            out.writeByte(0);
        }
        InboundPacketBuffer buf = new InboundPacketBuffer(Unpooled.wrappedBuffer(raw.toByteArray()));
        try {
            assertThrows(DecoderException.class, buf::readCompoundTag);
        } finally {
            buf.release();
        }
    }

    @Test
    void structureBuildRequestTranslatesBadUtf8LengthToDecoderException() {
        PacketBuffer raw = new PacketBuffer(Unpooled.buffer());
        try {
            raw.writeByte(PacketStructureBuildRequest.Action.EVALUATE.ordinal());
            raw.writeLong(0L);
            raw.writeVarInt(0);
            raw.writeVarInt(1);
            raw.writeByte(0x80);
            raw.writeByte(0x80);
            raw.writeByte(0x01); // 3-byte length prefix exceeds ByteBufUtils.readUTF8String limit
            InboundPacketBuffer inbound = new InboundPacketBuffer(raw);
            assertThrows(DecoderException.class, () -> new PacketStructureBuildRequest().decode(inbound));
        } finally {
            raw.release();
        }
    }

    @Test
    void serverPacketTargetSupportsScaledMonitorReachWithinDimension() {
        double maxReach = 8.0D + 7.0D * Math.sqrt(2.0D);
        assertTrue(ServerPacketTarget.inReach(0, 0, 12.0D * 12.0D, maxReach));
        assertFalse(ServerPacketTarget.inReach(0, 0, 20.0D * 20.0D, maxReach));
        assertFalse(ServerPacketTarget.inReach(0, 1, 1.0D, maxReach));
    }

    @Test
    void clipboardSanitizerDropsArbitraryTagsAndClampsPageBounds() {
        NBTTagCompound raw = new NBTTagCompound();
        raw.setShort("PageIndex", (short) 99);
        raw.setShort("TotalPages", (short) 40);
        raw.setBoolean("Unbreakable", true);
        NBTTagCompound page0 = new NBTTagCompound();
        page0.setShort("ButStat", (short) 12);
        page0.setString("Title", "123456789012345678901234567890");
        page0.setString("Task0", "12345678901234567890123456");
        page0.setString("Evil", "ignored");
        raw.setTag("Page0", page0);

        NBTTagCompound clean = MetaTileEntityClipboard.sanitizeClipboardNBT(raw);
        assertFalse(clean.hasKey("Unbreakable"));
        assertEquals(24, clean.getShort("PageIndex"));
        assertEquals(25, clean.getShort("TotalPages"));
        NBTTagCompound cleanPage = clean.getCompoundTag("Page0");
        assertEquals(12, cleanPage.getShort("ButStat"));
        assertEquals(25, cleanPage.getString("Title").length());
        assertEquals(23, cleanPage.getString("Task0").length());
        assertFalse(cleanPage.hasKey("Evil"));
    }

    @Test
    void clipboardApplyNbtPreservesItemMetadataWhileReplacingPages() {
        Bootstrap.register();
        ItemStack stack = new ItemStack(new Item());
        NBTTagCompound existing = new NBTTagCompound();
        NBTTagCompound display = new NBTTagCompound();
        display.setString("Name", "Workshop Checklist");
        existing.setTag("display", display);
        existing.setInteger("RepairCost", 3);
        existing.setTag("Page5", new NBTTagCompound());
        stack.setTagCompound(existing);

        NBTTagCompound incoming = new NBTTagCompound();
        incoming.setShort("PageIndex", (short) 2);
        incoming.setShort("TotalPages", (short) 1);
        incoming.setBoolean("Unbreakable", true);
        NBTTagCompound page0 = new NBTTagCompound();
        page0.setString("Title", "Updated");
        incoming.setTag("Page0", page0);

        MetaTileEntityClipboard.applyClipboardNBT(stack, incoming);
        NBTTagCompound tag = stack.getTagCompound();
        assertEquals("Workshop Checklist", tag.getCompoundTag("display").getString("Name"));
        assertEquals(3, tag.getInteger("RepairCost"));
        assertFalse(tag.hasKey("Unbreakable"));
        assertFalse(tag.hasKey("Page5"));
        assertEquals(2, tag.getShort("PageIndex"));
        assertEquals("Updated", tag.getCompoundTag("Page0").getString("Title"));
    }

    @Test
    void serverPacketTargetRejectsSpectatorAndUnmodifiableBlocks() {
        assertTrue(ServerPacketTarget.canModifyBlock(false, true));
        assertFalse(ServerPacketTarget.canModifyBlock(true, true));
        assertFalse(ServerPacketTarget.canModifyBlock(false, false));
        assertFalse(ServerPacketTarget.canModifyBlock(true, false));
    }

    @Test
    void clipboardSnapshotDetectsInPlaceRightClickUiMutations() {
        NBTTagCompound live = new NBTTagCompound();
        live.setShort("PageIndex", (short) 0);
        NBTTagCompound page0 = new NBTTagCompound();
        page0.setString("Title", "Initial");
        live.setTag("Page0", page0);

        NBTTagCompound snapshot = MetaTileEntityClipboard.copyNbt(live);
        assertFalse(MetaTileEntityClipboard.hasClipboardNbtChanged(snapshot, live));
        assertTrue(MetaTileEntityClipboard.hasClipboardNbtChanged(null, live));

        live.getCompoundTag("Page0").setString("Title", "Edited in UI");
        assertTrue(MetaTileEntityClipboard.hasClipboardNbtChanged(snapshot, live));
    }
}
