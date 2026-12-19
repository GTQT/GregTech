package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;

import net.minecraft.util.math.BlockPos;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoverTransformPropertyTest {

    @Property
    void rotateOffset_fourQuarterTurnsIsIdentity(
            @ForAll @IntRange(min = -1000, max = 1000) int x,
            @ForAll @IntRange(min = -256, max = 256) int y,
            @ForAll @IntRange(min = -1000, max = 1000) int z) {
        BlockPos start = new BlockPos(x, y, z);
        BlockPos cur = start;
        for (int i = 0; i < 4; i++) {
            cur = RotationStep.CLOCKWISE_90.rotateOffset(cur);
        }
        assertEquals(start, cur);
    }

    @Property
    void rotationStep_stepForwardThenBackIsIdentity(
            @ForAll int rawTurns,
            @ForAll @IntRange(min = 1, max = 10) int delta) {
        RotationStep start = RotationStep.byQuarterTurns(rawTurns);
        RotationStep moved = start.step(delta);
        assertEquals(start, moved.step(-delta));
        assertTrue(moved.getQuarterTurns() >= 0 && moved.getQuarterTurns() < 4);
    }

    @Property
    void validateSpan_rejectsExtremeAxisSpreadWithoutIntWrap(
            @ForAll @IntRange(min = 1, max = 128) int maxAxis) {
        BlockPos minCorner = new BlockPos(Integer.MIN_VALUE, 0, 0);
        BlockPos maxCorner = new BlockPos(Integer.MAX_VALUE, 0, 0);
        assertThrows(MoverFailure.class,
                () -> MoverTransform.validateSpan(Arrays.asList(minCorner, maxCorner), maxAxis, 10));
    }

    @Property
    void calculateEnergyCost_isNonNegativeAndSaturates(
            @ForAll int blocks,
            @ForAll int tiles,
            @ForAll int quarterTurns,
            @ForAll int base,
            @ForAll int perBlock,
            @ForAll int perTile,
            @ForAll int perTurn) {
        RotationStep step = RotationStep.byQuarterTurns(quarterTurns);
        long cost = MoverTransform.calculateEnergyCost(blocks, tiles, step, base, perBlock, perTile, perTurn);
        assertTrue(cost >= 0L);
        long more = MoverTransform.calculateEnergyCost(
                Math.max(0, blocks) == Integer.MAX_VALUE ? Integer.MAX_VALUE : Math.max(0, blocks) + 1,
                tiles, step, base, perBlock, perTile, perTurn);
        assertTrue(more >= cost);
    }

    @Property
    void isWithinWorldHeight_matchesHalfOpenInterval(@ForAll int y, @ForAll @IntRange(min = 0, max = 512) int h) {
        assertEquals(y >= 0 && y < h, MoverTransform.isWithinWorldHeight(y, h));
    }
}
