package gregtech.api.persistence;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersistentDataTest {

    @Test
    void instanceReturnsSameSingletonAndNullPathThrowsOnGetTag() {
        PersistentData first = PersistentData.instance();
        PersistentData second = PersistentData.instance();
        PersistentData uninitialized = new PersistentData(null);

        assertNotNull(first);
        assertSame(first, second);
        assertThrows(IllegalStateException.class, uninitialized::getTag);
    }

    @Test
    void missingFileReturnsCachedEmptyTagAndSaveDoesNotCreateFile(@TempDir Path tempDir) {
        Path file = tempDir.resolve("missing.dat");
        PersistentData data = new PersistentData(file);

        data.save();
        assertFalse(Files.exists(file));

        NBTTagCompound loaded = data.getTag();
        assertTrue(loaded.isEmpty());
        assertSame(loaded, data.getTag());

        data.save();
        assertFalse(Files.exists(file));
    }

    @Test
    void saveCreatesNestedDirectoriesAndRoundTripsCompressedNbt(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("nested").resolve("sub").resolve("persistent_data.dat");
        PersistentData writer = new PersistentData(file);
        writer.getTag().setInteger("cacheSize", 4096);
        writer.getTag().setString("label", "gtqt");

        writer.save();

        assertTrue(Files.exists(file));
        try (InputStream in = Files.newInputStream(file)) {
            NBTTagCompound raw = CompressedStreamTools.readCompressed(in);
            assertEquals(4096, raw.getInteger("cacheSize"));
            assertEquals("gtqt", raw.getString("label"));
        }
        PersistentData reader = new PersistentData(file);
        assertEquals(4096, reader.getTag().getInteger("cacheSize"));
        assertEquals("gtqt", reader.getTag().getString("label"));
    }

    @Test
    void saveOverwritesExistingFileWithUpdatedTag(@TempDir Path tempDir) {
        Path file = tempDir.resolve("overwrite.dat");
        PersistentData first = new PersistentData(file);
        first.getTag().setInteger("version", 1);
        first.save();

        PersistentData second = new PersistentData(file);
        second.getTag().setInteger("version", 2);
        second.getTag().setBoolean("flag", true);
        second.save();

        PersistentData reloaded = new PersistentData(file);
        assertEquals(2, reloaded.getTag().getInteger("version"));
        assertTrue(reloaded.getTag().getBoolean("flag"));
    }

    @Test
    void corruptCompressedFileReturnsEmptyTagWithoutThrowing(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("corrupt.dat");
        Files.write(file, new byte[] { 1, 2, 3, 4, 5 });
        PersistentData data = new PersistentData(file);

        NBTTagCompound tag = data.getTag();

        assertTrue(tag.isEmpty());
        assertSame(tag, data.getTag());
    }

    @Test
    void writeFailsCleanlyWhenTargetPathIsDirectory(@TempDir Path tempDir) throws IOException {
        Path dir = tempDir.resolve("as_directory");
        Files.createDirectory(dir);
        PersistentData data = new PersistentData(dir);
        data.getTag().setInteger("value", 7);

        data.save();

        assertTrue(Files.isDirectory(dir));
    }

    @Test
    void writeFailsCleanlyWhenParentPathIsRegularFile(@TempDir Path tempDir) throws IOException {
        Path blocker = tempDir.resolve("blocker");
        Files.write(blocker, new byte[] { 9 });
        Path child = blocker.resolve("persistent_data.dat");
        PersistentData data = new PersistentData(child);
        data.getTag().setInteger("value", 11);

        data.save();

        assertFalse(Files.exists(child));
        assertTrue(Files.isRegularFile(blocker));
    }

    @Test
    void saveHandlesSingleSegmentRelativePathWithoutNullParentError() throws IOException {
        Path relative = Paths.get("gt-persistent-data-test-" + UUID.randomUUID() + ".dat");
        try {
            PersistentData writer = new PersistentData(relative);
            writer.getTag().setInteger("count", 33);
            writer.save();

            assertTrue(Files.exists(relative));
            assertEquals(33, new PersistentData(relative).getTag().getInteger("count"));
        } finally {
            Files.deleteIfExists(relative);
        }
    }
}
