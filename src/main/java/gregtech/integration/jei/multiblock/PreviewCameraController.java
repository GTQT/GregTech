package gregtech.integration.jei.multiblock;

import gregtech.client.renderer.scene.StructurePreviewRenderer;
import gregtech.client.utils.TrackedDummyWorld;
import gregtech.integration.jei.multiblock.MultiblockInfoRecipeWrapper.CameraDragMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.vecmath.Vector3f;

/**
 * Owns preview camera framing, zoom, orbit/pan math, drag hysteresis, and FBO aspect matching.
 */
public final class PreviewCameraController {

    static final int PREVIEW_MAX_RESOLUTION = 2048;
    private static final int CAMERA_DRAG_THRESHOLD = 2;
    private static final double CAMERA_FOV_DEGREES = 60.0D;

    @Nullable
    private Vector3f center;
    private float rotationYaw;
    private float rotationPitch;
    private float zoom;
    private boolean frameApplied;

    @Nullable
    private CameraDragMode dragMode;
    private int dragAnchorX;
    private int dragAnchorY;
    private int dragLastX;
    private int dragLastY;
    private boolean dragStarted;

    @Nullable
    public Vector3f getCenter() {
        return center;
    }

    public float getRotationPitch() {
        return rotationPitch;
    }

    public float getRotationYaw() {
        return rotationYaw;
    }

    public float getZoom() {
        return zoom;
    }

    public void setZoom(float zoom) {
        this.zoom = zoom;
    }

    public boolean isFrameApplied() {
        return frameApplied;
    }

    public void setFrameApplied(boolean applied) {
        this.frameApplied = applied;
    }

    static float clampZoom(float zoom) {
        return MathHelper.clamp(zoom, 3.0F, 999.0F);
    }

    static float defaultZoom(float largestDimension, float resolutionFactor) {
        return (float) (3.5D * Math.sqrt(Math.max(largestDimension, 1.0F))) * resolutionFactor;
    }

    static float resolutionFactor(int resolutionWidth) {
        return Math.max(1.0F, resolutionWidth / (float) PREVIEW_MAX_RESOLUTION);
    }

    static float defaultHorizontalAngle(@NotNull EnumFacing frontFacing) {
        if (frontFacing.getAxis().isVertical()) {
            return 50.0F;
        }
        float frontAngle = (float) Math.toDegrees(Math.atan2(frontFacing.getZOffset(), frontFacing.getXOffset()));
        return (frontAngle + 320.0F) % 360.0F;
    }

    void adjustZoom(int wheelDelta) {
        this.zoom = clampZoom(this.zoom + (wheelDelta < 0 ? 0.5F : -0.5F));
    }

    void orbit(float deltaX, float deltaY) {
        if (deltaX == 0.0F && deltaY == 0.0F) {
            return;
        }
        rotationPitch = (rotationPitch + deltaX) % 360.0F;
        if (rotationPitch < 0.0F) {
            rotationPitch += 360.0F;
        }
        rotationYaw = MathHelper.clamp(rotationYaw + deltaY, -89.9F, 89.9F);
    }

    @SideOnly(Side.CLIENT)
    void applyDefaultFraming(@NotNull StructurePreviewRenderer renderer, @NotNull EnumFacing frontFacing,
                             int layerIndex) {
        if (!(renderer.world instanceof TrackedDummyWorld world)) {
            return;
        }
        Vector3f size = world.getSize();
        float largest = Math.max(Math.max(size.x, size.y), size.z);
        this.zoom = defaultZoom(largest, resolutionFactor(renderer.getResolutionWidth()));
        this.rotationPitch = defaultHorizontalAngle(frontFacing);
        this.rotationYaw = 20.0F;
        this.frameApplied = true;
        resetCenter(world, renderer, layerIndex);
    }

    @SideOnly(Side.CLIENT)
    void resetCenter(@NotNull TrackedDummyWorld world, @NotNull StructurePreviewRenderer renderer, int layerIndex) {
        Vector3f size = world.getSize();
        Vector3f minPos = world.getMinPos();
        this.center = new Vector3f(minPos.x + size.x / 2, minPos.y + size.y / 2, minPos.z + size.z / 2);
        if (layerIndex != -1) {
            this.center.y = minPos.y + layerIndex + 0.5F;
        }
        renderer.setCameraLookAt(center, zoom, Math.toRadians(rotationPitch), Math.toRadians(rotationYaw));
    }

    @SideOnly(Side.CLIENT)
    public void applyCamera(@Nullable StructurePreviewRenderer renderer, int layerIndex) {
        if (renderer == null) {
            return;
        }
        if (center == null) {
            if (renderer.world instanceof TrackedDummyWorld world) {
                resetCenter(world, renderer, layerIndex);
            }
            return;
        }
        renderer.setCameraLookAt(center, zoom, Math.toRadians(rotationPitch), Math.toRadians(rotationYaw));
    }

    @SideOnly(Side.CLIENT)
    public void panTo(@Nullable StructurePreviewRenderer renderer, float worldX, float worldZ) {
        if (renderer == null || center == null) {
            return;
        }
        center.x = worldX;
        center.z = worldZ;
        renderer.setCameraLookAt(center, zoom, Math.toRadians(rotationPitch), Math.toRadians(rotationYaw));
        renderer.markFBODirty();
    }

    @SideOnly(Side.CLIENT)
    public boolean updateDrag(@Nullable CameraDragMode mode, int mouseX, int mouseY, int viewHeight,
                              @Nullable StructurePreviewRenderer renderer, int layerIndex) {
        if (mode == null) {
            resetDrag();
            return false;
        }
        if (mode != dragMode) {
            dragMode = mode;
            dragAnchorX = mouseX;
            dragAnchorY = mouseY;
            dragLastX = mouseX;
            dragLastY = mouseY;
            dragStarted = false;
            return false;
        }
        if (!dragStarted) {
            if (Math.abs(mouseX - dragAnchorX) <= CAMERA_DRAG_THRESHOLD &&
                    Math.abs(mouseY - dragAnchorY) <= CAMERA_DRAG_THRESHOLD) {
                return false;
            }
            dragStarted = true;
        }
        int deltaX = mouseX - dragLastX;
        int deltaY = mouseY - dragLastY;
        if (deltaX == 0 && deltaY == 0) {
            return false;
        }
        dragLastX = mouseX;
        dragLastY = mouseY;
        if (mode == CameraDragMode.PAN) {
            if (renderer != null) {
                pan(renderer, deltaX, deltaY, viewHeight, layerIndex);
            }
        } else {
            orbit(deltaX, deltaY);
            applyCamera(renderer, layerIndex);
        }
        return true;
    }

    public void resetDrag() {
        dragMode = null;
        dragStarted = false;
    }

    @SideOnly(Side.CLIENT)
    private void pan(@NotNull StructurePreviewRenderer renderer, double deltaX, double deltaY, int viewHeight,
                     int layerIndex) {
        if (center == null || (deltaX == 0.0D && deltaY == 0.0D)) {
            return;
        }
        Vec3d forward = new Vec3d(renderer.getLookAt().x - renderer.getEyePos().x,
                renderer.getLookAt().y - renderer.getEyePos().y,
                renderer.getLookAt().z - renderer.getEyePos().z).normalize();
        Vec3d right = forward.crossProduct(new Vec3d(0.0D, 1.0D, 0.0D));
        right = (right.lengthSquared() < 1.0E-6D ? new Vec3d(1.0D, 0.0D, 0.0D) : right).normalize();
        Vec3d up = right.crossProduct(forward).normalize();

        double unitsPerPixel = 2.0D * Math.max(0.01D, zoom) * Math.tan(Math.toRadians(CAMERA_FOV_DEGREES / 2.0D)) /
                Math.max(1, viewHeight);
        double slideRight = -deltaX * unitsPerPixel;
        double slideUp = deltaY * unitsPerPixel;
        this.center = new Vector3f(
                (float) (center.x + right.x * slideRight + up.x * slideUp),
                (float) (center.y + right.y * slideRight + up.y * slideUp),
                (float) (center.z + right.z * slideRight + up.z * slideUp));
        applyCamera(renderer, layerIndex);
    }

    @SideOnly(Side.CLIENT)
    static void matchBufferAspect(@NotNull StructurePreviewRenderer renderer, int areaWidth, int areaHeight) {
        int scaleFactor = Math.max(1, new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor());
        int quality = Math.max(256, Math.min(Math.max(1, Math.max(areaWidth, areaHeight)) * scaleFactor,
                PREVIEW_MAX_RESOLUTION));
        float aspect = (float) Math.max(1, areaWidth) / Math.max(1, areaHeight);
        int width = aspect >= 1.0F ? quality : Math.max(96, Math.round(quality * aspect));
        int height = aspect >= 1.0F ? Math.max(96, Math.round(quality / aspect)) : quality;
        int currentWidth = renderer.getResolutionWidth();
        int currentHeight = Math.max(1, renderer.getResolutionHeight());
        float ratio = Math.abs(width - currentWidth) / (float) Math.max(1, Math.max(width, currentWidth));
        float aspectDelta = Math.abs(currentWidth / (float) currentHeight - aspect) / Math.max(0.01F, aspect);
        if (ratio > 0.15F || aspectDelta > 0.06F) {
            renderer.setFBOSize(width, height);
        }
    }
}
