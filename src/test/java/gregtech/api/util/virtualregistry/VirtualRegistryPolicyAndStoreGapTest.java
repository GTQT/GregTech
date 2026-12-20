package gregtech.api.util.virtualregistry;

import net.minecraft.init.Bootstrap;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VirtualRegistryPolicyAndStoreGapTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void flushTimingAndBackoffFollowThresholds() {
        assertFalse(VirtualRegistryPolicy.isMetadataFlushDue(30L, 15L, 0L, 0L));
        assertFalse(VirtualRegistryPolicy.isMetadataFlushDue(50L, 0L, -1L, 0L));
        assertFalse(VirtualRegistryPolicy.isMetadataFlushDue(50L, 0L, 40L, 40L));
        assertFalse(VirtualRegistryPolicy.isMetadataFlushDue(60L, 0L, 50L, 55L));
        assertTrue(VirtualRegistryPolicy.isMetadataFlushDue(60L, 0L, 40L, 40L));
        assertTrue(VirtualRegistryPolicy.isMetadataFlushDue(110L, 0L, 10L, 105L));
        assertFalse(VirtualRegistryPolicy.isContentFlushDue(30L, 15L, 0L));
        assertFalse(VirtualRegistryPolicy.isContentFlushDue(1000L, 0L, -1L));
        assertFalse(VirtualRegistryPolicy.isContentFlushDue(919L, 0L, 20L));
        assertFalse(VirtualRegistryPolicy.isContentFlushDue(1000L, 981L, 0L));
        assertTrue(VirtualRegistryPolicy.isContentFlushDue(1000L, 980L, 0L));
        assertTrue(VirtualRegistryPolicy.isContentFlushDue(920L, 0L, 20L));
        assertEquals(100L, VirtualRegistryPolicy.computeFailureBackoffTicks(0));
        assertEquals(100L, VirtualRegistryPolicy.computeFailureBackoffTicks(1));
        assertEquals(200L, VirtualRegistryPolicy.computeFailureBackoffTicks(2));
        assertEquals(400L, VirtualRegistryPolicy.computeFailureBackoffTicks(3));
        assertEquals(800L, VirtualRegistryPolicy.computeFailureBackoffTicks(4));
        assertEquals(1200L, VirtualRegistryPolicy.computeFailureBackoffTicks(5));
        assertEquals(1200L, VirtualRegistryPolicy.computeFailureBackoffTicks(99));
    }

    @Test
    void envelopeHeaderAndFileSizeValidationRejectCorruptHeaders() {
        assertFalse(VirtualRegistryPolicy.isValidFileSize(23L));
        assertTrue(VirtualRegistryPolicy.isValidFileSize(24L));
        assertTrue(VirtualRegistryPolicy.isValidFileSize(24L + VirtualRegistryPolicy.MAX_COMPRESSED_BYTES));
        assertFalse(VirtualRegistryPolicy.isValidFileSize(25L + VirtualRegistryPolicy.MAX_COMPRESSED_BYTES));
        assertNull(VirtualRegistryPolicy.validateEnvelopeHeader(
                VirtualRegistryPolicy.MAGIC, VirtualRegistryPolicy.FORMAT_VERSION, 1L, 10, 34));
        assertNull(VirtualRegistryPolicy.validateEnvelopeHeader(
                VirtualRegistryPolicy.MAGIC, VirtualRegistryPolicy.FORMAT_VERSION, 1L,
                VirtualRegistryPolicy.MAX_COMPRESSED_BYTES, 24 + VirtualRegistryPolicy.MAX_COMPRESSED_BYTES));
        assertFalse(VirtualRegistryPolicy.validateEnvelopeHeader(0x1234, 1, 1L, 10, 34).isEmpty());
        assertFalse(VirtualRegistryPolicy.validateEnvelopeHeader(VirtualRegistryPolicy.MAGIC, 2, 1L, 10, 34).isEmpty());
        assertFalse(VirtualRegistryPolicy.validateEnvelopeHeader(VirtualRegistryPolicy.MAGIC, 1, 0L, 10, 34).isEmpty());
        assertFalse(VirtualRegistryPolicy.validateEnvelopeHeader(VirtualRegistryPolicy.MAGIC, 1, 1L, 0, 24).isEmpty());
        assertFalse(VirtualRegistryPolicy.validateEnvelopeHeader(VirtualRegistryPolicy.MAGIC, 1, 1L,
                VirtualRegistryPolicy.MAX_COMPRESSED_BYTES + 1, 25 + VirtualRegistryPolicy.MAX_COMPRESSED_BYTES).isEmpty());
        assertFalse(VirtualRegistryPolicy.validateEnvelopeHeader(VirtualRegistryPolicy.MAGIC, 1, 1L, 10, 35).isEmpty());
    }

    @Test
    void atomicRegistryStoreRejectsCorruptMagicVersionAndCrc(@TempDir Path dir) throws Exception {
        byte[] payload = new byte[32];
        ByteBuffer buf = ByteBuffer.wrap(payload);
        buf.putInt(0xDEADBEEF).putInt(1).putLong(1L).putInt(0).putInt(8);
        Files.write(dir.resolve(AtomicRegistryStore.PRIMARY_FILE_NAME), payload);
        AtomicRegistryStore store = new AtomicRegistryStore(dir);
        AtomicRegistryStore.LoadResult res = store.load();
        assertTrue(res.corrupted);
        store.shutdown(5L);
    }

    @Property
    void crc32DependsOnVersionGenerationAndPayload(@ForAll int version, @ForAll long gen, @ForAll byte first) {
        byte[] a = new byte[] { first, 1, 2 };
        byte[] b = new byte[] { (byte) (first ^ 1), 1, 2 };
        int c1 = VirtualRegistryPolicy.computeEnvelopeCrc32(version, gen, a);
        int c2 = VirtualRegistryPolicy.computeEnvelopeCrc32(version, gen, b);
        assertEquals(c1, VirtualRegistryPolicy.computeEnvelopeCrc32(version, gen, a));
        assertNotEquals(c1, c2);
        assertNotEquals(c1, VirtualRegistryPolicy.computeEnvelopeCrc32(version ^ 1, gen, a));
        assertNotEquals(c1, VirtualRegistryPolicy.computeEnvelopeCrc32(version, gen ^ 1L, a));
    }

    @Property
    void backoffIsMonotonicAndCapped(@ForAll @IntRange(min = -5, max = 50) int failures) {
        long b1 = VirtualRegistryPolicy.computeFailureBackoffTicks(failures);
        long b2 = VirtualRegistryPolicy.computeFailureBackoffTicks(failures + 1);
        assertTrue(b1 >= 100L && b1 <= 1200L);
        assertTrue(b2 >= b1);
    }
}
