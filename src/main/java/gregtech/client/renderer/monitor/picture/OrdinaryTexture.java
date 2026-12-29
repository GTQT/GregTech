package gregtech.client.renderer.monitor.picture;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class OrdinaryTexture extends PictureTexture {

    private final int textureID;

    OrdinaryTexture(ProcessedImageData image) {
        textureID = image.uploadFrame(0);
    }

    @Override
    int getTextureID() {
        return textureID;
    }
}
