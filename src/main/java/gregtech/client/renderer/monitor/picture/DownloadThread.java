package gregtech.client.renderer.monitor.picture;

import gregtech.api.util.GTLog;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

@SideOnly(Side.CLIENT)
final class DownloadThread extends Thread {

    private static final int MAXIMUM_ACTIVE_DOWNLOADS = 5;
    private static final int MAX_BYTES = 32 * 1024 * 1024;
    private static final Set<String> ACTIVE = new HashSet<>();

    private final String url;
    private ProcessedImageData image;
    private boolean video;

    private DownloadThread(String url) {
        super("GregTech monitor picture");
        this.url = url;
        setDaemon(true);
    }

    @Nullable
    static DownloadThread tryStart(String url) {
        synchronized (ACTIVE) {
            if (ACTIVE.size() >= MAXIMUM_ACTIVE_DOWNLOADS || !ACTIVE.add(url)) return null;
        }
        DownloadThread download = new DownloadThread(url);
        download.start();
        return download;
    }

    @Override
    public void run() {
        try {
            load();
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            if (!isInterrupted()) GTLog.logger.error("Failed to load monitor picture", e);
        } finally {
            synchronized (ACTIVE) {
                ACTIVE.remove(url);
            }
        }
    }

    private void load() throws IOException {
        URL address = new URL(url);
        String protocol = address.getProtocol();
        if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol)) {
            throw new IOException("Monitor pictures require HTTP or HTTPS");
        }
        TextureCache.CacheEntry cached = TextureCache.INSTANCE.getEntry(url);
        HttpURLConnection connection = (HttpURLConnection) address.openConnection();
        try {
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("User-Agent", "GregTech Monitor");
            if (cached != null) {
                if (!cached.etag.isEmpty()) connection.setRequestProperty("If-None-Match", cached.etag);
                else if (cached.time > 0) connection.setIfModifiedSince(cached.time);
            }
            int status = connection.getResponseCode();
            if (isInterrupted()) return;
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED && cached != null) {
                try (InputStream input = Files.newInputStream(cached.file)) {
                    image = ImageUtils.decode(readBytes(input));
                }
                return;
            }
            if (status != HttpURLConnection.HTTP_OK) throw new IOException("Monitor image HTTP status " + status);
            String type = connection.getContentType();
            if (type != null && type.toLowerCase(Locale.ROOT).startsWith("video/")) {
                video = true;
                return;
            }
            byte[] bytes;
            try (InputStream input = connection.getInputStream()) {
                bytes = readBytes(input);
            }
            image = ImageUtils.decode(bytes);
            if (!isInterrupted()) {
                TextureCache.INSTANCE.save(url, connection.getHeaderField("ETag"), connection.getLastModified(),
                        connection.getExpiration(), bytes);
            }
        } finally {
            connection.disconnect();
        }
    }

    private byte[] readBytes(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (isInterrupted()) throw new IOException("Monitor picture download cancelled");
            if (output.size() + count > MAX_BYTES) throw new IOException("Monitor picture is too large");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    @Nullable
    PictureTexture createTexture() {
        if (video) return new VideoTexture();
        if (image == null) return null;
        return image.isAnimated() ? new AnimatedPictureTexture(image) : new OrdinaryTexture(image);
    }
}
