package gregtech.client.renderer.texture.custom;

import gregtech.client.renderer.texture.Textures;
import gregtech.client.texture.IconRegistrar;
import gregtech.common.metatileentities.MetaTileEntityClipboard;
import gregtech.common.mui.clipboard.ClipboardData;
import gregtech.common.mui.clipboard.ClipboardLayout;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import codechicken.lib.vec.Rotation;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

public class ClipboardRenderer implements IconRegistrar {

    private static final Cuboid6 pageBox = new Cuboid6(ClipboardLayout.LEFT, ClipboardLayout.BOTTOM, 0.25 / 16,
            1 - ClipboardLayout.LEFT, ClipboardLayout.TOP, ClipboardLayout.DEPTH);
    private static final Cuboid6 boardBox = new Cuboid6(2.75 / 16.0, 0 / 16.0, 0 / 16.0, 13.25 / 16.0, 15.25 / 16.0,
            0.25 / 16.0);
    private static final Cuboid6 clipBox = new Cuboid6(5.75 / 16.0, 14.75 / 16.0, 0.25 / 16.0, 10.25 / 16.0,
            15.5 / 16.0, 0.4 / 16.0);
    private static final Cuboid6 graspBox = new Cuboid6(7 / 16.0, 15.25 / 16.0, 0.1 / 16.0, 9 / 16.0, 16 / 16.0,
            0.35 / 16.0);

    private static final List<EnumFacing> rotations = Arrays.asList(EnumFacing.NORTH, EnumFacing.WEST, EnumFacing.SOUTH,
            EnumFacing.EAST);

    @SideOnly(Side.CLIENT)
    private static HashMap<Cuboid6, TextureAtlasSprite> boxTextureMap;

    @SideOnly(Side.CLIENT)
    private TextureAtlasSprite particleTexture;

    public ClipboardRenderer() {
        Textures.iconRegisters.add(this);
    }

    @SideOnly(Side.CLIENT)
    public static void renderBoard(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline,
                                   EnumFacing rotation, MetaTileEntityClipboard clipboard, float partialTicks) {
        translation.translate(0.5, 0.5, 0.5);
        translation.rotate(Math.toRadians(90.0 * rotations.indexOf(rotation)), Rotation.axes[1]);
        translation.translate(-0.5, -0.5, -0.5);
        World world = clipboard.getWorld();
        if (world != null) renderState.setBrightness(world, clipboard.getPos());
        // Render Clipboard
        for (EnumFacing renderSide : EnumFacing.VALUES) {
            boxTextureMap.forEach((box, sprite) -> Textures.renderFace(renderState, translation, pipeline, renderSide,
                    box, sprite, null));
        }
    }

    @SideOnly(Side.CLIENT)
    public static void renderPage(double x, double y, double z, EnumFacing rotation,
                                  MetaTileEntityClipboard clipboard) {
        ClipboardData.Page page = clipboard.getRenderedPage();
        World world = clipboard.getWorld();
        int light = world == null ? 0xF000F0 : world.getCombinedLight(clipboard.getPos(), 0);
        float lx = OpenGlHelper.lastBrightnessX, ly = OpenGlHelper.lastBrightnessY;
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        boolean textured = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean lit = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        GlStateManager.pushMatrix();
        GL11.glPushAttrib(GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        try {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 65535, light >>> 16);
            GlStateManager.disableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.enableAlpha();
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            GlStateManager.rotate(90f * rotations.indexOf(rotation), 0, 1, 0);
            GlStateManager.translate(ClipboardLayout.LEFT - 0.5, ClipboardLayout.TOP - 0.5,
                    ClipboardLayout.DEPTH + 1.0 / 256 - 0.5);
            GlStateManager.scale(ClipboardLayout.PIXEL_X, -ClipboardLayout.PIXEL_Y, 1);
            PageArt.draw(page);
        } finally {
            GL11.glPopAttrib();
            GlStateManager.resetColor();
            GlStateManager.popMatrix();
            if (!alpha) GlStateManager.disableAlpha();
            if (lit) GlStateManager.enableLighting();
            if (!textured) GlStateManager.disableTexture2D();
            GlStateManager.bindTexture(texture);
            GlStateManager.setActiveTexture(active);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lx, ly);
        }
    }

    @SideOnly(Side.CLIENT)
    private static final class PageArt {

        private static final ResourceLocation PAPER = texture("base/clipboard_paper_background");
        private static final ResourceLocation BUTTON = texture("widget/clipboard_button");
        private static final ResourceLocation LINE = texture("widget/clipboard_text_box");
        private static final ResourceLocation LEFT = texture("widget/left");
        private static final ResourceLocation RIGHT = texture("widget/right");
        private static final int INK = 0x1E1E1E;

        private static ResourceLocation texture(String path) {
            return new ResourceLocation("gregtech", "textures/gui/" + path + ".png");
        }

        private static void draw(ClipboardData.Page page) {
            Minecraft mc = Minecraft.getMinecraft();
            FontRenderer font = mc.fontRenderer;
            GlStateManager.color(1, 1, 1, 1);
            image(PAPER, 0, 0, ClipboardLayout.WIDTH, ClipboardLayout.HEIGHT);
            image(LINE, ClipboardLayout.TITLE_X, ClipboardLayout.TITLE_Y, ClipboardLayout.TITLE_WIDTH,
                    ClipboardLayout.TITLE_HEIGHT);
            for (int i = 0; i < ClipboardLayout.ROWS; i++) {
                image(LINE, ClipboardLayout.TASK_X, ClipboardLayout.taskY(i), ClipboardLayout.TASK_WIDTH,
                        ClipboardLayout.TASK_HEIGHT);
            }
            int size = ClipboardLayout.CHECK_SIZE;
            mc.renderEngine.bindTexture(BUTTON);
            for (int i = 0; i < ClipboardLayout.ROWS; i++) {
                Gui.drawModalRectWithCustomSizedTexture(ClipboardLayout.CHECK_X, ClipboardLayout.checkY(i),
                        0, size * page.button(i), size, size, size, 4 * size);
            }
            int arrow = ClipboardLayout.ARROW_SIZE;
            image(LEFT, ClipboardLayout.PREV_X, ClipboardLayout.ARROW_Y, arrow, arrow);
            image(RIGHT, ClipboardLayout.NEXT_X, ClipboardLayout.ARROW_Y, arrow, arrow);
            font.drawString(font.trimStringToWidth(page.title(), ClipboardLayout.TITLE_WIDTH - 4),
                    ClipboardLayout.TITLE_X + 2, ClipboardLayout.TITLE_Y + 2, INK);
            for (int i = 0; i < ClipboardLayout.ROWS; i++) {
                font.drawString(font.trimStringToWidth(page.task(i), ClipboardLayout.TASK_WIDTH - 4),
                        ClipboardLayout.TASK_X + 2, ClipboardLayout.taskY(i) + 2, INK);
            }
            String number = (page.index() + 1) + " / " + ClipboardData.MAX_PAGES;
            font.drawString(number, (ClipboardLayout.WIDTH - font.getStringWidth(number)) / 2f,
                    ClipboardLayout.ARROW_Y + (arrow - font.FONT_HEIGHT) / 2f, INK, false);
        }

        private static void image(ResourceLocation texture, int x, int y, int width, int height) {
            Minecraft.getMinecraft().renderEngine.bindTexture(texture);
            Gui.drawModalRectWithCustomSizedTexture(x, y, 0, 0, width, height, width, height);
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(@NotNull TextureMap textureMap) {
        boxTextureMap = new HashMap<>();
        particleTexture = textureMap.registerSprite(new ResourceLocation("gregtech:blocks/clipboard/wood"));
        boxTextureMap.put(boardBox, particleTexture);
        TextureAtlasSprite clip = textureMap.registerSprite(new ResourceLocation("gregtech:blocks/clipboard/clip"));
        boxTextureMap.put(clipBox, clip);
        boxTextureMap.put(graspBox, clip);
        boxTextureMap.put(pageBox, textureMap.registerSprite(new ResourceLocation("gregtech:blocks/clipboard/page")));
    }

    @SideOnly(Side.CLIENT)
    public TextureAtlasSprite getParticleTexture() {
        return particleTexture;
    }
}
