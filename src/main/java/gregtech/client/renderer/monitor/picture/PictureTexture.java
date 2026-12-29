package gregtech.client.renderer.monitor.picture;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
abstract class PictureTexture {

    final void render(float rotation, float scaleX, float scaleY, boolean flippedX, boolean flippedY) {
        int id = getTextureID();
        if (id <= 0) return;
        GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
            GL11.glRotatef(rotation, 0, 0, 1);
            GL11.glScalef(scaleX, scaleY, 1);
            float u = flippedY ? 1 : 0;
            float v = flippedX ? 1 : 0;
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(u, v);
            GL11.glVertex3f(-0.5f, -0.5f, 0.01f);
            GL11.glTexCoord2f(u, 1 - v);
            GL11.glVertex3f(-0.5f, 0.5f, 0.01f);
            GL11.glTexCoord2f(1 - u, 1 - v);
            GL11.glVertex3f(0.5f, 0.5f, 0.01f);
            GL11.glTexCoord2f(1 - u, v);
            GL11.glVertex3f(0.5f, -0.5f, 0.01f);
            GL11.glEnd();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    void tick() {}

    abstract int getTextureID();

    void release() {
        int id = getTextureID();
        if (id > 0) GlStateManager.deleteTexture(id);
    }
}
