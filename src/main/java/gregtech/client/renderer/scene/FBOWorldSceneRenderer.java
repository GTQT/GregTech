package gregtech.client.renderer.scene;

import gregtech.api.util.GTLog;
import gregtech.api.util.Position;
import gregtech.api.util.PositionedRect;
import gregtech.api.util.Size;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import javax.vecmath.Vector3f;

/**
 * Shared offscreen scene renderer for monitors and structure previews.
 * Owns framebuffer allocation, cached scene rendering, texture presentation and resource cleanup;
 * block geometry caching is provided by {@link VBOWorldSceneRenderer}.
 *
 * <p>Structure preview picking and independently composited overlays belong to
 * {@link StructurePreviewRenderer}. The monitor uses this base renderer directly.
 */
@SideOnly(Side.CLIENT)
public class FBOWorldSceneRenderer extends VBOWorldSceneRenderer {

    private int resolutionWidth = 1080;
    private int resolutionHeight = 1080;
    protected Framebuffer fbo;
    private boolean fboAllocationFailed;

    // Dirty flag: when true, the FBO content needs to be re-rendered
    private boolean fboDirty = true;

    public FBOWorldSceneRenderer(World world, int resolutionWidth, int resolutionHeight) {
        super(world);
        setFBOSize(resolutionWidth, resolutionHeight);
    }

    public FBOWorldSceneRenderer(World world, Framebuffer fbo) {
        super(world);
        this.fbo = fbo;
    }

    public int getResolutionWidth() {
        return resolutionWidth;
    }

    public int getResolutionHeight() {
        return resolutionHeight;
    }

    /**
     * Mark the FBO content as needing re-render. Call this when the camera moves,
     * the layer changes, or the structure switches.
     */
    public void markFBODirty() {
        this.fboDirty = true;
    }

    /**
     * @return true if the FBO needs re-rendering this frame
     */
    public boolean isFBODirty() {
        return fboDirty;
    }

    /***
     * This will modify the size of the FBO. You'd better know what you're doing before you call it.
     */
    public void setFBOSize(int resolutionWidth, int resolutionHeight) {
        this.resolutionWidth = resolutionWidth;
        this.resolutionHeight = resolutionHeight;
        releaseFBO();
        fboAllocationFailed = false;
        this.fboDirty = true;
    }

    public RayTraceResult screenPos2BlockPosFace(int mouseX, int mouseY) {
        if (!ensureFBO()) {
            return null;
        }
        int lastID = bindFBO();
        try {
            return super.screenPos2BlockPosFace(mouseX, mouseY, 0, 0, resolutionWidth, resolutionHeight);
        } finally {
            unbindFBO(lastID);
        }
    }

    public Vector3f blockPos2ScreenPos(BlockPos pos, boolean depth) {
        if (!ensureFBO()) {
            return null;
        }
        int lastID = bindFBO();
        try {
            return super.blockPos2ScreenPos(pos, depth, 0, 0, resolutionWidth, resolutionHeight);
        } finally {
            unbindFBO(lastID);
        }
    }

    @Override
    protected PositionedRect getPositionedRect(int x, int y, int width, int height) {
        return new PositionedRect(new Position(x, y), new Size(width, height));
    }

    /**
     * Renders the scene. If the FBO is dirty, re-renders the full scene into the FBO.
     * Otherwise, just draws the cached FBO texture as a quad (nearly free).
     * Hit test is only performed on dirty frames (when depth buffer is freshly written).
     */
    public void render(float x, float y, float width, float height, float mouseX, float mouseY) {
        if (width <= 0 || height <= 0) return;
        if (!ensureFBO()) {
            super.render(x, y, width, height, (int) mouseX, (int) mouseY);
            return;
        }
        if (fboDirty) {
            // Re-render scene into FBO
            float localMouseX = mouseX - x;
            float localMouseY = mouseY - y;
            int lastID = bindFBO();
            try {
                super.render(0, 0, resolutionWidth, resolutionHeight,
                        (int) (resolutionWidth * localMouseX / width),
                        (int) (resolutionHeight * (1 - localMouseY / height)));
                fboDirty = false;
            } finally {
                unbindFBO(lastID);
            }
        }

        // Draw cached FBO texture as a screen-aligned quad
        drawFBOQuad(x, y, width, height);
    }

    /**
     * Allocate the framebuffer only when the preview is actually rendered or
     * queried. Scene owners may be created before they become visible, so eager
     * allocation here would retain unused textures.
     */
    protected boolean ensureFBO() {
        if (!OpenGlHelper.isFramebufferEnabled()) return false;
        if (fbo != null) {
            return true;
        }
        if (fboAllocationFailed) {
            return false;
        }
        try {
            fbo = new Framebuffer(resolutionWidth, resolutionHeight, true);
            GTLog.logger.debug("[SceneRenderer] allocated FBO {}x{}", resolutionWidth, resolutionHeight);
            return true;
        } catch (Exception e) {
            fboAllocationFailed = true;
            GTLog.logger.error(e);
            return false;
        }
    }

    @Override
    public void render(float x, float y, float width, float height, int mouseX, int mouseY) {
        render(x, y, width, height, (float) mouseX, (float) mouseY);
    }

    @Override
    public WorldSceneRenderer setClipPlanes(double minY, double maxY) {
        markFBODirty();
        return super.setClipPlanes(minY, maxY);
    }

    @Override
    public WorldSceneRenderer disableClipPlanes() {
        markFBODirty();
        return super.disableClipPlanes();
    }

    @Override
    public void setCameraLookAt(Vector3f eyePos, Vector3f lookAt, Vector3f worldUp) {
        super.setCameraLookAt(eyePos, lookAt, worldUp);
        markFBODirty();
    }

    @Override
    public void setCameraLookAt(Vector3f lookAt, double radius, double rotationPitch, double rotationYaw) {
        super.setCameraLookAt(lookAt, radius, rotationPitch, rotationYaw);
        markFBODirty();
    }

    /**
     * Draw the FBO texture as a textured quad covering the specified screen area.
     */
    protected void drawFBOQuad(float x, float y, float width, float height) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, fbo.framebufferTexture);
            GL11.glColor4f(1, 1, 1, 1);

            Tessellator tessellator = Tessellator.getInstance();
            BufferBuilder buffer = tessellator.getBuffer();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            buffer.pos(x + width, y + height, 0).tex(1, 0).endVertex();
            buffer.pos(x + width, y, 0).tex(1, 1).endVertex();
            buffer.pos(x, y, 0).tex(0, 1).endVertex();
            buffer.pos(x, y + height, 0).tex(0, 0).endVertex();
            tessellator.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private int bindFBO() {
        int lastID = GL11.glGetInteger(EXTFramebufferObject.GL_FRAMEBUFFER_BINDING_EXT);
        GL11.glPushAttrib(GL11.GL_VIEWPORT_BIT);
        fbo.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
        fbo.framebufferClear();
        fbo.bindFramebuffer(true);
        return lastID;
    }

    private void unbindFBO(int lastID) {
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, lastID);
        GL11.glPopAttrib();
    }

    public void releaseFBO() {
        if (fbo != null) {
            fbo.deleteFramebuffer();
        }
        fbo = null;
    }

    @Override
    public void dispose() {
        super.dispose();
        releaseFBO();
    }
}
