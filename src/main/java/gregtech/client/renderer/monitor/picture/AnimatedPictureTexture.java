package gregtech.client.renderer.monitor.picture;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
final class AnimatedPictureTexture extends PictureTexture {

    private final int[] textureIDs;
    private final long[] frameEnds;
    private int uploaded;
    private ProcessedImageData imageData;

    AnimatedPictureTexture(ProcessedImageData image) {
        imageData = image;
        frameEnds = image.frameEnds;
        textureIDs = new int[frameEnds.length];
        tick();
    }

    @Override
    void tick() {
        if (imageData == null) return;
        long start = System.nanoTime();
        do {
            textureIDs[uploaded] = imageData.uploadFrame(uploaded);
            if (++uploaded == textureIDs.length) {
                imageData = null;
                return;
            }
        } while (System.nanoTime() - start < 10_000_000L);
    }

    @Override
    int getTextureID() {
        long time = System.currentTimeMillis() % frameEnds[frameEnds.length - 1];
        for (int i = 0; i < uploaded; i++) {
            if (time < frameEnds[i]) return textureIDs[i];
        }
        return textureIDs[uploaded - 1];
    }

    @Override
    void release() {
        for (int i = 0; i < uploaded; i++) GlStateManager.deleteTexture(textureIDs[i]);
        imageData = null;
    }
}
