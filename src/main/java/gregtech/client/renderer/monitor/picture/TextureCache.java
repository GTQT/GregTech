package gregtech.client.renderer.monitor.picture;

import gregtech.api.util.GTLog;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

@SideOnly(Side.CLIENT)
final class TextureCache {

    static final TextureCache INSTANCE = new TextureCache();

    private final Path directory = Minecraft.getMinecraft().gameDir.toPath().resolve("opframe_cache");
    private final Path index = directory.resolve("index");
    private final Map<String, CacheEntry> entries = new HashMap<>();

    private TextureCache() {
        if (!Files.isRegularFile(index)) return;
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(index)))) {
            int length = in.readInt();
            for (int i = 0; i < length; i++) {
                String url = in.readUTF();
                CacheEntry entry = new CacheEntry(file(url), in.readUTF(), in.readLong(), in.readLong());
                entries.put(url, entry);
            }
        } catch (IOException e) {
            entries.clear();
            GTLog.logger.error("Failed to load monitor image cache index", e);
        }
    }

    synchronized CacheEntry getEntry(String url) {
        CacheEntry entry = entries.get(url);
        return entry != null && Files.isRegularFile(entry.file) ? entry : null;
    }

    synchronized void save(String url, String etag, long time, long expiry, byte[] bytes) {
        CacheEntry entry = new CacheEntry(file(url), etag == null ? "" : etag, time, expiry);
        try {
            Files.createDirectories(directory);
            Files.write(entry.file, bytes);
            entries.put(url, entry);
            try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(index)))) {
                out.writeInt(entries.size());
                for (Map.Entry<String, CacheEntry> record : entries.entrySet()) {
                    CacheEntry item = record.getValue();
                    out.writeUTF(record.getKey());
                    out.writeUTF(item.etag);
                    out.writeLong(item.time);
                    out.writeLong(item.expiry);
                }
            }
        } catch (IOException e) {
            GTLog.logger.error("Failed to save monitor image cache entry {}", entry.file, e);
        }
    }

    private Path file(String url) {
        byte[] bytes = url.getBytes(StandardCharsets.UTF_8);
        String name = Base64.getEncoder().encodeToString(bytes);
        if (name.length() > 255 || name.indexOf('/') >= 0) name = UUID.nameUUIDFromBytes(bytes).toString();
        return directory.resolve(name);
    }

    static final class CacheEntry {

        final Path file;
        final String etag;
        final long time;
        final long expiry;

        CacheEntry(Path file, String etag, long time, long expiry) {
            this.file = file;
            this.etag = etag;
            this.time = time;
            this.expiry = expiry;
        }
    }
}
