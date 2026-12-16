package gregtech.api.util.virtualregistry;

import gregtech.api.GTValues;
import gregtech.api.util.GTLog;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ReportedException;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

final class AtomicRegistryStore {

    static final String PRIMARY_FILE_NAME = GTValues.MODID + ".virtual_entry_data.dat";
    static final String BACKUP_FILE_NAME = GTValues.MODID + ".virtual_entry_data.dat.bak";

    private static final String PUBLIC_KEY = "Public";
    private static final String PRIVATE_KEY = "Private";
    private static final int MAGIC = 0x47545652; // "GTVR"
    private static final int FORMAT_VERSION = 1;
    private static final int HEADER_BYTES = 24;
    private static final int MAX_NBT_DEPTH = 512;
    static final int MAX_COMPRESSED_BYTES = 32 * 1024 * 1024;
    static final int MAX_UNCOMPRESSED_BYTES = 64 * 1024 * 1024;
    static final long MAX_NBT_TRACKER_BYTES = 256L * 1024L * 1024L;
    static final int MAX_TOTAL_ENTRIES = 100_000;

    private static final AtomicInteger IO_THREAD_COUNTER = new AtomicInteger();

    private final Path directory;
    private final Path primaryPath;
    private final Path backupPath;
    private final Path tempPath;
    private final ExecutorService executor;
    private final long maxNbtTrackerBytes;

    private long slotAGen;
    private long slotBGen;
    private long latestGeneration;
    private volatile boolean aborted;

    AtomicRegistryStore(@NotNull Path directory) {
        this(directory, MAX_NBT_TRACKER_BYTES);
    }

    AtomicRegistryStore(@NotNull Path directory, long maxNbtTrackerBytes) {
        this.directory = directory;
        this.primaryPath = directory.resolve(PRIMARY_FILE_NAME);
        this.backupPath = directory.resolve(BACKUP_FILE_NAME);
        this.tempPath = directory.resolve(GTValues.MODID + ".virtual_entry_data." + UUID.randomUUID() + ".tmp");
        this.maxNbtTrackerBytes = maxNbtTrackerBytes;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "GT-VirtualEnderRegistry-IO-" + IO_THREAD_COUNTER.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    Future<?> submit(Runnable task) {
        return executor.submit(task);
    }

    void shutdown(long timeoutSeconds) {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(timeoutSeconds, TimeUnit.SECONDS)) {
                this.aborted = true;
                GTLog.logger.error("Timed out waiting {}s for VirtualEnderRegistry I/O executor in {}",
                        timeoutSeconds, directory);
                executor.shutdownNow();
                if (!executor.awaitTermination(5L, TimeUnit.SECONDS)) {
                    GTLog.logger.error("VirtualEnderRegistry I/O thread in {} did not terminate after interrupt",
                            directory);
                }
            }
        } catch (InterruptedException e) {
            this.aborted = true;
            Thread.currentThread().interrupt();
            GTLog.logger.error("Interrupted waiting for VirtualEnderRegistry I/O executor in {}", directory, e);
            executor.shutdownNow();
        }
    }

    LoadResult load() {
        boolean primaryExists = Files.exists(primaryPath);
        boolean backupExists = Files.exists(backupPath);
        if (!primaryExists && !backupExists) {
            this.slotAGen = 0L;
            this.slotBGen = 0L;
            this.latestGeneration = 0L;
            return LoadResult.empty();
        }

        Candidate primary = primaryExists ? readCandidate(primaryPath, maxNbtTrackerBytes) : Candidate.missing();
        Candidate backup = backupExists ? readCandidate(backupPath, maxNbtTrackerBytes) : Candidate.missing();

        this.slotAGen = primary.valid ? primary.generation : 0L;
        this.slotBGen = backup.valid ? backup.generation : 0L;

        if (primary.valid && backup.valid) {
            Candidate chosen = primary.generation >= backup.generation ? primary : backup;
            this.latestGeneration = chosen.generation;
            return LoadResult.loaded(chosen.registries, chosen.generation);
        }
        if (primary.valid) {
            if (backupExists) {
                GTLog.logger.warn("VirtualEnderRegistry backup '{}' was invalid ({}); recovered from '{}' (gen={})",
                        backupPath, backup.error, primaryPath, primary.generation);
            }
            this.latestGeneration = primary.generation;
            return LoadResult.loaded(primary.registries, primary.generation);
        }
        if (backup.valid) {
            if (primaryExists) {
                GTLog.logger.warn("VirtualEnderRegistry primary '{}' was invalid ({}); recovered from '{}' (gen={})",
                        primaryPath, primary.error, backupPath, backup.generation);
            }
            this.latestGeneration = backup.generation;
            return LoadResult.loaded(backup.registries, backup.generation);
        }

        GTLog.logger.error("VirtualEnderRegistry failed to load any valid snapshot in '{}'. " +
                        "Primary ({}): {}; Backup ({}): {}. Entering fail-closed fault state.",
                directory, primaryPath.getFileName(), primary.error, backupPath.getFileName(), backup.error);
        this.latestGeneration = 0L;
        return LoadResult.corrupted();
    }

    static byte[] serializeRootUncompressed(Map<UUID, VirtualRegistryMap> registries) throws IOException {
        int totalEntries = 0;
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound privateTag = new NBTTagCompound();
        for (Map.Entry<UUID, VirtualRegistryMap> entry : registries.entrySet()) {
            VirtualRegistryMap map = entry.getValue();
            if (map == null || map.isEmpty()) continue;
            totalEntries += map.entryCount();
            if (totalEntries > MAX_TOTAL_ENTRIES) {
                throw new IOException("VirtualEnderRegistry exceeds max entry count: " + totalEntries);
            }
            NBTTagCompound mapTag = map.serializeNBT();
            if (entry.getKey() == null) {
                root.setTag(PUBLIC_KEY, mapTag);
            } else {
                privateTag.setTag(entry.getKey().toString(), mapTag);
            }
        }
        root.setTag(PRIVATE_KEY, privateTag);

        ByteArrayOutputStream baos = new ByteArrayOutputStream(4096);
        try (DataOutputStream dos = new DataOutputStream(baos)) {
            CompressedStreamTools.write(root, dos);
            dos.flush();
        }
        byte[] raw = baos.toByteArray();
        if (raw.length > MAX_UNCOMPRESSED_BYTES) {
            throw new IOException("Uncompressed VirtualEnderRegistry snapshot exceeds limit: " + raw.length);
        }
        return raw;
    }

    long writeNextGeneration(byte[] uncompressedNbt) throws IOException {
        if (this.aborted) {
            throw new IOException("AtomicRegistryStore was aborted");
        }
        if (uncompressedNbt.length > MAX_UNCOMPRESSED_BYTES) {
            throw new IOException("Uncompressed payload exceeds limit: " + uncompressedNbt.length);
        }
        try {
            readNbtExact(uncompressedNbt, this.maxNbtTrackerBytes);
        } catch (NbtBudgetExceededException | ReportedException | IllegalArgumentException e) {
            throw new IOException("Snapshot failed reader budget verification: " + e.getMessage(), e);
        }

        long nextGen = this.latestGeneration + 1L;
        boolean targetPrimary = this.slotAGen <= this.slotBGen;
        Path targetPath = targetPrimary ? this.primaryPath : this.backupPath;
        writeGenerationToTarget(targetPath, nextGen, uncompressedNbt);
        this.latestGeneration = nextGen;
        if (targetPrimary) {
            this.slotAGen = nextGen;
        } else {
            this.slotBGen = nextGen;
        }
        return nextGen;
    }

    private void writeGenerationToTarget(Path targetPath, long generation, byte[] uncompressedNbt) throws IOException {
        if (this.aborted) {
            throw new IOException("AtomicRegistryStore was aborted");
        }
        Files.createDirectories(directory);
        byte[] gzipBytes = gzipCompress(uncompressedNbt);
        if (gzipBytes.length <= 0 || gzipBytes.length > MAX_COMPRESSED_BYTES) {
            throw new IOException("Compressed VirtualEnderRegistry payload out of range: " + gzipBytes.length);
        }

        int crc = computeCrc32(FORMAT_VERSION, generation, gzipBytes);
        ByteBuffer envelope = ByteBuffer.allocate(HEADER_BYTES + gzipBytes.length);
        envelope.putInt(MAGIC);
        envelope.putInt(FORMAT_VERSION);
        envelope.putLong(generation);
        envelope.putInt(crc);
        envelope.putInt(gzipBytes.length);
        envelope.put(gzipBytes);
        envelope.flip();

        boolean moved = false;
        try {
            try (FileChannel channel = FileChannel.open(tempPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                while (envelope.hasRemaining()) {
                    channel.write(envelope);
                }
                channel.force(true);
            }
            if (this.aborted) {
                throw new IOException("AtomicRegistryStore aborted before commit");
            }
            moveAtomicallyWithFallback(tempPath, targetPath);
            moved = true;
        } finally {
            if (!moved) {
                try {
                    Files.deleteIfExists(tempPath);
                } catch (IOException ignored) {}
            }
        }
    }

    private static void moveAtomicallyWithFallback(Path src, Path dst) throws IOException {
        try {
            Files.move(src, dst, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static byte[] gzipCompress(byte[] uncompressed) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.max(256, uncompressed.length / 2));
        try (GZIPOutputStream gzip = new GZIPOutputStream(baos)) {
            gzip.write(uncompressed);
            gzip.finish();
        }
        return baos.toByteArray();
    }

    private static int computeCrc32(int formatVersion, long generation, byte[] gzipBytes) {
        CRC32 crc = new CRC32();
        ByteBuffer meta = ByteBuffer.allocate(16);
        meta.putInt(formatVersion);
        meta.putLong(generation);
        meta.putInt(gzipBytes.length);
        crc.update(meta.array());
        crc.update(gzipBytes);
        return (int) crc.getValue();
    }

    private static Candidate readCandidate(Path path, long maxNbtTrackerBytes) {
        try {
            long fileSize = Files.size(path);
            if (fileSize < HEADER_BYTES || fileSize > HEADER_BYTES + (long) MAX_COMPRESSED_BYTES) {
                return Candidate.invalid("Invalid file size: " + fileSize);
            }
            byte[] raw = Files.readAllBytes(path);
            if (raw.length != fileSize) {
                return Candidate.invalid("Short read: expected " + fileSize + " got " + raw.length);
            }
            ByteBuffer buf = ByteBuffer.wrap(raw);
            int magic = buf.getInt();
            if (magic != MAGIC) {
                return Candidate.invalid("Invalid magic header: 0x" + Integer.toHexString(magic));
            }
            int version = buf.getInt();
            if (version != FORMAT_VERSION) {
                return Candidate.invalid("Unsupported format version: " + version);
            }
            long generation = buf.getLong();
            if (generation < 1L) {
                return Candidate.invalid("Invalid generation: " + generation);
            }
            int expectedCrc = buf.getInt();
            int gzipLength = buf.getInt();
            if (gzipLength <= 0 || gzipLength > MAX_COMPRESSED_BYTES || HEADER_BYTES + gzipLength != raw.length) {
                return Candidate.invalid("Length mismatch: gzipLength=" + gzipLength + " fileSize=" + raw.length);
            }

            byte[] gzipBytes = new byte[gzipLength];
            buf.get(gzipBytes);
            int actualCrc = computeCrc32(version, generation, gzipBytes);
            if (actualCrc != expectedCrc) {
                return Candidate.invalid("CRC32 mismatch");
            }

            byte[] uncompressed = gzipDecompressBounded(gzipBytes);
            NBTTagCompound root = readNbtExact(uncompressed, maxNbtTrackerBytes);
            Map<UUID, VirtualRegistryMap> registries = parseAndValidateRoot(root);
            return Candidate.valid(generation, registries);
        } catch (IOException | ReportedException | IllegalArgumentException | BufferUnderflowException |
                 NbtBudgetExceededException e) {
            return Candidate.invalid(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static byte[] gzipDecompressBounded(byte[] gzipBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(MAX_UNCOMPRESSED_BYTES, gzipBytes.length * 4));
        byte[] chunk = new byte[8192];
        int total = 0;
        try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(gzipBytes))) {
            int n;
            while ((n = gis.read(chunk)) != -1) {
                total += n;
                if (total > MAX_UNCOMPRESSED_BYTES) {
                    throw new IOException("Uncompressed registry payload exceeds limit: " + MAX_UNCOMPRESSED_BYTES);
                }
                out.write(chunk, 0, n);
            }
        }
        return out.toByteArray();
    }

    private static NBTTagCompound readNbtExact(byte[] uncompressed, long maxNbtTrackerBytes) throws IOException {
        validateNbtWireDepth(uncompressed);
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(uncompressed))) {
            NBTTagCompound root = CompressedStreamTools.read(dis, new BudgetedNbtTracker(maxNbtTrackerBytes));
            if (dis.read() != -1) {
                throw new IOException("Trailing bytes after root NBT compound");
            }
            return root;
        }
    }

    private static void validateNbtWireDepth(byte[] uncompressed) throws IOException {
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(uncompressed))) {
            int rootType = dis.readUnsignedByte();
            if (rootType != Constants.NBT.TAG_COMPOUND) {
                throw new IOException("Root NBT tag is not a compound: " + rootType);
            }
            skipUtf(dis);
            skipNbtPayload(dis, Constants.NBT.TAG_COMPOUND, 0);
            if (dis.read() != -1) {
                throw new IOException("Trailing bytes after root NBT compound");
            }
        }
    }

    private static void skipNbtPayload(DataInputStream dis, int tagType, int depth) throws IOException {
        if (depth > MAX_NBT_DEPTH) {
            throw new IOException("NBT nesting depth exceeds " + MAX_NBT_DEPTH);
        }
        switch (tagType) {
            case Constants.NBT.TAG_BYTE -> skipExact(dis, 1L);
            case Constants.NBT.TAG_SHORT -> skipExact(dis, 2L);
            case Constants.NBT.TAG_INT, Constants.NBT.TAG_FLOAT -> skipExact(dis, 4L);
            case Constants.NBT.TAG_LONG, Constants.NBT.TAG_DOUBLE -> skipExact(dis, 8L);
            case Constants.NBT.TAG_BYTE_ARRAY -> skipExact(dis, requireNonNegativeLen(dis.readInt()));
            case Constants.NBT.TAG_STRING -> skipUtf(dis);
            case Constants.NBT.TAG_LIST -> {
                int elemType = dis.readUnsignedByte();
                int len = requireNonNegativeLen(dis.readInt());
                if (len > 0 && elemType == Constants.NBT.TAG_END) {
                    throw new IOException("Non-empty NBT list with TAG_End elements");
                }
                for (int i = 0; i < len; i++) {
                    skipNbtPayload(dis, elemType, depth + 1);
                }
            }
            case Constants.NBT.TAG_COMPOUND -> {
                while (true) {
                    int childType = dis.readUnsignedByte();
                    if (childType == Constants.NBT.TAG_END) break;
                    skipUtf(dis);
                    skipNbtPayload(dis, childType, depth + 1);
                }
            }
            case Constants.NBT.TAG_INT_ARRAY -> skipExact(dis, requireNonNegativeLen(dis.readInt()) * 4L);
            case Constants.NBT.TAG_LONG_ARRAY -> skipExact(dis, requireNonNegativeLen(dis.readInt()) * 8L);
            default -> throw new IOException("Unknown NBT tag type: " + tagType);
        }
    }

    private static int requireNonNegativeLen(int len) throws IOException {
        if (len < 0) throw new IOException("Negative NBT collection length: " + len);
        return len;
    }

    private static void skipUtf(DataInputStream dis) throws IOException {
        skipExact(dis, dis.readUnsignedShort());
    }

    private static void skipExact(DataInputStream dis, long bytes) throws IOException {
        long remaining = bytes;
        while (remaining > 0L) {
            long skipped = dis.skip(remaining);
            if (skipped <= 0L) {
                if (dis.read() == -1) {
                    throw new IOException("Unexpected EOF while scanning NBT payload");
                }
                remaining--;
            } else {
                remaining -= skipped;
            }
        }
    }

    private static Map<UUID, VirtualRegistryMap> parseAndValidateRoot(NBTTagCompound root) {
        Map<UUID, VirtualRegistryMap> result = new HashMap<>();
        int[] entryCounter = new int[] { 0 };
        for (String key : root.getKeySet()) {
            if (!PUBLIC_KEY.equals(key) && !PRIVATE_KEY.equals(key)) {
                throw new IllegalArgumentException("Unexpected root key in VirtualEnderRegistry: " + key);
            }
        }
        if (root.hasKey(PUBLIC_KEY)) {
            if (root.getTagId(PUBLIC_KEY) != Constants.NBT.TAG_COMPOUND) {
                throw new IllegalArgumentException("Public tag is not a compound");
            }
            VirtualRegistryMap publicMap = VirtualRegistryMap.deserializeStrict(
                    root.getCompoundTag(PUBLIC_KEY), entryCounter, MAX_TOTAL_ENTRIES);
            if (!publicMap.isEmpty()) {
                result.put(null, publicMap);
            }
        }
        if (root.hasKey(PRIVATE_KEY)) {
            if (root.getTagId(PRIVATE_KEY) != Constants.NBT.TAG_COMPOUND) {
                throw new IllegalArgumentException("Private tag is not a compound");
            }
            NBTTagCompound privateEntries = root.getCompoundTag(PRIVATE_KEY);
            for (String ownerKey : privateEntries.getKeySet()) {
                UUID owner = UUID.fromString(ownerKey);
                if (!owner.toString().equals(ownerKey)) {
                    throw new IllegalArgumentException("Non-canonical owner UUID: " + ownerKey);
                }
                if (privateEntries.getTagId(ownerKey) != Constants.NBT.TAG_COMPOUND) {
                    throw new IllegalArgumentException("Private owner map is not a compound: " + ownerKey);
                }
                VirtualRegistryMap privateMap = VirtualRegistryMap.deserializeStrict(
                        privateEntries.getCompoundTag(ownerKey), entryCounter, MAX_TOTAL_ENTRIES);
                if (!privateMap.isEmpty()) {
                    result.put(owner, privateMap);
                }
            }
        }
        return result;
    }

    static final class NbtBudgetExceededException extends RuntimeException {

        NbtBudgetExceededException(String message) {
            super(message);
        }
    }

    private static final class BudgetedNbtTracker extends NBTSizeTracker {

        private final long maxBytes;
        private long readBytes;

        private BudgetedNbtTracker(long maxBytes) {
            super(Long.MAX_VALUE);
            this.maxBytes = maxBytes;
        }

        @Override
        public void read(long bits) {
            this.readBytes += bits / 8L;
            if (this.readBytes > this.maxBytes) {
                throw new NbtBudgetExceededException("NBT budget exceeded: " + this.readBytes + " > " + this.maxBytes);
            }
        }
    }

    static final class LoadResult {

        final Map<UUID, VirtualRegistryMap> registries;
        final long generation;
        final boolean corrupted;

        private LoadResult(Map<UUID, VirtualRegistryMap> registries, long generation, boolean corrupted) {
            this.registries = registries;
            this.generation = generation;
            this.corrupted = corrupted;
        }

        static LoadResult empty() {
            return new LoadResult(new HashMap<>(), 0L, false);
        }

        static LoadResult loaded(Map<UUID, VirtualRegistryMap> registries, long generation) {
            return new LoadResult(registries, generation, false);
        }

        static LoadResult corrupted() {
            return new LoadResult(new HashMap<>(), 0L, true);
        }
    }

    private static final class Candidate {

        final boolean valid;
        final long generation;
        final @Nullable Map<UUID, VirtualRegistryMap> registries;
        final @Nullable String error;

        private Candidate(boolean valid, long generation, @Nullable Map<UUID, VirtualRegistryMap> registries,
                          @Nullable String error) {
            this.valid = valid;
            this.generation = generation;
            this.registries = registries;
            this.error = error;
        }

        static Candidate missing() {
            return new Candidate(false, 0L, null, "missing");
        }

        static Candidate invalid(String error) {
            return new Candidate(false, 0L, null, error);
        }

        static Candidate valid(long generation, Map<UUID, VirtualRegistryMap> registries) {
            return new Candidate(true, generation, registries, null);
        }
    }
}
