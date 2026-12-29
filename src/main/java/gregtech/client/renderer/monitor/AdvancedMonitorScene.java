package gregtech.client.renderer.monitor;

import gregtech.client.renderer.scene.FBOWorldSceneRenderer;
import gregtech.client.renderer.scene.WorldSceneRenderer;
import gregtech.client.utils.RenderUtil;
import gregtech.client.utils.TrackedDummyWorld;
import gregtech.common.items.behaviors.monitorplugin.FakeGuiPluginBehavior;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.BlockRenderer;
import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Translation;
import org.apache.commons.lang3.tuple.MutablePair;
import org.apache.commons.lang3.tuple.Pair;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.vecmath.Vector3f;

@SideOnly(Side.CLIENT)
public final class AdvancedMonitorScene implements AutoCloseable {

    private static final int RESOLUTION = 1080;

    private final MetaTileEntityMonitorScreen screen;
    private final Set<BlockPos> validPos;
    private final FBOWorldSceneRenderer worldSceneRenderer;
    private final Map<BlockPos, Pair<List<MetaTileEntityMonitorScreen>, Vector3f>> connections = new HashMap<>();
    private final Vector3f center;
    private double[] lastMouse;
    private float scale;
    private float spin;
    private float rotationPitch;
    private float rotationYaw;
    private boolean connect;

    public AdvancedMonitorScene(MetaTileEntityMonitorScreen screen, Set<BlockPos> validPos) {
        this.screen = screen;
        this.validPos = validPos;
        World world = this.screen.getWorld();
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : validPos) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        TrackedDummyWorld dummyWorld = new TrackedDummyWorld(world);
        dummyWorld.setRenderFilter(validPos::contains);
        worldSceneRenderer = new FBOWorldSceneRenderer(dummyWorld, RESOLUTION, RESOLUTION);
        worldSceneRenderer.addRenderedBlocks(validPos);
        center = new Vector3f((minX + maxX) / 2f + 0.5f, (minY + maxY) / 2f + 0.5f, (minZ + maxZ) / 2f + 0.5f);
        worldSceneRenderer.setAfterWorldRender(this::renderAfter);
        worldSceneRenderer.setOnLookingAt(hit -> {
            if (validPos.contains(hit.getBlockPos())) renderBlockOverlay(hit.getBlockPos());
        });
    }

    public void configure(float scale, int pitch, int yaw, float spin, boolean connect) {
        this.scale = scale;
        this.rotationPitch = pitch;
        this.rotationYaw = yaw;
        this.spin = spin;
        this.connect = connect;
        updateCamera();
        updateConnections();
    }

    private void updateCamera() {
        worldSceneRenderer.setCameraLookAt(center, 10 / scale, Math.toRadians(rotationPitch),
                Math.toRadians(rotationYaw));
        worldSceneRenderer.markFBODirty();
    }

    public void tick() {
        if (spin > 0 && lastMouse == null) {
            rotationPitch = (rotationPitch + spin * 4) % 360;
            updateCamera();
        }
        if (connect && screen.getOffsetTimer() % 20 == 0) updateConnections();
    }

    private void updateConnections() {
        connections.clear();
        worldSceneRenderer.markFBODirty();
        if (!connect || screen.coverPos == null ||
                !(screen.getController() instanceof MetaTileEntityCentralMonitor monitor) ||
                monitor.screens == null) return;
        for (MetaTileEntityMonitorScreen[] column : monitor.screens) {
            if (column == null) continue;
            for (MetaTileEntityMonitorScreen other : column) {
                if (other == null || other.coverPos == null ||
                        !screen.coverPos.getPos().equals(other.coverPos.getPos()) ||
                        !(other.plugin instanceof FakeGuiPluginBehavior fake)) continue;
                BlockPos pos = fake.getDisplayedPos();
                if (pos != null && validPos.contains(pos)) {
                    connections.computeIfAbsent(pos, key -> new MutablePair<>(new ArrayList<>(), null))
                            .getLeft().add(other);
                }
            }
        }
    }

    private void renderAfter(WorldSceneRenderer renderer) {
        connections.forEach((pos, tuple) -> {
            Vector3f projected = WorldSceneRenderer.project(pos);
            tuple.setValue(projected);
            if (projected != null) renderBlockOverlay(pos);
        });
    }

    private void renderBlockOverlay(BlockPos pos) {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            GlStateManager.translate((pos.getX() + 0.5), (pos.getY() + 0.5), (pos.getZ() + 0.5));
            GlStateManager.scale(1.01, 1.01, 1.01);
            Tessellator tessellator = Tessellator.getInstance();
            GlStateManager.disableTexture2D();
            CCRenderState renderState = CCRenderState.instance();
            renderState.startDrawing(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR, tessellator.getBuffer());
            ColourMultiplier multiplier = new ColourMultiplier(0);
            renderState.setPipeline(new Translation(-0.5, -0.5, -0.5), multiplier);
            BlockRenderer.BlockFace blockFace = new BlockRenderer.BlockFace();
            renderState.setModel(blockFace);
            for (EnumFacing renderSide : EnumFacing.VALUES) {
                multiplier.colour = RenderUtil.packColor(255, 255, 255, 100);
                blockFace.loadCuboidFace(Cuboid6.full, renderSide.getIndex());
                renderState.render();
            }
            renderState.draw();
        } finally {
            GlStateManager.popMatrix();
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GlStateManager.enableTexture2D();
            GlStateManager.color(1, 1, 1, 1);
        }
    }

    public BlockPos hit(double x, double y) {
        if (!(x >= 0 && x <= 1 && y >= 0 && y <= 1)) return null;
        worldSceneRenderer.markFBODirty();
        RayTraceResult hit = worldSceneRenderer.screenPos2BlockPosFace(
                Math.min((int) (x * RESOLUTION), RESOLUTION - 1),
                Math.min((int) ((1 - y) * RESOLUTION), RESOLUTION - 1));
        if (hit == null || hit.typeOfHit != RayTraceResult.Type.BLOCK || !validPos.contains(hit.getBlockPos())) {
            return null;
        }
        return hit.getBlockPos();
    }

    public void render(RayTraceResult rayTraceResult) {
        double[] mouse = screen.checkLookingAt(rayTraceResult);
        if (!Arrays.equals(mouse, lastMouse)) {
            if (mouse != null && lastMouse != null && Mouse.isButtonDown(0)) {
                rotationPitch = (float) ((rotationPitch + (mouse[0] - lastMouse[0]) * 300) % 360);
                rotationYaw = (float) MathHelper.clamp(rotationYaw + (mouse[1] - lastMouse[1]) * 300, -89.9, 89.9);
                updateCamera();
            }
            lastMouse = mouse;
            worldSceneRenderer.markFBODirty();
        }

        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(-0.5, -0.5, 0.01);
            worldSceneRenderer.render(0, 0, 1, 1,
                    mouse == null ? 0F : (float) mouse[0], mouse == null ? 0F : (float) mouse[1]);
            if (!connections.isEmpty()) {
                GlStateManager.scale(1 / this.screen.scale, 1 / this.screen.scale, 1);
                for (Pair<List<MetaTileEntityMonitorScreen>, Vector3f> tuple : connections.values()) {
                    Vector3f origin = tuple.getRight();
                    List<MetaTileEntityMonitorScreen> screens = tuple.getLeft();
                    if (origin != null) {
                        float oX = (origin.x / RESOLUTION - 0.025f) * this.screen.scale;
                        float oY = (1 - origin.y / RESOLUTION) * this.screen.scale;
                        RenderUtil.renderRect(oX, oY, 0.05f, 0.05f, 0.002f, 0XFFFFFF00);
                        for (MetaTileEntityMonitorScreen screen : screens) {
                            float dX = screen.getX() - this.screen.getX() - 0.025f;
                            float dY = screen.getY() - this.screen.getY() + screen.scale / 2 - 0.025f;
                            float rX = screen.getX() - this.screen.getX() + screen.scale - 0.025f;
                            float rY = screen.getY() - this.screen.getY() + screen.scale / 2 - 0.025f;
                            if ((oX - dX) * (oX - dX) + (oY - dY) * (oY - dY) >
                                    (oX - rX) * (oX - rX) + (oY - rY) * (oY - rY)) {
                                dX = rX;
                                dY = rY;
                            }
                            RenderUtil.renderRect(dX, dY, 0.05f, 0.05f, 0.002f, screen.frameColor);
                            RenderUtil.renderLine(oX + 0.025f, oY + 0.025f, dX + 0.025f, dY + 0.025f, 0.01f,
                                    screen.frameColor);
                        }
                    }
                }
            }
        } finally {
            GlStateManager.popMatrix();
        }
    }

    @Override
    public void close() {
        worldSceneRenderer.dispose();
        connections.clear();
    }
}
