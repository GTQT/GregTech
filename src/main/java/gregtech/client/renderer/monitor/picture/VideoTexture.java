package gregtech.client.renderer.monitor.picture;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class VideoTexture extends PictureTexture {

    @Override
    int getTextureID() {
        // The monitor has no video decoder. Never bind the default GL texture for a video.
        return -1;
    }
}
