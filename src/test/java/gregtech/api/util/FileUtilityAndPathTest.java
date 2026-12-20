package gregtech.api.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileUtilityAndPathTest {

    @Test
    void filePathHelperConvertsSeparatorsAndTrimsNamesSafely() {
        assertEquals("a/b/c.json", FilePathHelper.nativeSepToSlash("a\\b\\c.json", '\\'));
        assertEquals("a\\b\\c.json", FilePathHelper.slashToNativeSep("a/b/c.json", '\\'));
        assertEquals("a/b", FileUtility.nativeSepToSlash("a" + File.separator + "b"));
        assertEquals("a" + File.separator + "b", FileUtility.slashToNativeSep("a/b"));
        assertEquals("Iron ore", FilePathHelper.trimFileName("veins/iron_ore.json", '\\'));
        assertEquals("My vein", FilePathHelper.trimFileName("dir\\sub\\my_vein.v2.json", '\\'));
        assertEquals("Plain", FilePathHelper.trimFileName("plain", '/'));
        assertEquals("", FilePathHelper.trimFileName("", '/'));
        assertEquals("", FilePathHelper.trimFileName(null, '/'));
        assertEquals("", FilePathHelper.trimFileName(".json", '/'));
        assertEquals("", FilePathHelper.trimFileName("/", '/'));
        assertEquals("", FilePathHelper.trimFileName("folder/sub/", '/'));
        assertEquals("Iron vein", FileUtility.trimFileName("a/iron_vein.json"));
    }

    @Test
    void readAndWriteInputStreamRoundTripUtf8() throws IOException {
        String text = "hello-\u03b1\u03b2\u03b3-\u4e2d\u6587";
        try (InputStream in = FileUtility.writeInputStream(text)) {
            assertEquals(text, FileUtility.readInputStream(in));
        }
        assertEquals("ok", FileUtility.readInputStream(new ByteArrayInputStream("ok".getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void saveAndLoadJsonRoundTripCreatesParentDirectories(@TempDir Path tempDir) {
        JsonObject obj = new JsonObject();
        obj.addProperty("name", "copper");
        obj.addProperty("count", 42);
        File target = tempDir.resolve("nested/dir/sample.json").toFile();
        assertTrue(FileUtility.saveJson(target, obj));
        JsonElement loaded = FileUtility.loadJson(target);
        assertNotNull(loaded);
        assertEquals("copper", loaded.getAsJsonObject().get("name").getAsString());
        assertEquals(42, loaded.getAsJsonObject().get("count").getAsInt());
        JsonObject extracted = FileUtility.tryExtractFromFile(target.toPath());
        assertNotNull(extracted);
        assertEquals("copper", extracted.get("name").getAsString());
    }

    @Test
    void loadAndExtractReturnNullForMissingOrInvalidJson(@TempDir Path tempDir) throws IOException {
        File missing = tempDir.resolve("missing.json").toFile();
        assertNull(FileUtility.loadJson(missing));
        assertNull(FileUtility.tryExtractFromFile(missing.toPath()));
        File bad = tempDir.resolve("bad.json").toFile();
        Files.write(bad.toPath(), "{not-json".getBytes(StandardCharsets.UTF_8));
        assertNull(FileUtility.loadJson(bad));
        assertNull(FileUtility.tryExtractFromFile(bad.toPath()));
        File blocker = tempDir.resolve("file_not_dir").toFile();
        Files.write(blocker.toPath(), new byte[] { 1 });
        assertFalse(FileUtility.saveJson(new File(blocker, "child.json"), new JsonObject()));
    }
}
