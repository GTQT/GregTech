package gregtech.api.util.virtualregistry;

import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/**
 * Pure flush-scheduling, retry-backoff, and envelope-validation helpers extracted from
 * {@link VirtualEnderRegistry} and {@link AtomicRegistryStore}.
 */
public final class VirtualRegistryPolicy {

    public static final long MIN_SUBMIT_INTERVAL_TICKS = 20L;
    public static final long METADATA_DEBOUNCE_TICKS = 20L;
    public static final long METADATA_MAX_WAIT_TICKS = 100L;
    public static final long CONTENT_MAX_WAIT_TICKS = 900L;
    public static final int MAGIC = 0x47545652;
    public static final int FORMAT_VERSION = 1;
    public static final int HEADER_BYTES = 24;
    public static final int MAX_COMPRESSED_BYTES = 32 * 1024 * 1024;

    private VirtualRegistryPolicy() {}

    public static boolean isMetadataFlushDue(long tick, long lastSubmit, long firstMeta, long lastMeta) {
        if (tick - lastSubmit < MIN_SUBMIT_INTERVAL_TICKS || firstMeta < 0L) {
            return false;
        }
        return tick - lastMeta >= METADATA_DEBOUNCE_TICKS || tick - firstMeta >= METADATA_MAX_WAIT_TICKS;
    }

    public static boolean isContentFlushDue(long tick, long lastSubmit, long firstContent) {
        if (tick - lastSubmit < MIN_SUBMIT_INTERVAL_TICKS || firstContent < 0L) {
            return false;
        }
        return tick - firstContent >= CONTENT_MAX_WAIT_TICKS;
    }

    public static long computeFailureBackoffTicks(int consecutiveFailures) {
        long shift = Math.min(Math.max(0, consecutiveFailures - 1), 4);
        return Math.min(1200L, 100L << shift);
    }

    public static int computeEnvelopeCrc32(int formatVersion, long generation, byte[] gzipBytes) {
        CRC32 crc = new CRC32();
        ByteBuffer meta = ByteBuffer.allocate(16);
        meta.putInt(formatVersion);
        meta.putLong(generation);
        meta.putInt(gzipBytes.length);
        crc.update(meta.array());
        crc.update(gzipBytes);
        return (int) crc.getValue();
    }

    public static boolean isValidFileSize(long fileSize) {
        return fileSize >= HEADER_BYTES && fileSize <= HEADER_BYTES + (long) MAX_COMPRESSED_BYTES;
    }

    public static String validateEnvelopeHeader(int magic, int version, long generation, int gzipLength,
                                                int fileLength) {
        if (magic != MAGIC) {
            return "Invalid magic header: 0x" + Integer.toHexString(magic);
        }
        if (version != FORMAT_VERSION) {
            return "Unsupported format version: " + version;
        }
        if (generation < 1L) {
            return "Invalid generation: " + generation;
        }
        if (gzipLength <= 0 || gzipLength > MAX_COMPRESSED_BYTES || HEADER_BYTES + gzipLength != fileLength) {
            return "Length mismatch: gzipLength=" + gzipLength + " fileSize=" + fileLength;
        }
        return null;
    }
}
