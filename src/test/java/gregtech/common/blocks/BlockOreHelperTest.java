package gregtech.common.blocks;

import gregtech.api.items.toolitem.ToolClasses;

import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class BlockOreHelperTest {

    @Test
    void groundMaterialAndMetaIndexHandleNullAndOutOfBounds() {
        assertTrue(BlockOreHelper.isGroundMaterial(ToolClasses.SHOVEL));
        assertFalse(BlockOreHelper.isGroundMaterial(ToolClasses.PICKAXE));
        assertFalse(BlockOreHelper.isGroundMaterial(""));
        assertFalse(BlockOreHelper.isGroundMaterial(null));

        assertEquals(0, BlockOreHelper.resolveMetaIndex(-1, 4));
        assertEquals(0, BlockOreHelper.resolveMetaIndex(0, 4));
        assertEquals(2, BlockOreHelper.resolveMetaIndex(2, 4));
        assertEquals(3, BlockOreHelper.resolveMetaIndex(3, 4));
        assertEquals(0, BlockOreHelper.resolveMetaIndex(4, 4));
        assertEquals(0, BlockOreHelper.resolveMetaIndex(10, 4));
    }

    @Test
    void dropFallbackAndDamageResolveEmptyUnifierAndLegacyStoneIds() {
        assertTrue(BlockOreHelper.shouldDropSelfOnEmptyUnifier(true, 0));
        assertTrue(BlockOreHelper.shouldDropSelfOnEmptyUnifier(true, 16));
        assertTrue(BlockOreHelper.shouldDropSelfOnEmptyUnifier(true, 100));
        assertTrue(BlockOreHelper.shouldDropSelfOnEmptyUnifier(false, 0));
        assertTrue(BlockOreHelper.shouldDropSelfOnEmptyUnifier(false, 15));
        assertFalse(BlockOreHelper.shouldDropSelfOnEmptyUnifier(false, 16));
        assertFalse(BlockOreHelper.shouldDropSelfOnEmptyUnifier(false, 50));

        assertEquals(0, BlockOreHelper.resolveDamageDropped(false, 7));
        assertEquals(7, BlockOreHelper.resolveDamageDropped(true, 7));
        assertEquals(0, BlockOreHelper.resolveDamageDropped(true, 0));
    }

    @Test
    void oreFortuneBoundsCapAtThreeAndGuardNegativeFortune() {
        assertEquals(1, BlockOreHelper.computeOreFortuneBound(-5));
        assertEquals(1, BlockOreHelper.computeOreFortuneBound(0));
        assertEquals(2, BlockOreHelper.computeOreFortuneBound(1));
        assertEquals(3, BlockOreHelper.computeOreFortuneBound(2));
        assertEquals(4, BlockOreHelper.computeOreFortuneBound(3));
        assertEquals(4, BlockOreHelper.computeOreFortuneBound(4));
        assertEquals(4, BlockOreHelper.computeOreFortuneBound(100));

        int[] seenBound = new int[1];
        Random fixed = new FixedBoundRandom(2, seenBound);
        assertEquals(3, BlockOreHelper.rollOreDropQuantity(5, fixed));
        assertEquals(4, seenBound[0]);
    }

    @Test
    void leanOreFortuneBoundsScaleUnboundedWithoutOverflow() {
        assertEquals(1, BlockOreHelper.computeLeanOreFortuneBound(-3));
        assertEquals(1, BlockOreHelper.computeLeanOreFortuneBound(0));
        assertEquals(2, BlockOreHelper.computeLeanOreFortuneBound(1));
        assertEquals(6, BlockOreHelper.computeLeanOreFortuneBound(5));
        assertEquals(Integer.MAX_VALUE, BlockOreHelper.computeLeanOreFortuneBound(Integer.MAX_VALUE));

        int[] seenBound = new int[1];
        Random fixed = new FixedBoundRandom(4, seenBound);
        assertEquals(5, BlockOreHelper.rollLeanOreDropQuantity(5, fixed));
        assertEquals(6, seenBound[0]);
    }

    @Test
    void leanOreDropCountAndStoneDustFollowGT5UFormulas() {
        int[] seenBound = new int[1];
        assertEquals(3, BlockOreHelper.rollLeanOreDropCount(3, 0, new FixedBoundRandom(5, seenBound)));
        assertEquals(0, seenBound[0]);

        assertEquals(5, BlockOreHelper.rollLeanOreDropCount(2, 3, new FixedBoundRandom(6, seenBound)));
        assertEquals(7, seenBound[0]);
        assertEquals(2, BlockOreHelper.rollLeanOreDropCount(2, 3, new FixedBoundRandom(0, seenBound)));
        assertEquals(7, seenBound[0]);

        assertFalse(BlockOreHelper.rollLeanOreStoneDust(0, new FixedBoundRandom(1, seenBound)));
        assertTrue(BlockOreHelper.rollLeanOreStoneDust(0, new FixedBoundRandom(2, seenBound)));
        assertEquals(3, seenBound[0]);
        assertTrue(BlockOreHelper.rollLeanOreStoneDust(3, new FixedBoundRandom(2, seenBound)));
        assertEquals(6, seenBound[0]);
    }

    @Test
    void harvestLevelFireSourceAndSubBlockFilteringRespectConstraints() {
        assertEquals(3, BlockOreHelper.resolveHarvestLevel(3, 1));
        assertEquals(4, BlockOreHelper.resolveHarvestLevel(2, 4));
        assertEquals(2, BlockOreHelper.resolveHarvestLevel(2, 2));

        assertTrue(BlockOreHelper.isFireSource(EnumFacing.UP, true));
        assertFalse(BlockOreHelper.isFireSource(EnumFacing.UP, false));
        assertFalse(BlockOreHelper.isFireSource(EnumFacing.DOWN, true));
        assertFalse(BlockOreHelper.isFireSource(EnumFacing.NORTH, true));
        assertFalse(BlockOreHelper.isFireSource(null, true));

        assertTrue(BlockOreHelper.shouldIncludeSubBlock(true, true));
        assertFalse(BlockOreHelper.shouldIncludeSubBlock(true, false));
        assertFalse(BlockOreHelper.shouldIncludeSubBlock(false, true));
        assertFalse(BlockOreHelper.shouldIncludeSubBlock(false, false));
    }

    @Test
    void surfaceRockAndBrittleCharcoalDropRollsUseExactBoundsAndOffsets() {
        assertEquals(2, BlockOreHelper.computeSurfaceRockDropBound(-2));
        assertEquals(2, BlockOreHelper.computeSurfaceRockDropBound(0));
        assertEquals(3, BlockOreHelper.computeSurfaceRockDropBound(1));
        assertEquals(5, BlockOreHelper.computeSurfaceRockDropBound(2));
        assertEquals(6, BlockOreHelper.computeSurfaceRockDropBound(3));
        assertEquals(Integer.MAX_VALUE, BlockOreHelper.computeSurfaceRockDropBound(Integer.MAX_VALUE));

        int[] seenBound = new int[1];
        Random rockRng = new FixedBoundRandom(2, seenBound);
        assertEquals(5, BlockOreHelper.rollSurfaceRockDropAmount(2, rockRng));
        assertEquals(5, seenBound[0]);

        Random charcoalRng = new FixedBoundRandom(1, seenBound);
        assertEquals(2, BlockOreHelper.rollBrittleCharcoalDropAmount(charcoalRng));
        assertEquals(2, seenBound[0]);
    }

    private static final class FixedBoundRandom extends Random {

        private final int value;
        private final int[] capturedBound;

        private FixedBoundRandom(int value, int[] capturedBound) {
            this.value = value;
            this.capturedBound = capturedBound;
        }

        @Override
        public int nextInt(int bound) {
            capturedBound[0] = bound;
            return value;
        }
    }
}
