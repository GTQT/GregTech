package gregtech.common.wireless;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ReportedException;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Pure Java 8 atomic file store for Minecraft {@code WorldSavedData} compressed NBT files.
 * <p>
 * Preserves the exact vanilla {@code { "data": <compound> }} GZIP NBT format while providing
 * atomic temp-file replacement, {@code .bak} snapshot recovery, and fail-closed distinction
 * between absent files (new world) and corrupt/unreadable files on disk.
 */
public final class WirelessSavedDataStore {

    public static final int STATUS_ABSENT = 0;
    public static final int STATUS_LOADED_PRIMARY = 1;
    public static final int STATUS_RECOVERED_BACKUP = 2;
    public static final int STATUS_CORRUPT = 3;

    static final String NBT_DATA = "data";
    static final String BACKUP_SUFFIX = ".bak";
    static final String TEMP_SUFFIX = ".tmp";
    static final int MAX_UNCOMPRESSED_BYTES = 64 * 1024 * 1024;

    private WirelessSavedDataStore() {}

    public static Path backupPath(Path primaryPath) {
        return primaryPath.resolveSibling(primaryPath.getFileName().toString() + BACKUP_SUFFIX);
    }

    static Path tempPath(Path primaryPath) {
        return primaryPath.resolveSibling(primaryPath.getFileName().toString() + TEMP_SUFFIX);
    }

    public static LoadOutcome load(Path primaryPath) {
        Path backup = backupPath(primaryPath);
        boolean primaryExists = Files.exists(primaryPath);
        boolean backupExists = Files.exists(backup);
        if (!primaryExists && !backupExists) {
            return LoadOutcome.absent();
        }

        Candidate primary = primaryExists ? readCandidate(primaryPath) : Candidate.missing();
        if (primary.data != null) {
            return LoadOutcome.loadedPrimary(primary.data);
        }

        Candidate backupCandidate = backupExists ? readCandidate(backup) : Candidate.missing();
        if (backupCandidate.data != null) {
            return LoadOutcome.recoveredBackup(backupCandidate.data, primary.error);
        }

        return LoadOutcome.corrupt(primary.error, backupCandidate.error);
    }

    public static void saveAtomic(Path primaryPath, NBTTagCompound payload) throws IOException {
        saveAtomic(primaryPath, payload, Files::move);
    }

    static void saveAtomic(Path primaryPath, NBTTagCompound payload, FileMover mover) throws IOException {
        Path parent = primaryPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        byte[] compressed = encodeCompressedWrapper(payload);
        Path temp = tempPath(primaryPath);
        try {
            writeFullyAndSync(temp, compressed);
            if (Files.isRegularFile(primaryPath) && readCandidate(primaryPath).data != null) {
                Files.copy(primaryPath, backupPath(primaryPath), StandardCopyOption.REPLACE_EXISTING);
            }
            moveAtomically(temp, primaryPath, mover);
        } catch (IOException e) {
            if (Files.isRegularFile(temp)) {
                Files.deleteIfExists(temp);
            }
            throw e;
        }
    }

    static void moveAtomically(Path source, Path target, FileMover mover) throws IOException {
        try {
            mover.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            mover.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static byte[] encodeCompressedWrapper(NBTTagCompound payload) throws IOException {
        NBTTagCompound wrapper = new NBTTagCompound();
        wrapper.setTag(NBT_DATA, payload);
        ByteArrayOutputStream baos = new ByteArrayOutputStream(1024);
        try (DataOutputStream dos = new DataOutputStream(new GZIPOutputStream(baos))) {
            CompressedStreamTools.write(wrapper, dos);
        }
        return baos.toByteArray();
    }

    static NBTTagCompound readNbtPayload(Path path) throws IOException {
        return readNbtPayload(path, MAX_UNCOMPRESSED_BYTES);
    }

    static NBTTagCompound readNbtPayload(Path path, int maxUncompressedBytes) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw new IOException("Not a regular file: " + path.getFileName());
        }
        if (Files.size(path) == 0L) {
            throw new IOException("Empty file (0 bytes): " + path.getFileName());
        }
        byte[] uncompressed = decompressGzipBounded(path, maxUncompressedBytes);
        NBTTagCompound root = readExactRootCompound(uncompressed);
        if (!root.hasKey(NBT_DATA, Constants.NBT.TAG_COMPOUND)) {
            throw new IOException("Missing or non-compound 'data' root tag");
        }
        return root.getCompoundTag(NBT_DATA);
    }

    static byte[] decompressGzipBounded(Path path, int maxBytes) throws IOException {
        try (InputStream raw = Files.newInputStream(path);
             GZIPInputStream gzip = new GZIPInputStream(raw)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxBytes, 4096));
            byte[] buf = new byte[8192];
            int total = 0;
            int read;
            while ((read = gzip.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new IOException("Decompressed payload exceeds limit: " + maxBytes);
                }
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static NBTTagCompound readExactRootCompound(byte[] uncompressed) throws IOException {
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(uncompressed))) {
            NBTTagCompound root = CompressedStreamTools.read(dis, NBTSizeTracker.INFINITE);
            if (dis.read() != -1) {
                throw new IOException("Trailing bytes after root NBT compound");
            }
            return root;
        } catch (ReportedException | NullPointerException | NegativeArraySizeException e) {
            throw new IOException("Corrupt NBT structure: " + e.getMessage(), e);
        }
    }

    private static void writeFullyAndSync(Path temp, byte[] bytes) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        try (FileChannel channel = FileChannel.open(temp,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            while (buf.hasRemaining()) {
                channel.write(buf);
            }
            channel.force(true);
        }
    }

    private static Candidate readCandidate(Path path) {
        try {
            return Candidate.valid(readNbtPayload(path, MAX_UNCOMPRESSED_BYTES));
        } catch (IOException e) {
            String msg = e.getMessage();
            return Candidate.invalid(msg != null ? msg : e.getClass().getSimpleName());
        }
    }

    @FunctionalInterface
    interface FileMover {

        void move(Path source, Path target, CopyOption... options) throws IOException;
    }

    public static final class LoadOutcome {

        final int status;
        final @Nullable NBTTagCompound data;
        final @Nullable String primaryError;
        final @Nullable String backupError;

        private LoadOutcome(int status, @Nullable NBTTagCompound data,
                            @Nullable String primaryError, @Nullable String backupError) {
            this.status = status;
            this.data = data;
            this.primaryError = primaryError;
            this.backupError = backupError;
        }

        public int getStatus() {
            return status;
        }

        public @Nullable NBTTagCompound getData() {
            return data;
        }

        public @Nullable String getPrimaryError() {
            return primaryError;
        }

        public @Nullable String getBackupError() {
            return backupError;
        }

        static LoadOutcome absent() {
            return new LoadOutcome(STATUS_ABSENT, null, null, null);
        }

        static LoadOutcome loadedPrimary(NBTTagCompound data) {
            return new LoadOutcome(STATUS_LOADED_PRIMARY, data, null, null);
        }

        static LoadOutcome recoveredBackup(NBTTagCompound data, String primaryError) {
            return new LoadOutcome(STATUS_RECOVERED_BACKUP, data, primaryError, null);
        }

        static LoadOutcome corrupt(String primaryError, String backupError) {
            return new LoadOutcome(STATUS_CORRUPT, null, primaryError, backupError);
        }
    }

    private static final class Candidate {

        final @Nullable NBTTagCompound data;
        final @Nullable String error;

        private Candidate(@Nullable NBTTagCompound data, @Nullable String error) {
            this.data = data;
            this.error = error;
        }

        static Candidate valid(NBTTagCompound data) {
            return new Candidate(data, null);
        }

        static Candidate invalid(String error) {
            return new Candidate(null, error);
        }

        static Candidate missing() {
            return new Candidate(null, "missing");
        }
    }
}
