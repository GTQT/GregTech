package gregtech.common.entities;

import net.minecraft.util.EnumFacing;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DynamiteHelperTest {

    @Test
    void rollInitialFuseTicksAndExplodeThresholdFollowExactBounds() {
        Random seeded = new Random(42L);
        Random reference = new Random(42L);
        assertEquals(80 + reference.nextInt(60), DynamiteHelper.rollInitialFuseTicks(seeded));
        assertEquals(1.5F, DynamiteHelper.EXPLOSION_STRENGTH);

        assertTrue(DynamiteHelper.shouldExplode(-1, false));
        assertFalse(DynamiteHelper.shouldExplode(-1, true));
        assertFalse(DynamiteHelper.shouldExplode(0, false));
        assertFalse(DynamiteHelper.shouldExplode(1, false));
        assertFalse(DynamiteHelper.shouldExplode(0, true));
    }

    @Test
    void resolveImpactActionMapsEveryFacingAndNullSafely() {
        assertEquals(DynamiteHelper.IMPACT_NONE, DynamiteHelper.resolveImpactAction(null));
        assertEquals(DynamiteHelper.IMPACT_STICK_GROUND, DynamiteHelper.resolveImpactAction(EnumFacing.UP));
        assertEquals(DynamiteHelper.IMPACT_ZERO_Y, DynamiteHelper.resolveImpactAction(EnumFacing.DOWN));
        assertEquals(DynamiteHelper.IMPACT_ZERO_Z, DynamiteHelper.resolveImpactAction(EnumFacing.NORTH));
        assertEquals(DynamiteHelper.IMPACT_ZERO_Z, DynamiteHelper.resolveImpactAction(EnumFacing.SOUTH));
        assertEquals(DynamiteHelper.IMPACT_ZERO_X, DynamiteHelper.resolveImpactAction(EnumFacing.EAST));
        assertEquals(DynamiteHelper.IMPACT_ZERO_X, DynamiteHelper.resolveImpactAction(EnumFacing.WEST));
    }

    @Test
    void smokeParticleRollAndVelocityMatchGroundAndAirborneMotion() {
        assertFalse(DynamiteHelper.shouldSpawnSmokeParticle(0));
        assertFalse(DynamiteHelper.shouldSpawnSmokeParticle(1));
        assertTrue(DynamiteHelper.shouldSpawnSmokeParticle(2));

        assertEquals(-2.0D * 0.05F, DynamiteHelper.computeSmokeVelocityAxis(2.0D), 1e-9);
        assertEquals(3.0D * 0.05F, DynamiteHelper.computeSmokeVelocityAxis(-3.0D), 1e-9);
        assertEquals(0.05F, DynamiteHelper.computeSmokeVelocityY(-4.0D, true), 1e-9);
        assertEquals(4.0D * 0.05F, DynamiteHelper.computeSmokeVelocityY(-4.0D, false), 1e-9);
        assertEquals(-1.5D * 0.05F, DynamiteHelper.computeSmokeVelocityY(1.5D, false), 1e-9);
    }

    @Test
    void releasedMotionRayTraceAndWaterDragPreserveExactMath() {
        assertEquals(10.0D * (0.5F * 0.2F), DynamiteHelper.dampenReleasedMotion(10.0D, 0.5F), 1e-9);
        assertEquals(1.0D + 0.3D + 0.5F, DynamiteHelper.computeRayTraceTargetX(1.0D, 0.3D), 1e-9);
        assertEquals(1.0D - 0.5F, DynamiteHelper.computeRayTraceTargetX(1.0D, 0.0D), 1e-9);
        assertEquals(1.0D - 0.3D - 0.5F, DynamiteHelper.computeRayTraceTargetX(1.0D, -0.3D), 1e-9);
        assertEquals(2.0D + 0.4D + 0.2F, DynamiteHelper.computeRayTraceTargetYZ(2.0D, 0.4D), 1e-9);
        assertEquals(2.0D - 0.2F, DynamiteHelper.computeRayTraceTargetYZ(2.0D, 0.0D), 1e-9);

        assertEquals(0.8F, DynamiteHelper.getDragFactor(true));
        assertEquals(0.99F, DynamiteHelper.getDragFactor(false));
        assertEquals(1.0D * 0.99F - 0.03F,
                DynamiteHelper.applyDragAndGravityY(1.0D, 0.99F, false, 0.03F), 1e-9);
        assertEquals(1.0D * 0.8F,
                DynamiteHelper.applyDragAndGravityY(1.0D, 0.8F, true, 0.03F), 1e-9);
        assertEquals(4.5D, DynamiteHelper.computeWaterBubblePos(5.0D, 2.0D), 1e-9);
    }

    @Test
    void targetAnglesUnwrapAndSmoothHandleWraparoundAndNonFinite() {
        assertEquals(90.0F, DynamiteHelper.computeTargetYaw(1.0D, 0.0D), 1e-3F);
        assertEquals(45.0F, DynamiteHelper.computeTargetPitch(3.0D, 5.0D, 4.0D), 1e-3F);

        assertEquals(-10.0F, DynamiteHelper.unwrapPrevAngle(10.0F, 350.0F), 1e-5F);
        assertEquals(360.0F, DynamiteHelper.unwrapPrevAngle(180.0F, 0.0F), 1e-5F);
        assertEquals(0.0F, DynamiteHelper.unwrapPrevAngle(-180.0F, 0.0F), 1e-5F);
        assertEquals(179.0F, DynamiteHelper.unwrapPrevAngle(0.0F, -181.0F), 1e-5F);
        assertEquals(180.0F, DynamiteHelper.unwrapPrevAngle(0.0F, 180.0F), 1e-5F);
        assertEquals(50.0F, DynamiteHelper.unwrapPrevAngle(Float.NaN, 50.0F), 1e-5F);
        assertTrue(Float.isNaN(DynamiteHelper.unwrapPrevAngle(10.0F, Float.NaN)));
        assertEquals(Float.POSITIVE_INFINITY, DynamiteHelper.unwrapPrevAngle(0.0F, Float.POSITIVE_INFINITY));
        assertEquals(12.0F, DynamiteHelper.smoothAngle(20.0F, 10.0F), 1e-5F);
    }

    @Property
    void unwrappedAngleDifferenceAlwaysWithinHalfTurn(
            @ForAll @FloatRange(min = -180.0F, max = 180.0F) float target,
            @ForAll @FloatRange(min = -3600.0F, max = 3600.0F) float prev) {
        float unwrapped = DynamiteHelper.unwrapPrevAngle(target, prev);
        double diff = (double) target - (double) unwrapped;
        assertTrue(diff >= -180.001D && diff <= 180.001D);
        double deltaTurns = ((double) unwrapped - (double) prev) / 360.0D;
        assertEquals(Math.rint(deltaTurns), deltaTurns, 1e-4D);
    }

    @Property
    void initialFuseAlwaysWithinEightyToOneThirtyNine(@ForAll long seed) {
        int ticks = DynamiteHelper.rollInitialFuseTicks(new Random(seed));
        assertTrue(ticks >= DynamiteHelper.FUSE_BASE_TICKS);
        assertTrue(ticks < DynamiteHelper.FUSE_BASE_TICKS + DynamiteHelper.FUSE_RANDOM_SPAN);
    }
}
