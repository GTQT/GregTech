package gregtech.client.renderer.monitor;

import gregtech.api.util.TextFormattingUtil;
import gregtech.common.items.behaviors.monitorplugin.MonitorView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

@SideOnly(Side.CLIENT)
public final class MonitorViewRenderer {

    private static final int WHITE = 0xF1F9FF;
    private static final int MUTED = 0xA6BCC9;
    private static final int GREEN = 0x67E7B4;
    private static final int BLUE = 0x5CB8F4;
    private static final int AMBER = 0xFFC666;
    private static final int INNER_WIDTH = MonitorView.WIDTH - 16;

    private MonitorViewRenderer() {}

    public static void draw(MonitorView view, @Nullable double[] hit) {
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        boolean textured = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        boolean lit = GL11.glIsEnabled(GL11.GL_LIGHTING);
        GlStateManager.pushMatrix();
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT |
                GL11.GL_POLYGON_BIT);
        try {
            GlStateManager.disableLighting();
            GlStateManager.enableTexture2D();
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            double pixel = 1.0 / MonitorView.WIDTH;
            GlStateManager.translate(-0.5, -MonitorView.HEIGHT * pixel / 2, 0.01);
            GlStateManager.scale(pixel, pixel, 1);
            drawPanel(Minecraft.getMinecraft().fontRenderer, view, hit != null && view.overButton(hit[0], hit[1]));
        } finally {
            GL11.glPopAttrib();
            GlStateManager.resetColor();
            GlStateManager.popMatrix();
            if (!alpha) GlStateManager.disableAlpha();
            if (lit) GlStateManager.enableLighting();
            if (!textured) GlStateManager.disableTexture2D();
            GlStateManager.bindTexture(texture);
            GlStateManager.setActiveTexture(unit);
        }
    }

    private static void drawPanel(FontRenderer font, MonitorView view, boolean hovered) {
        rect(0, 0, MonitorView.WIDTH, MonitorView.HEIGHT, 0x0F1C28);
        rect(0, 0, MonitorView.WIDTH, 2, view.available() ? BLUE : AMBER);
        if (!view.available()) {
            centered(font, I18n.format("monitor.gui.target.unavailable"), MonitorView.HEIGHT / 2, AMBER);
            return;
        }
        font.drawString(font.trimStringToWidth(I18n.format(view.title), INNER_WIDTH), 8, 8, WHITE);
        int status = view.active() ? GREEN : MUTED;
        rect(8, 22, 5, 5, status);
        font.drawString(I18n.format(view.active() ? "monitor.gui.target.active" : "monitor.gui.target.idle"),
                17, 21, status);
        meter(font, 36, "monitor.gui.target.progress", view.progress, view.maxProgress, BLUE);
        meter(font, 57, "monitor.gui.target.energy", view.energy, view.capacity, AMBER);
        if (view.controllable()) {
            int color = view.enabled() ? GREEN : AMBER;
            rect(MonitorView.BUTTON_X, MonitorView.BUTTON_Y, MonitorView.BUTTON_WIDTH, MonitorView.BUTTON_HEIGHT,
                    hovered ? color : 0x253C50);
            String label = I18n.format(view.enabled() ? "monitor.gui.target.enabled" : "monitor.gui.target.disabled");
            centered(font, label, MonitorView.BUTTON_Y + MonitorView.BUTTON_HEIGHT / 2, hovered ? 0x0F1C28 : color);
        }
    }

    private static void centered(FontRenderer font, String text, int y, int color) {
        String label = font.trimStringToWidth(text, INNER_WIDTH - 4);
        font.drawString(label, (MonitorView.WIDTH - font.getStringWidth(label)) / 2, y - font.FONT_HEIGHT / 2, color);
    }

    private static void meter(FontRenderer font, int y, String key, long value, long max, int color) {
        String amount = max <= 0 ? "-" : TextFormattingUtil.formatLongToCompactString(value, 4) + " / " +
                TextFormattingUtil.formatLongToCompactString(max, 4);
        int x = MonitorView.WIDTH - 8 - font.getStringWidth(amount);
        font.drawString(font.trimStringToWidth(I18n.format(key), Math.max(0, x - 12)), 8, y, MUTED);
        font.drawString(amount, x, y, WHITE);
        rect(8, y + 11, INNER_WIDTH, 4, 0x253C50);
        if (max > 0 && value > 0) {
            int length = (int) Math.ceil(INNER_WIDTH * Math.min(1, (double) value / max));
            rect(8, y + 11, length, 4, color);
        }
    }

    private static void rect(int x, int y, int width, int height, int color) {
        GlStateManager.disableTexture2D();
        GlStateManager.color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, 1);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        buffer.pos(x, y, 0).endVertex();
        buffer.pos(x + width, y, 0).endVertex();
        buffer.pos(x + width, y + height, 0).endVertex();
        buffer.pos(x, y + height, 0).endVertex();
        tessellator.draw();
        GlStateManager.enableTexture2D();
    }
}
