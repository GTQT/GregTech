package gregtech.common.blocks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockFrameHelperTest {

    @Test
    void pipeReplacementThicknessAndPlacementSoundUseExactThresholds() {
        assertTrue(BlockFrameHelper.canReplaceFrameWithPipe(0.25F));
        assertTrue(BlockFrameHelper.canReplaceFrameWithPipe(0.99F));
        assertFalse(BlockFrameHelper.canReplaceFrameWithPipe(1.0F));
        assertFalse(BlockFrameHelper.canReplaceFrameWithPipe(1.25F));

        assertEquals(1.0F, BlockFrameHelper.computePlaceSoundVolume(1.0F), 1e-6F);
        assertEquals(1.5F, BlockFrameHelper.computePlaceSoundVolume(2.0F), 1e-6F);
        assertEquals(0.5F, BlockFrameHelper.computePlaceSoundVolume(0.0F), 1e-6F);
        assertEquals(0.8F, BlockFrameHelper.computePlaceSoundPitch(1.0F), 1e-6F);
        assertEquals(1.2F, BlockFrameHelper.computePlaceSoundPitch(1.5F), 1e-6F);
    }

    @Test
    void horizontalMotionClampsSymmetricallyAtFifteenHundredths() {
        assertEquals(-0.15D, BlockFrameHelper.clampHorizontalMotion(-0.5D), 1e-9D);
        assertEquals(-0.15D, BlockFrameHelper.clampHorizontalMotion(-0.15D), 1e-9D);
        assertEquals(-0.05D, BlockFrameHelper.clampHorizontalMotion(-0.05D), 1e-9D);
        assertEquals(0.0D, BlockFrameHelper.clampHorizontalMotion(0.0D), 1e-9D);
        assertEquals(0.1D, BlockFrameHelper.clampHorizontalMotion(0.1D), 1e-9D);
        assertEquals(0.15D, BlockFrameHelper.clampHorizontalMotion(0.15D), 1e-9D);
        assertEquals(0.15D, BlockFrameHelper.clampHorizontalMotion(1.2D), 1e-9D);
    }

    @Test
    void collisionMotionYAppliesFallClampSneakStopAndHorizontalClimb() {
        assertEquals(-0.15D, BlockFrameHelper.computeCollisionMotionY(-0.8D, false, false), 1e-9D);
        assertEquals(-0.15D, BlockFrameHelper.computeCollisionMotionY(-0.15D, false, false), 1e-9D);
        assertEquals(-0.05D, BlockFrameHelper.computeCollisionMotionY(-0.05D, false, false), 1e-9D);
        assertEquals(0.2D, BlockFrameHelper.computeCollisionMotionY(0.2D, false, false), 1e-9D);

        assertEquals(0.0D, BlockFrameHelper.computeCollisionMotionY(-0.8D, true, false), 1e-9D);
        assertEquals(0.0D, BlockFrameHelper.computeCollisionMotionY(-0.01D, true, false), 1e-9D);
        assertEquals(0.0D, BlockFrameHelper.computeCollisionMotionY(0.0D, true, false), 1e-9D);
        assertEquals(0.12D, BlockFrameHelper.computeCollisionMotionY(0.12D, true, false), 1e-9D);

        assertEquals(0.3D, BlockFrameHelper.computeCollisionMotionY(-0.5D, false, true), 1e-9D);
        assertEquals(0.3D, BlockFrameHelper.computeCollisionMotionY(-0.5D, true, true), 1e-9D);
    }

    @Test
    void stackPlacementClimbsFramesAndFramedPipesToPlaceOrAttach() {
        int placeResult = BlockFrameHelper.findStackPlacement(y -> {
            if (y == 0 || y == 1) return BlockFrameHelper.CELL_FRAME;
            if (y == 2) return BlockFrameHelper.CELL_FRAMED_PIPE;
            return BlockFrameHelper.CELL_PLACEABLE;
        });
        assertEquals(BlockFrameHelper.STACK_PLACE_BLOCK, BlockFrameHelper.decodeStackAction(placeResult));
        assertEquals(3, BlockFrameHelper.decodeStackOffsetY(placeResult));

        int attachResult = BlockFrameHelper.findStackPlacement(y -> {
            if (y == 0) return BlockFrameHelper.CELL_FRAME;
            return BlockFrameHelper.CELL_UNFRAMED_PIPE;
        });
        assertEquals(BlockFrameHelper.STACK_ATTACH_PIPE, BlockFrameHelper.decodeStackAction(attachResult));
        assertEquals(1, BlockFrameHelper.decodeStackOffsetY(attachResult));
    }

    @Test
    void stackPlacementStopsOnBlockedCellAndAtMaxHeightThirtyTwo() {
        int[] queried = new int[1];
        int blocked = BlockFrameHelper.findStackPlacement(y -> {
            queried[0]++;
            return y < 4 ? BlockFrameHelper.CELL_FRAME : BlockFrameHelper.CELL_BLOCKED;
        });
        assertEquals(BlockFrameHelper.STACK_NONE, BlockFrameHelper.decodeStackAction(blocked));
        assertEquals(5, queried[0]);

        int atLimit = BlockFrameHelper.findStackPlacement(
                y -> y < 31 ? BlockFrameHelper.CELL_FRAME : BlockFrameHelper.CELL_PLACEABLE);
        assertEquals(BlockFrameHelper.STACK_PLACE_BLOCK, BlockFrameHelper.decodeStackAction(atLimit));
        assertEquals(31, BlockFrameHelper.decodeStackOffsetY(atLimit));

        int[] maxQueries = new int[1];
        int exhausted = BlockFrameHelper.findStackPlacement(y -> {
            maxQueries[0]++;
            return BlockFrameHelper.CELL_FRAME;
        });
        assertEquals(BlockFrameHelper.STACK_NONE, BlockFrameHelper.decodeStackAction(exhausted));
        assertEquals(32, maxQueries[0]);
    }
}
