package gregtech.common.entities;

import net.minecraft.block.material.Material;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure Java 8 physics, fuse, explosion, and block-break filtering helper for {@link EntityGTExplosive},
 * {@link ITNTEntity}, and {@link PowderbarrelEntity}.
 */
final class GTExplosiveHelper {

    static final int DEFAULT_RANGE = 2;
    static final float ITNT_STRENGTH = 5.0F;
    static final int ITNT_RANGE = 3;
    static final float POWDERBARREL_STRENGTH = 3.5F;

    static final double GRAVITY = 0.03999999910593033D;
    static final double AIR_DRAG = 0.9800000190734863D;
    static final double GROUND_FRICTION_XZ = 0.699999988079071D;
    static final double GROUND_BOUNCE_Y = -0.5D;
    static final float EXPLOSION_Y_DIVISOR = 16.0F;
    static final float MAX_BREAKABLE_RESISTANCE = 100.0F;

    private GTExplosiveHelper() {}

    static double applyGravityY(double motionY, boolean noGravity) {
        return noGravity ? motionY : motionY - GRAVITY;
    }

    static double applyPostMoveMotionXZ(double motion, boolean onGround) {
        double dragged = motion * AIR_DRAG;
        return onGround ? dragged * GROUND_FRICTION_XZ : dragged;
    }

    static double applyPostMoveMotionY(double motionY, boolean onGround) {
        double dragged = motionY * AIR_DRAG;
        return onGround ? dragged * GROUND_BOUNCE_Y : dragged;
    }

    static int nextFuse(int currentFuse) {
        return currentFuse - 1;
    }

    static boolean shouldDetonate(int fuseAfterTick) {
        return fuseAfterTick <= 0;
    }

    static double computeExplosionY(double posY, float entityHeight) {
        return posY + (double) (entityHeight / EXPLOSION_Y_DIVISOR);
    }

    static boolean shouldVanillaDestroyBlocks(boolean dropsAllBlocks) {
        return !dropsAllBlocks;
    }

    static boolean shouldCollectBlockDrops(boolean dropsAllBlocks, boolean inWater, int range) {
        return dropsAllBlocks && !inWater && range >= 0;
    }

    static boolean isSkippableMaterial(@Nullable Material material) {
        return material == null || material == Material.AIR || material == Material.WATER ||
                material == Material.LAVA;
    }

    static boolean isBreakableProperties(float hardness, float resistance) {
        return hardness >= 0.0F && resistance < MAX_BREAKABLE_RESISTANCE;
    }

    static boolean canBreakBlock(boolean breakableProperties, boolean modifiable) {
        return breakableProperties && modifiable;
    }

    static @NotNull BlockPos computeDropBoxMin(@NotNull BlockPos origin, int range) {
        return origin.add(-range, -range, -range);
    }

    static @NotNull BlockPos computeDropBoxMax(@NotNull BlockPos origin, int range) {
        return origin.add(range, range, range);
    }
}
