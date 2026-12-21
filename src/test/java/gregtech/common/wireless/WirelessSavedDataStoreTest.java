package gregtech.common.wireless;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.StringLength;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WirelessSavedDataStoreTest {

    @Test
    void absentThenTwoAtomicSavesCreateBackupAndAllowExtraRootKeys(@TempDir Path dir) throws IOException {
        Path dat = dir.resolve("nested").resolve("energy.dat");
        WirelessSavedDataStore.LoadOutcome initial = WirelessSavedDataStore.load(dat);
        assertEquals(WirelessSavedDataStore.STATUS_ABSENT, initial.status);
        assertNull(initial.data);
        WirelessSavedDataStore.saveAtomic(dat, payload("gen1", 100L));
        assertTrue(Files.exists(dat));
        assertFalse(Files.exists(WirelessSavedDataStore.backupPath(dat)));
        assertFalse(Files.exists(WirelessSavedDataStore.tempPath(dat)));
        assertEquals("gen1", WirelessSavedDataStore.load(dat).data.getString("label"));
        WirelessSavedDataStore.saveAtomic(dat, payload("gen2", 200L));
        assertTrue(Files.exists(WirelessSavedDataStore.backupPath(dat)));
        assertEquals("gen2", WirelessSavedDataStore.load(dat).data.getString("label"));
        assertEquals("gen1", WirelessSavedDataStore.readNbtPayload(WirelessSavedDataStore.backupPath(dat)).getString("label"));
        NBTTagCompound withExtra = new NBTTagCompound();
        withExtra.setInteger("DataVersion", 1343);
        withExtra.setTag("data", payload("extra", 300L));
        writeGzipCompound(dat, withExtra);
        assertEquals("extra", WirelessSavedDataStore.load(dat).data.getString("label"));
    }

    @Test
    void corruptOrMissingPrimaryRecoversFromBackupWithoutOverwritingBackup(@TempDir Path dir) throws IOException {
        Path dat = dir.resolve("energy.dat");
        Path bak = WirelessSavedDataStore.backupPath(dat);
        WirelessSavedDataStore.saveAtomic(dat, payload("gen1", 1L));
        WirelessSavedDataStore.saveAtomic(dat, payload("gen2", 2L));
        byte[] bakBytes = Files.readAllBytes(bak);

        Files.write(dat, new byte[] { 0x1f, (byte) 0x8b, 0x08 });
        WirelessSavedDataStore.LoadOutcome recovered = WirelessSavedDataStore.load(dat);
        assertEquals(WirelessSavedDataStore.STATUS_RECOVERED_BACKUP, recovered.status);
        assertEquals("gen1", recovered.data.getString("label"));
        assertNotNull(recovered.primaryError);
        WirelessSavedDataStore.saveAtomic(dat, payload("gen3", 3L));
        assertArrayEquals(bakBytes, Files.readAllBytes(bak));
        assertEquals("gen3", WirelessSavedDataStore.load(dat).data.getString("label"));
        Files.delete(dat);
        WirelessSavedDataStore.LoadOutcome fromBakOnly = WirelessSavedDataStore.load(dat);
        assertEquals(WirelessSavedDataStore.STATUS_RECOVERED_BACKUP, fromBakOnly.status);
        assertEquals("missing", fromBakOnly.primaryError);
        assertEquals("gen1", fromBakOnly.data.getString("label"));
    }

    @Test
    void unrecoverableCorruptionReturnsCorruptAcrossAllCombinations(@TempDir Path dir) throws IOException {
        Path dat = dir.resolve("corrupt.dat");
        Path bak = WirelessSavedDataStore.backupPath(dat);
        Files.write(dat, new byte[0]);
        WirelessSavedDataStore.LoadOutcome emptyOnly = WirelessSavedDataStore.load(dat);
        assertEquals(WirelessSavedDataStore.STATUS_CORRUPT, emptyOnly.status);
        assertNotNull(emptyOnly.primaryError);
        assertEquals("missing", emptyOnly.backupError);
        Files.write(bak, new byte[] { 1, 2, 3 });
        WirelessSavedDataStore.LoadOutcome bothBad = WirelessSavedDataStore.load(dat);
        assertEquals(WirelessSavedDataStore.STATUS_CORRUPT, bothBad.status);
        assertNotNull(bothBad.backupError);
        Files.delete(dat);
        WirelessSavedDataStore.LoadOutcome bakBadOnly = WirelessSavedDataStore.load(dat);
        assertEquals(WirelessSavedDataStore.STATUS_CORRUPT, bakBadOnly.status);
        assertEquals("missing", bakBadOnly.primaryError);
        assertNotNull(bakBadOnly.backupError);
    }

    @Test
    void readNbtPayloadRejectsMalformedNbtTrailingBytesDirectoryAndOversize(@TempDir Path dir) throws IOException {
        Path subDir = Files.createDirectory(dir.resolve("dir.dat"));
        assertThrows(IOException.class, () -> WirelessSavedDataStore.readNbtPayload(subDir));
        Path noData = dir.resolve("nodata.dat");
        NBTTagCompound wrongType = new NBTTagCompound();
        wrongType.setInteger("data", 7);
        writeGzipCompound(noData, wrongType);
        assertThrows(IOException.class, () -> WirelessSavedDataStore.readNbtPayload(noData));
        Path trailing = dir.resolve("trailing.dat");
        NBTTagCompound wrapper = new NBTTagCompound();
        wrapper.setTag("data", payload("ok", 5L));
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(raw)) {
            CompressedStreamTools.write(wrapper, dos);
            dos.writeByte(0x2A);
        }
        writeGzipBytes(trailing, raw.toByteArray());
        assertThrows(IOException.class, () -> WirelessSavedDataStore.readNbtPayload(trailing));
        Path badTag = dir.resolve("badtag.dat");
        writeGzipBytes(badTag, new byte[] { 10, 0, 0, 99, 0, 0 });
        assertThrows(IOException.class, () -> WirelessSavedDataStore.readNbtPayload(badTag));
        Path valid = dir.resolve("valid.dat");
        WirelessSavedDataStore.saveAtomic(valid, payload("large-enough-payload-string", 99L));
        int exactLen = WirelessSavedDataStore.decompressGzipBounded(valid, 4096).length;
        assertEquals(99L, WirelessSavedDataStore.readNbtPayload(valid, exactLen).getLong("val"));
        assertThrows(IOException.class, () -> WirelessSavedDataStore.readNbtPayload(valid, exactLen - 1));
    }

    @Test
    void moveAtomicallyFallsBackAndFailedMoveCleansUpTempFile(@TempDir Path dir) throws IOException {
        Path dat = dir.resolve("atomic.dat");
        WirelessSavedDataStore.saveAtomic(dat, payload("initial", 10L));
        byte[] before = Files.readAllBytes(dat);

        AtomicInteger attempts = new AtomicInteger();
        WirelessSavedDataStore.saveAtomic(dat, payload("fallback", 20L), (src, dst, opts) -> {
            if (attempts.incrementAndGet() == 1) {
                throw new AtomicMoveNotSupportedException(src.toString(), dst.toString(), "unsupported");
            }
            assertEquals(1, opts.length);
            assertEquals(StandardCopyOption.REPLACE_EXISTING, opts[0]);
            Files.move(src, dst, opts);
        });
        assertEquals(2, attempts.get());
        assertEquals("fallback", WirelessSavedDataStore.load(dat).data.getString("label"));
        assertArrayEquals(before, Files.readAllBytes(WirelessSavedDataStore.backupPath(dat)));
        byte[] afterFallback = Files.readAllBytes(dat);
        assertThrows(IOException.class, () -> WirelessSavedDataStore.saveAtomic(dat, payload("boom", 30L),
                (Path s, Path t, CopyOption... o) -> { throw new IOException("rename failed"); }));
        assertFalse(Files.exists(WirelessSavedDataStore.tempPath(dat)));
        assertArrayEquals(afterFallback, Files.readAllBytes(dat));
    }

    @Property(tries = 40)
    void truncationAlwaysRecoversBackupAndBitFlipNeverLosesValidState(
            @ForAll @StringLength(min = 1, max = 24) String label,
            @ForAll @LongRange(min = 0, max = 1_000_000L) long value,
            @ForAll @IntRange(min = 0, max = 200) int offset) throws IOException {
        Path dir = Files.createTempDirectory("gt-wireless-prop-");
        Path dat = dir.resolve("prop.dat");
        try {
            WirelessSavedDataStore.saveAtomic(dat, payload("base-" + label, value));
            WirelessSavedDataStore.saveAtomic(dat, payload("next-" + label, value + 1L));
            byte[] bytes = Files.readAllBytes(dat);
            byte[] truncated = new byte[offset % bytes.length];
            System.arraycopy(bytes, 0, truncated, 0, truncated.length);
            Files.write(dat, truncated);
            WirelessSavedDataStore.LoadOutcome truncOut = WirelessSavedDataStore.load(dat);
            assertEquals(WirelessSavedDataStore.STATUS_RECOVERED_BACKUP, truncOut.status);
            assertEquals("base-" + label, truncOut.data.getString("label"));
            assertEquals(value, truncOut.data.getLong("val"));
            byte[] flipped = bytes.clone();
            flipped[offset % bytes.length] ^= 0x5A;
            Files.write(dat, flipped);
            int flipStatus = WirelessSavedDataStore.load(dat).status;
            assertTrue(flipStatus == WirelessSavedDataStore.STATUS_RECOVERED_BACKUP
                    || flipStatus == WirelessSavedDataStore.STATUS_LOADED_PRIMARY);
        } finally {
            Files.deleteIfExists(WirelessSavedDataStore.backupPath(dat));
            Files.deleteIfExists(dat); Files.deleteIfExists(dir);
        }
    }

    private static NBTTagCompound payload(String label, long value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("label", label); tag.setLong("val", value);
        return tag;
    }
    private static void writeGzipCompound(Path target, NBTTagCompound compound) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(new GZIPOutputStream(baos))) { CompressedStreamTools.write(compound, dos); }
        Files.write(target, baos.toByteArray());
    }
    private static void writeGzipBytes(Path target, byte[] raw) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(baos)) { gzip.write(raw); }
        Files.write(target, baos.toByteArray());
    }
}
