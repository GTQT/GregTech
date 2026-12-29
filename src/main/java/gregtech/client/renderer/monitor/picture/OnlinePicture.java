package gregtech.client.renderer.monitor.picture;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class OnlinePicture {

    private String url = "";
    private DownloadThread download;
    private PictureTexture texture;
    private boolean failed;

    public void render(String requestedUrl, float rotation, float scaleX, float scaleY, boolean flippedX,
                       boolean flippedY) {
        if (!url.equals(requestedUrl)) {
            close();
            if (requestedUrl != null) url = requestedUrl;
        }
        if (url.isEmpty() || failed) return;
        if (texture == null) {
            if (download == null) {
                download = DownloadThread.tryStart(url);
                return;
            }
            if (download.isAlive()) return;
            texture = download.createTexture();
            download = null;
            if (texture == null) {
                failed = true;
                return;
            }
        }
        texture.render(rotation, scaleX, scaleY, flippedX, flippedY);
    }

    public void tick() {
        if (texture != null) texture.tick();
    }

    public void close() {
        if (download != null) download.interrupt();
        download = null;
        if (texture != null) texture.release();
        texture = null;
        url = "";
        failed = false;
    }
}
