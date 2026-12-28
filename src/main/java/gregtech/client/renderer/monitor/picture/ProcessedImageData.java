package gregtech.client.renderer.monitor.picture;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.opengl.GL11;

import java.awt.image.BufferedImage;

@SideOnly(Side.CLIENT)
final class ProcessedImageData {

    private final int width;
    private final int height;
    private final int[][] frames;
    final long[] frameEnds;

    ProcessedImageData(BufferedImage image) {
        width = image.getWidth();
        height = image.getHeight();
        frames = new int[][] { image.getRGB(0, 0, width, height, null, 0, width) };
        frameEnds = new long[] { 0 };
    }

    ProcessedImageData(GifDecoder decoder) {
        width = decoder.getFrame(0).getWidth();
        height = decoder.getFrame(0).getHeight();
        frames = new int[decoder.getFrameCount()][];
        frameEnds = new long[frames.length];
        long time = 0;
        for (int i = 0; i < frames.length; i++) {
            frames[i] = decoder.getFrame(i).getRGB(0, 0, width, height, null, 0, width);
            time += Math.max(10, decoder.getDelay(i));
            frameEnds[i] = time;
        }
    }

    boolean isAnimated() {
        return frames.length > 1;
    }

    int uploadFrame(int index) {
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int id = TextureUtil.glGenTextures();
        try {
            TextureUtil.allocateTexture(id, width, height);
            TextureUtil.uploadTexture(id, frames[index], width, height);
            frames[index] = null;
            return id;
        } finally {
            if (frames[index] != null) GlStateManager.deleteTexture(id);
            GlStateManager.bindTexture(previous);
        }
    }
}
