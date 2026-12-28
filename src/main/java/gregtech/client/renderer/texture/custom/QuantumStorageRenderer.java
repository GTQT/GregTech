package gregtech.client.renderer.texture.custom;

import gregtech.api.metatileentity.ITieredMetaTileEntity;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleSidedCubeRenderer.RenderSide;
import gregtech.client.texture.IconRegistrar;
import gregtech.client.utils.RenderUtil;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.opengl.GL11;

import java.util.EnumMap;
import java.util.List;

public class QuantumStorageRenderer implements IconRegistrar {

    private static final Cuboid6 glassBox = new Cuboid6(1 / 16.0, 1 / 16.0, 1 / 16.0, 15 / 16.0, 15 / 16.0, 15 / 16.0);

    private static final EnumMap<EnumFacing, Cuboid6> boxFacingMap = new EnumMap<>(EnumFacing.class);

    @SideOnly(Side.CLIENT)
    private TextureAtlasSprite glassTexture;

    static {
        boxFacingMap.put(EnumFacing.UP, new Cuboid6(0 / 16.0, 14 / 16.0, 0 / 16.0, 16 / 16.0, 16 / 16.0, 16 / 16.0));
        boxFacingMap.put(EnumFacing.DOWN, new Cuboid6(0 / 16.0, 0 / 16.0, 0 / 16.0, 16 / 16.0, 2 / 16.0, 16 / 16.0));
        boxFacingMap.put(EnumFacing.WEST, new Cuboid6(0 / 16.0, 0 / 16.0, 0 / 16.0, 2 / 16.0, 16 / 16.0, 16 / 16.0));
        boxFacingMap.put(EnumFacing.EAST, new Cuboid6(14 / 16.0, 0 / 16.0, 0 / 16.0, 16 / 16.0, 16 / 16.0, 16 / 16.0));
        boxFacingMap.put(EnumFacing.SOUTH, new Cuboid6(0 / 16.0, 0 / 16.0, 14 / 16.0, 16 / 16.0, 16 / 16.0, 16 / 16.0));
        boxFacingMap.put(EnumFacing.NORTH, new Cuboid6(0 / 16.0, 0 / 16.0, 0 / 16.0, 16 / 16.0, 16 / 16.0, 2 / 16.0));
    }

    public QuantumStorageRenderer() {
        Textures.iconRegisters.add(this);
    }

    @Override
    public void registerIcons(@NotNull TextureMap textureMap) {
        this.glassTexture = textureMap
                .registerSprite(new ResourceLocation("gregtech:blocks/overlay/machine/overlay_screen_glass"));
    }

    public <T extends MetaTileEntityQuantumStorage<?> & ITieredMetaTileEntity> void renderMachine(CCRenderState renderState,
                                                                                                  Matrix4 translation,
                                                                                                  IVertexOperation[] pipeline,
                                                                                                  T mte) {
        EnumFacing frontFacing = mte.getFrontFacing();
        int tier = mte.getTier();
        Textures.renderFace(renderState, translation, pipeline, frontFacing, glassBox, glassTexture,
                BlockRenderLayer.CUTOUT_MIPPED);

        TextureAtlasSprite hullTexture = Textures.VOLTAGE_CASINGS[tier]
                .getSpriteOnSide(RenderSide.bySide(EnumFacing.NORTH));

        if (mte.isConnected()) {
            hullTexture = Textures.QUANTUM_CASING.getParticleSprite();
        }

        for (var facing : boxFacingMap.keySet()) {
            // do not render the box at the front face when "facing" is "frontFacing"
            if (facing == frontFacing) continue;

            // render when the box face matches facing
            Textures.renderFace(renderState, translation, pipeline, facing, boxFacingMap.get(facing),
                    hullTexture, BlockRenderLayer.CUTOUT_MIPPED);

            // render when the box face is opposite of facing
            Textures.renderFace(renderState, translation, pipeline, facing.getOpposite(), boxFacingMap.get(facing),
                    hullTexture, BlockRenderLayer.CUTOUT_MIPPED);
        }

        // render the sides of the box that face the front face
        if (frontFacing.getAxis() == EnumFacing.Axis.Y) return;
        Textures.renderFace(renderState, translation, pipeline, frontFacing, boxFacingMap.get(EnumFacing.DOWN),
                hullTexture, BlockRenderLayer.CUTOUT_MIPPED);
        Textures.renderFace(renderState, translation, pipeline, frontFacing, boxFacingMap.get(EnumFacing.UP),
                hullTexture, BlockRenderLayer.CUTOUT_MIPPED);

        EnumFacing facing = frontFacing.rotateYCCW();
        Textures.renderFace(renderState, translation, pipeline, frontFacing, boxFacingMap.get(facing),
                hullTexture, BlockRenderLayer.CUTOUT_MIPPED);
        Textures.renderFace(renderState, translation, pipeline, frontFacing, boxFacingMap.get(facing.getOpposite()),
                hullTexture, BlockRenderLayer.CUTOUT_MIPPED);
    }

    @SideOnly(Side.CLIENT)
    public static void renderChestStack(double x, double y, double z, MetaTileEntityQuantumChest machine,
                                        ItemStack stack, long count, float partialTicks) {
        if (!ConfigHolder.client.enableFancyChestRender || stack.isEmpty() || count == 0 || !canRender(x, y, z, 64))
            return;

        try (StorageRenderState ignored = new StorageRenderState()) {
            if (canRender(x, y, z, 8 * MathHelper.clamp(
                    (double) Minecraft.getMinecraft().gameSettings.renderDistanceChunks / 8, 1.0, 2.5))) {
                World world = machine.getWorld();
                setLightingCorrectly(world, machine.getPos());
                RenderItem itemRenderer = Minecraft.getMinecraft().getRenderItem();
                float tick = world.getTotalWorldTime() + partialTicks;
                GlStateManager.pushMatrix();
                try {
                    GlStateManager.translate(x, y, z);
                    GlStateManager.translate(0.5D, 0.5D, 0.5D);
                    GlStateManager.rotate(tick * (float) Math.PI * 2 / 40, 0, 1, 0);
                    GlStateManager.scale(0.6f, 0.6f, 0.6f);
                    itemRenderer.renderItem(stack, ItemCameraTransforms.TransformType.FIXED);
                } finally {
                    GlStateManager.popMatrix();
                }
            }
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            drawSingleAmount(x, y, z, count, machine.getFrontFacing());
        }
    }

    public static void renderTankFluid(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline,
                                       FluidTank tank, IBlockAccess world, BlockPos pos, EnumFacing frontFacing) {
        FluidStack stack = tank.getFluid();
        if (stack == null || stack.amount == 0 || !ConfigHolder.client.enableFancyChestRender) {
            return;
        }

        Fluid fluid = stack.getFluid();
        if (fluid == null) {
            return;
        }

        if (world != null) {
            renderState.setBrightness(world, pos);
        }

        Cuboid6 partialFluidBox = new Cuboid6(1.0625 / 16.0, 2.0625 / 16.0, 1.0625 / 16.0, 14.9375 / 16.0,
                14.9375 / 16.0, 14.9375 / 16.0);

        double fillFraction = (double) stack.amount / tank.getCapacity();
        boolean gas = fluid.isGaseous(stack);
        if (gas) {
            partialFluidBox.min.y = Math.max(13.9375 - (11.875 * fillFraction), 2.0) / 16.0;
        } else {
            partialFluidBox.max.y = Math.min((11.875 * fillFraction) + 2.0625, 14.0) / 16.0;
        }

        renderState.setFluidColour(stack);
        ResourceLocation fluidStill = fluid.getStill(stack);
        TextureAtlasSprite fluidStillSprite = Minecraft.getMinecraft().getTextureMapBlocks()
                .getAtlasSprite(fluidStill.toString());

        Textures.renderFace(renderState, translation, pipeline, frontFacing, partialFluidBox, fluidStillSprite,
                BlockRenderLayer.CUTOUT_MIPPED);

        Textures.renderFace(renderState, translation, pipeline, gas ? EnumFacing.DOWN : EnumFacing.UP, partialFluidBox,
                fluidStillSprite,
                BlockRenderLayer.CUTOUT_MIPPED);

        GlStateManager.resetColor();

        renderState.reset();
    }

    /**
     * Takes in the difference in x, y, and z from the camera to the rendering TE and
     * calculates the squared distance and checks if it's within the range squared
     * 
     * @param x     the difference in x from entity to this rendering TE
     * @param y     the difference in y from entity to this rendering TE
     * @param z     the difference in z from entity to this rendering TE
     * @param range distance needed to be rendered
     * @return true if the camera is within the given range, otherwise false
     */
    public static boolean canRender(double x, double y, double z, double range) {
        double distance = (x * x) + (y * y) + (z * z);
        return distance < range * range;
    }

    @SideOnly(Side.CLIENT)
    public static void renderTankAmount(double x, double y, double z, EnumFacing frontFacing, long amount) {
        if (!ConfigHolder.client.enableFancyChestRender || !canRender(x, y, z, 64)) return;

        try (StorageRenderState ignored = new StorageRenderState()) {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            drawSingleAmount(x, y, z, amount, frontFacing);
        }
    }

    @SideOnly(Side.CLIENT)
    public static void renderAmountText(double x, double y, double z, long amount, EnumFacing frontFacing) {
        if (!ConfigHolder.client.enableFancyChestRender || !canRender(x, y, z, 64)) return;

        try (StorageRenderState ignored = new StorageRenderState()) {
            drawSingleAmount(x, y, z, amount, frontFacing);
        }
    }

    @SideOnly(Side.CLIENT)
    private static void drawSingleAmount(double x, double y, double z, long amount, EnumFacing frontFacing) {
        moveToDisplay(x, y, z, frontFacing);
        GlStateManager.scale(1f / 64, 1f / 64, 0);
        GlStateManager.translate(-32, -32, 0);
        drawAmount(amount, 0, 24, 64, 28);
    }

    @SideOnly(Side.CLIENT)
    private static void moveToDisplay(double x, double y, double z, EnumFacing frontFacing) {
        GlStateManager.translate(x, y, z);
        GlStateManager.translate(-frontFacing.getXOffset() / 16f, -frontFacing.getYOffset() / 16f,
                -frontFacing.getZOffset() / 16f);
        RenderUtil.moveToFace(0, 0, 0, frontFacing);
        RenderUtil.rotateToFace(frontFacing, frontFacing.getAxis() == EnumFacing.Axis.Y ? EnumFacing.SOUTH : null);
    }

    @SideOnly(Side.CLIENT)
    private static void drawAmount(long amount, int x, int y, int width, int height) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        String text = TextFormattingUtil.formatLongToCompactString(amount, 4);
        List<String> lines = font.listFormattedStringToWidth(text, 32);
        float top = y + (height - lines.size() * font.FONT_HEIGHT) / 2f;
        GlStateManager.disableLighting();
        for (String line : lines) {
            font.drawString(line, x + (width - font.getStringWidth(line)) / 2f, top, 0xFFFFFF, false);
            top += font.FONT_HEIGHT;
        }
    }

    @SideOnly(Side.CLIENT)
    private static final class StorageRenderState implements AutoCloseable {

        private final float brightnessX = OpenGlHelper.lastBrightnessX;
        private final float brightnessY = OpenGlHelper.lastBrightnessY;
        private final boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);

        private StorageRenderState() {
            GlStateManager.pushMatrix();
            GL11.glPushAttrib(GL11.GL_CURRENT_BIT);
        }

        @Override
        public void close() {
            GL11.glPopAttrib();
            GlStateManager.resetColor();
            GlStateManager.popMatrix();
            if (lighting) GlStateManager.enableLighting();
            else GlStateManager.disableLighting();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, brightnessX, brightnessY);
        }
    }

    public static void setLightingCorrectly(IBlockAccess world, BlockPos pos) {
        // Evil bit hackery from net.minecraft.client.renderer.ItemRenderer to actually get the right light coords
        // This makes about as much sense as the fast inverse square root algorithm
        int actualLight = world.getCombinedLight(pos, 0);
        float lightmapXCoord = actualLight & 65535;
        float lightmapYCoord = actualLight >> 16;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightmapXCoord, lightmapYCoord);
    }

    /**
     * 渲染4个流体槽的液位（正面分成2x2网格）
     */
    public static void renderMultiTankFluids(CCRenderState renderState, Matrix4 translation,
                                             IVertexOperation[] pipeline, FluidTank[] tanks, IBlockAccess world,
                                             BlockPos pos, EnumFacing frontFacing) {

        if (!ConfigHolder.client.enableFancyChestRender) return;
        if (world != null) {
            renderState.setBrightness(world, pos);
        }

        // 2x2网格布局参数（每个槽位占1/4区域）
        float[][] offsets = {
                {1.0625f / 16.0f, 1.0625f / 16.0f},   // 槽位0: 左下
                {8.0f / 16.0f, 1.0625f / 16.0f},      // 槽位1: 右下
                {1.0625f / 16.0f, 8.0f / 16.0f},      // 槽位2: 左上
                {8.0f / 16.0f, 8.0f / 16.0f}         // 槽位3: 右上
        };
        float slotSize = 6.875f / 16.0f;

        for (int i = 0; i < tanks.length; i++) {
            FluidTank tank = tanks[i];
            if (tank == null) continue;

            FluidStack stack = tank.getFluid();
            if (stack == null || stack.amount == 0) continue;

            Fluid fluid = stack.getFluid();
            if (fluid == null) continue;

            double fillFraction = (double) stack.amount / tank.getCapacity();
            boolean gas = fluid.isGaseous(stack);

            float minX = offsets[i][0];
            float minZ = offsets[i][1];
            float maxX = minX + slotSize;
            float maxZ = minZ + slotSize;
            float minY = 2.0625f / 16.0f;
            float maxY = gas ? 14.0f / 16.0f : Math.min((float) ((11.875 * fillFraction) + 2.0625), 14.0f) / 16.0f;

            if (gas) {
                minY = Math.max((float) (13.9375 - (11.875 * fillFraction)), 2.0f) / 16.0f;
            }

            Cuboid6 partialFluidBox = new Cuboid6(minX, minY, minZ, maxX, maxY, maxZ);

            renderState.setFluidColour(stack);
            ResourceLocation fluidStill = fluid.getStill(stack);
            TextureAtlasSprite fluidStillSprite = Minecraft.getMinecraft().getTextureMapBlocks()
                    .getAtlasSprite(fluidStill.toString());

            Textures.renderFace(renderState, translation, pipeline, frontFacing, partialFluidBox,
                    fluidStillSprite, BlockRenderLayer.CUTOUT_MIPPED);
            Textures.renderFace(renderState, translation, pipeline, gas ? EnumFacing.DOWN : EnumFacing.UP,
                    partialFluidBox, fluidStillSprite, BlockRenderLayer.CUTOUT_MIPPED);
        }

        GlStateManager.resetColor();
        renderState.reset();
    }

    /**
     * 渲染4个流体槽的数量显示（正面分成2x2网格）
     */
    @SideOnly(Side.CLIENT)
    public static void renderMultiTankAmount(double x, double y, double z, EnumFacing frontFacing, long[] amounts) {
        try (StorageRenderState ignored = new StorageRenderState()) {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            moveToDisplay(x, y, z, frontFacing);
            for (int i = 0; i < amounts.length; i++) {
                if (amounts[i] <= 0) continue;

                GlStateManager.pushMatrix();
                try {
                    GlStateManager.translate((i & 1) == 0 ? -0.25f : 0.25f, 0, (i & 2) == 0 ? -0.25f : 0.25f);
                    GlStateManager.scale(0.5f / 64, 0.5f / 64, 0);
                    GlStateManager.translate(-16, -16, 0);
                    drawAmount(amounts[i], 0, 7, 32, 14);
                } finally {
                    GlStateManager.popMatrix();
                }
            }
        }
    }
}
