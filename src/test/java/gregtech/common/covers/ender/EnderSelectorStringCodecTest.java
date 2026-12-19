package gregtech.common.covers.ender;

import gregtech.api.util.GTLog;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualChest;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.network.PacketBuffer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;

import io.netty.buffer.Unpooled;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static gregtech.common.covers.ender.CoverEnderLinkLifecycleTest.newItemCover;
import static gregtech.common.covers.ender.EnderSelectorMutantKillTest.oneRowSnapshot;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class EnderSelectorStringCodecTest {

    private static final UUID OWNER = new UUID(5L, 51L);
    private static Capability<IItemHandler> prevItemCap;

    @BeforeAll
    static void setUpCap() {
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDownCap() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
    }

    private static String repeatChar(char c, int count) {
        char[] chars = new char[count];
        for (int i = 0; i < count; i++) chars[i] = c;
        return new String(chars);
    }

    @Test
    void writeStringSafeHandlesExactLimitAndTruncatesOverlimitPrefix() {
        Logger prevLogger = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            String exact = repeatChar('a', 32767);
            EnderSelectorSyncHandler.writePageSnapshot(buf, oneRowSnapshot("EILink#00000002", exact, true));
            assertEquals(exact, EnderSelectorSyncHandler.readPageSnapshot(buf).rows.get(0).description);
            verify(mockLogger, never()).error(anyString(), any(Object.class));

            buf.clear();
            String over = repeatChar('b', 32767) + "XYZ";
            EnderSelectorSyncHandler.writePageSnapshot(buf, oneRowSnapshot("EILink#00000002", over, true));
            assertEquals(repeatChar('b', 32767),
                    EnderSelectorSyncHandler.readPageSnapshot(buf).rows.get(0).description);
            verify(mockLogger).error(anyString(), any(Object.class));
        } finally {
            buf.release();
            GTLog.logger = prevLogger;
        }
    }

    private static void writeSingleRowHeader(PacketBuffer buf) {
        buf.writeInt(0);
        buf.writeInt(1);
        buf.writeInt(1);
        buf.writeInt(VirtualEntry.DEFAULT_COLOR_INT);
        buf.writeBoolean(true);
        buf.writeBoolean(false);
        buf.writeVarInt(1);
        buf.writeLong(1L);
        buf.writeInt(0);
    }

    @Test
    void readStringSafeRejectsNegativeLengthAndKeepsNullSentinelSilent() {
        Logger prevLogger = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            writeSingleRowHeader(buf);
            buf.writeVarInt(-5);
            buf.writeVarInt(32768);
            buf.writeInt(0);
            buf.writeBoolean(false);
            buf.writeByte(EnderSelectorSyncHandler.PREVIEW_EMPTY);
            EnderSelectorSyncHandler.PageSnapshot snap = EnderSelectorSyncHandler.readPageSnapshot(buf);
            assertNull(snap.rows.get(0).name);
            assertNull(snap.rows.get(0).description);
            verify(mockLogger).error(anyString(), any(), any());
        } finally {
            buf.release();
            GTLog.logger = prevLogger;
        }
    }

    @Test
    void readStringSafeRejectsTruncatedLengthWithoutThrowing() {
        Logger prevLogger = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            CoverEnderItemLink cover = newItemCover(new AtomicLong(0L), null);
            EnderSelectorSyncHandler<VirtualChest> sh =
                    new EnderSelectorSyncHandler<>(cover, EntryTypes.ENDER_ITEM, OWNER);
            byte[] payload = "ab".getBytes(StandardCharsets.UTF_8);
            buf.writeByte(VirtualEnderRegistry.EditStatus.INVALID.ordinal());
            buf.writeLong(1L);
            buf.writeInt(0);
            buf.writeVarInt(payload.length + 10);
            buf.writeBytes(payload);
            sh.readOnClient(11, buf);
            verify(mockLogger).error(anyString(), any(), any());
        } finally {
            buf.release();
            GTLog.logger = prevLogger;
        }
    }
}
