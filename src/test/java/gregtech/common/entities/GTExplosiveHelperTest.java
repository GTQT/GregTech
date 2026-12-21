package gregtech.common.entities;

import net.minecraft.block.material.Material;
import net.minecraft.util.math.BlockPos;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTExplosiveHelperTest {

    @Test
    void gravityAndPostMovePhysicsDistinguishAirborneAndGroundedMotion() {
        assertEquals(1.0D - GTExplosiveHelper.GRAVITY, GTExplosiveHelper.applyGravityY(1.0D, false), 1e-12);
        assertEquals(1.0D, GTExplosiveHelper.applyGravityY(1.0D, true), 1e-12);

        double airX = 2.0D * GTExplosiveHelper.AIR_DRAG;
        assertEquals(airX, GTExplosiveHelper.applyPostMoveMotionXZ(2.0D, false), 1e-12);
        assertEquals(airX * GTExplosiveHelper.GROUND_FRICTION_XZ,
                GTExplosiveHelper.applyPostMoveMotionXZ(2.0D, true), 1e-12);

        double airY = -1.5D * GTExplosiveHelper.AIR_DRAG;
        assertEquals(airY, GTExplosiveHelper.applyPostMoveMotionY(-1.5D, false), 1e-12);
        assertEquals(airY * GTExplosiveHelper.GROUND_BOUNCE_Y,
                GTExplosiveHelper.applyPostMoveMotionY(-1.5D, true), 1e-12);
    }

    @Test
    void fuseDetonationExplosionHeightAndDropCaptureFlagsEnforceBoundaries() {
        assertEquals(2, GTExplosiveHelper.DEFAULT_RANGE);
        assertEquals(5.0F, GTExplosiveHelper.ITNT_STRENGTH);
        assertEquals(3, GTExplosiveHelper.ITNT_RANGE);
        assertEquals(3.5F, GTExplosiveHelper.POWDERBARREL_STRENGTH);

        assertEquals(79, GTExplosiveHelper.nextFuse(80));
        assertTrue(GTExplosiveHelper.shouldDetonate(-1));
        assertTrue(GTExplosiveHelper.shouldDetonate(0));
        assertFalse(GTExplosiveHelper.shouldDetonate(1));
        assertEquals(64.06125D, GTExplosiveHelper.computeExplosionY(64.0D, 0.98F), 1e-7);

        assertFalse(GTExplosiveHelper.shouldVanillaDestroyBlocks(true));
        assertTrue(GTExplosiveHelper.shouldVanillaDestroyBlocks(false));
        assertTrue(GTExplosiveHelper.shouldCollectBlockDrops(true, false, 0));
        assertTrue(GTExplosiveHelper.shouldCollectBlockDrops(true, false, 3));
        assertFalse(GTExplosiveHelper.shouldCollectBlockDrops(false, false, 3));
        assertFalse(GTExplosiveHelper.shouldCollectBlockDrops(true, true, 3));
        assertFalse(GTExplosiveHelper.shouldCollectBlockDrops(true, false, -1));
    }

    @Test
    void skippableMaterialAndBreakableFilterRejectLiquidsBedrockAndObsidian() {
        assertTrue(GTExplosiveHelper.isSkippableMaterial(null));
        assertTrue(GTExplosiveHelper.isSkippableMaterial(Material.AIR));
        assertTrue(GTExplosiveHelper.isSkippableMaterial(Material.WATER));
        assertTrue(GTExplosiveHelper.isSkippableMaterial(Material.LAVA));
        assertFalse(GTExplosiveHelper.isSkippableMaterial(Material.ROCK));
        assertFalse(GTExplosiveHelper.isSkippableMaterial(Material.WOOD));

        assertTrue(GTExplosiveHelper.isBreakableProperties(0.0F, 99.9F));
        assertTrue(GTExplosiveHelper.isBreakableProperties(5.0F, 0.0F));
        assertFalse(GTExplosiveHelper.isBreakableProperties(-1.0F, 10.0F));
        assertFalse(GTExplosiveHelper.isBreakableProperties(Float.NaN, 10.0F));
        assertFalse(GTExplosiveHelper.isBreakableProperties(5.0F, 100.0F));
        assertFalse(GTExplosiveHelper.isBreakableProperties(5.0F, 1200.0F));
        assertFalse(GTExplosiveHelper.isBreakableProperties(5.0F, Float.NaN));

        assertTrue(GTExplosiveHelper.canBreakBlock(true, true));
        assertFalse(GTExplosiveHelper.canBreakBlock(true, false));
        assertFalse(GTExplosiveHelper.canBreakBlock(false, true));
        assertFalse(GTExplosiveHelper.canBreakBlock(false, false));
    }

    @Test
    void dropBoxBoundsExpandSymmetricallyAroundOrigin() {
        BlockPos origin = new BlockPos(10, 64, -5);
        assertEquals(origin, GTExplosiveHelper.computeDropBoxMin(origin, 0));
        assertEquals(origin, GTExplosiveHelper.computeDropBoxMax(origin, 0));
        assertEquals(new BlockPos(7, 61, -8), GTExplosiveHelper.computeDropBoxMin(origin, 3));
        assertEquals(new BlockPos(13, 67, -2), GTExplosiveHelper.computeDropBoxMax(origin, 3));
    }

    @Property
    void dropBoxBoundsAlwaysMatchCubeDimensions(
            @ForAll @IntRange(min = -1000, max = 1000) int x,
            @ForAll @IntRange(min = 0, max = 255) int y,
            @ForAll @IntRange(min = -1000, max = 1000) int z,
            @ForAll @IntRange(min = 0, max = 16) int range) {
        BlockPos origin = new BlockPos(x, y, z);
        BlockPos min = GTExplosiveHelper.computeDropBoxMin(origin, range);
        BlockPos max = GTExplosiveHelper.computeDropBoxMax(origin, range);
        assertEquals(range * 2, max.getX() - min.getX());
        assertEquals(range * 2, max.getY() - min.getY());
        assertEquals(range * 2, max.getZ() - min.getZ());
    }
}
