package gregtech.core.network.packets;

import gregtech.api.pattern.StructureBuildResult;
import gregtech.core.network.packets.PacketStructureBuildResponse.BillSnapshot;
import gregtech.core.network.packets.PacketStructureBuildResponse.BuildResultSnapshot;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureBuildCodecTest {

    @Test
    void overrideOffsetValidationHandlesBoundariesAndIntegerMinValue() {
        assertTrue(StructureBuildCodecHelper.isValidOverrideOffset(0, 0, 0, 0));
        assertTrue(StructureBuildCodecHelper.isValidOverrideOffset(-64, 64, -64, 64));
        assertTrue(StructureBuildCodecHelper.isValidOverrideOffset(64, -64, 64, 64));
        assertFalse(StructureBuildCodecHelper.isValidOverrideOffset(65, 0, 0, 64));
        assertFalse(StructureBuildCodecHelper.isValidOverrideOffset(0, -65, 0, 64));
        assertFalse(StructureBuildCodecHelper.isValidOverrideOffset(0, 0, Integer.MIN_VALUE, 64));
        assertFalse(StructureBuildCodecHelper.isValidOverrideOffset(0, 0, 0, -1));
    }

    @Test
    void buildCooldownChecksDimensionElapsedTicksAndClockRollback() {
        assertTrue(StructureBuildCodecHelper.isBuildCooldownReady(null, 0L, 100L, 40));
        assertTrue(StructureBuildCodecHelper.isBuildCooldownReady(new long[] { 0L }, 0L, 100L, 40));
        assertTrue(StructureBuildCodecHelper.isBuildCooldownReady(new long[] { 1L, 95L }, 0L, 100L, 40));
        assertFalse(StructureBuildCodecHelper.isBuildCooldownReady(new long[] { 0L, 100L }, 0L, 100L, 40));
        assertFalse(StructureBuildCodecHelper.isBuildCooldownReady(new long[] { 0L, 100L }, 0L, 139L, 40));
        assertTrue(StructureBuildCodecHelper.isBuildCooldownReady(new long[] { 0L, 100L }, 0L, 140L, 40));
        assertTrue(StructureBuildCodecHelper.isBuildCooldownReady(new long[] { 0L, 200L }, 0L, 150L, 40));
    }

    @Test
    void validateCountAndReadChannelKeyHandleOneByteTwoByteAndMalformedInputs() {
        assertEquals(0, StructureBuildCodecHelper.validateCount(0, 10, "item"));
        assertEquals(10, StructureBuildCodecHelper.validateCount(10, 10, "item"));
        assertThrows(DecoderException.class, () -> StructureBuildCodecHelper.validateCount(-1, 10, "item"));
        assertThrows(DecoderException.class, () -> StructureBuildCodecHelper.validateCount(11, 10, "item"));

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            String longKey = String.join("", Collections.nCopies(130, "k"));
            byte[] bytes = longKey.getBytes(StandardCharsets.UTF_8);
            buf.writeByte((bytes.length & 0x7F) | 0x80).writeByte(bytes.length >> 7).writeBytes(bytes);
            assertEquals(longKey, StructureBuildCodecHelper.readChannelKey(buf));

            buf.clear();
            buf.writeByte(10).writeBytes(new byte[3]);
            assertThrows(DecoderException.class, () -> StructureBuildCodecHelper.readChannelKey(buf));
            buf.clear();
            buf.writeBytes(new byte[] { (byte) 0x80, (byte) 0x80, 0x00 });
            assertThrows(DecoderException.class, () -> StructureBuildCodecHelper.readChannelKey(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void requestDecodeConsumesMalformedActionChannelCountAndOverrideCount() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeByte(99).writeInt(1234);
            new PacketStructureBuildRequest().decode(buf);
            assertFalse(buf.isReadable());

            buf.clear();
            buf.writeByte(PacketStructureBuildRequest.Action.EXECUTE.ordinal());
            buf.writeBlockPos(BlockPos.ORIGIN);
            buf.writeVarInt(300);
            buf.writeInt(99);
            new PacketStructureBuildRequest().decode(buf);
            assertFalse(buf.isReadable());

            buf.clear();
            buf.writeByte(PacketStructureBuildRequest.Action.EXECUTE.ordinal());
            buf.writeBlockPos(BlockPos.ORIGIN);
            buf.writeVarInt(0);
            buf.writeVarInt(-1);
            buf.writeInt(99);
            new PacketStructureBuildRequest().decode(buf);
            assertFalse(buf.isReadable());
            PacketStructureBuildRequest.clearCooldown(new UUID(1L, 2L));
            PacketStructureBuildRequest.clearAllCooldowns();
        } finally {
            buf.release();
        }
    }

    @Test
    void responseBillRoundTripsWithStacksOver127AndRoles() {
        Bootstrap.register();
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 1);
        StructureBuildResult result = StructureBuildResult.builder()
                .recordPlacedCell().recordRequiredItem(iron, 200)
                .recordMissingItem(iron, 150).recordRoleItem("casing", iron).build();

        PacketBuffer first = new PacketBuffer(Unpooled.buffer());
        PacketBuffer second = new PacketBuffer(Unpooled.buffer());
        try {
            PacketStructureBuildResponse.bill(9, result, true).encode(first);
            PacketStructureBuildResponse decoded = new PacketStructureBuildResponse();
            decoded.decode(first);
            assertFalse(first.isReadable());
            decoded.encode(second);
            first.readerIndex(0);
            assertEquals(first, second);
            assertBillWireCounts(second, 150, 9, 200);
        } finally {
            first.release();
            second.release();
        }
    }

    private static void assertBillWireCounts(PacketBuffer wire, int missingCount, int reqId, int requiredCount) {
        assertEquals(0, wire.readByte());
        assertEquals(1, wire.readVarInt());
        assertEquals(1, wire.readVarInt());
        ByteBufUtils.readItemStack(wire);
        assertEquals(missingCount, wire.readVarInt());
        assertEquals(reqId, wire.readVarInt());
        assertEquals(1, wire.readVarInt());
        ByteBufUtils.readItemStack(wire);
        assertEquals(requiredCount, wire.readVarInt());
    }

    @Test
    void responseSnapshotModelsExposeAllFields() {
        Bootstrap.register();
        List<ItemStack> items = Collections.singletonList(new ItemStack(Items.IRON_INGOT, 3));
        Map<String, List<ItemStack>> roles = Collections.singletonMap("coil", items);
        BillSnapshot bill = new BillSnapshot(9, 12, items, items, roles, false);
        assertEquals(9, bill.getRequestId());
        assertEquals(12, bill.getPlacedCells());
        assertEquals(items, bill.getRequiredItems());
        assertEquals(items, bill.getMissingItems());
        assertEquals(roles, bill.getRoleItems());
        assertFalse(bill.isNetworkLinked());
        assertTrue(new BillSnapshot(1, 0, items, items, roles, true).isNetworkLinked());

        BuildResultSnapshot snap = new BuildResultSnapshot(4, false, items);
        assertEquals(4, snap.getPlacedCells());
        assertFalse(snap.isHandledByController());
        assertEquals(items, snap.getMissingItems());
        assertTrue(new BuildResultSnapshot(1, true, items).isHandledByController());
    }

    @Test
    void responseRejectsUnknownKindAndInvalidStackOrRoleCounts() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            buf.writeByte(9);
            buf.writeVarInt(0);
            buf.writeVarInt(0);
            assertThrows(IllegalArgumentException.class, () -> new PacketStructureBuildResponse().decode(buf));

            buf.clear();
            buf.writeByte(0);
            buf.writeVarInt(1);
            buf.writeVarInt(-1);
            assertThrows(DecoderException.class, () -> new PacketStructureBuildResponse().decode(buf));

            buf.clear();
            buf.writeByte(0);
            buf.writeVarInt(1);
            buf.writeVarInt(0);
            buf.writeVarInt(7);
            buf.writeVarInt(0);
            buf.writeVarInt(200);
            assertThrows(DecoderException.class, () -> new PacketStructureBuildResponse().decode(buf));
        } finally {
            buf.release();
        }
    }
}
