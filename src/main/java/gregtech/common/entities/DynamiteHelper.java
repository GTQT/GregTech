package gregtech.common.entities;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.MathHelper;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;

/**
 * Pure Java 8 physics, fuse, impact, and angle math helper for {@link DynamiteEntity}.
 */
final class DynamiteHelper {

    static final int FUSE_BASE_TICKS = 80;
    static final int FUSE_RANDOM_SPAN = 60;
    static final int SMOKE_ROLL_BOUND = 3;
    static final int SMOKE_ROLL_TRIGGER = 2;
    static final float SMOKE_VELOCITY_SCALE = 0.05F;
    static final float EXPLOSION_STRENGTH = 1.5F;
    static final float GROUND_RELEASE_SCALE = 0.2F;
    static final float RAYTRACE_MARGIN_X = 0.5F;
    static final float RAYTRACE_MARGIN_YZ = 0.2F;
    static final float ANGLE_SMOOTH_FACTOR = 0.2F;
    static final float AIR_DRAG = 0.99F;
    static final float WATER_DRAG = 0.8F;
    static final double WATER_BUBBLE_OFFSET = 0.25D;

    static final int IMPACT_NONE = 0;
    static final int IMPACT_STICK_GROUND = 1;
    static final int IMPACT_ZERO_X = 2;
    static final int IMPACT_ZERO_Y = 3;
    static final int IMPACT_ZERO_Z = 4;

    private DynamiteHelper() {}

    static int rollInitialFuseTicks(@NotNull Random rand) {
        return FUSE_BASE_TICKS + rand.nextInt(FUSE_RANDOM_SPAN);
    }

    static int resolveImpactAction(@Nullable EnumFacing sideHit) {
        if (sideHit == null) {
            return IMPACT_NONE;
        }
        if (sideHit == EnumFacing.UP) {
            return IMPACT_STICK_GROUND;
        }
        EnumFacing.Axis axis = sideHit.getAxis();
        if (axis == EnumFacing.Axis.Z) {
            return IMPACT_ZERO_Z;
        }
        if (axis == EnumFacing.Axis.X) {
            return IMPACT_ZERO_X;
        }
        return IMPACT_ZERO_Y;
    }

    static boolean shouldSpawnSmokeParticle(int roll) {
        return roll == SMOKE_ROLL_TRIGGER;
    }

    static double computeSmokeVelocityAxis(double motion) {
        return -motion * SMOKE_VELOCITY_SCALE;
    }

    static double computeSmokeVelocityY(double motionY, boolean inGround) {
        return inGround ? SMOKE_VELOCITY_SCALE : -motionY * SMOKE_VELOCITY_SCALE;
    }

    static boolean shouldExplode(int ticksUntilExplosion, boolean isRemote) {
        return ticksUntilExplosion < 0 && !isRemote;
    }

    static double dampenReleasedMotion(double motion, float randFloat) {
        return motion * (randFloat * GROUND_RELEASE_SCALE);
    }

    static double computeRayTraceTargetX(double posX, double motionX) {
        return posX + motionX + (motionX > 0.0D ? RAYTRACE_MARGIN_X : -RAYTRACE_MARGIN_X);
    }

    static double computeRayTraceTargetYZ(double pos, double motion) {
        return pos + motion + (motion > 0.0D ? RAYTRACE_MARGIN_YZ : -RAYTRACE_MARGIN_YZ);
    }

    static float computeTargetYaw(double motionX, double motionZ) {
        return (float) (MathHelper.atan2(motionX, motionZ) * (180.0D / Math.PI));
    }

    static float computeTargetPitch(double motionX, double motionY, double motionZ) {
        float horizontalSpeed = MathHelper.sqrt(motionX * motionX + motionZ * motionZ);
        return (float) (MathHelper.atan2(motionY, horizontalSpeed) * (180.0D / Math.PI));
    }

    static float unwrapPrevAngle(float target, float prev) {
        if (!Float.isFinite(target) || !Float.isFinite(prev)) {
            return prev;
        }
        double diff = (double) target - (double) prev;
        if (diff < -180.0D || diff >= 180.0D) {
            double turns = Math.floor((diff + 180.0D) / 360.0D);
            return (float) ((double) prev + turns * 360.0D);
        }
        return prev;
    }

    static float smoothAngle(float target, float unwrappedPrev) {
        return unwrappedPrev + (target - unwrappedPrev) * ANGLE_SMOOTH_FACTOR;
    }

    static float getDragFactor(boolean inWater) {
        return inWater ? WATER_DRAG : AIR_DRAG;
    }

    static double applyDragAndGravityY(double motionY, float drag, boolean noGravity, float gravity) {
        double dragged = motionY * drag;
        return noGravity ? dragged : dragged - gravity;
    }

    static double computeWaterBubblePos(double pos, double motion) {
        return pos - motion * WATER_BUBBLE_OFFSET;
    }
}
