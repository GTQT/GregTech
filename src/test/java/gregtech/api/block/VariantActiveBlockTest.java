package gregtech.api.block;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantActiveBlockTest {

    @Test
    void replacingControllerChunkWithoutUnloadKeepsOtherOwnersAcrossTheBoundary() {
        int dimension = -173;
        BlockPos left = new BlockPos(-1, 64, 0);
        BlockPos right = new BlockPos(1, 64, 0);
        BlockPos shared = left.east().up();
        BlockPos exclusive = shared.south();
        try {
            VariantActiveBlock.setBlockActive(dimension, shared, true, left);
            VariantActiveBlock.setBlockActive(dimension, exclusive, true, left);
            VariantActiveBlock.setBlockActive(dimension, shared, true, right);
            assertTrue(VariantActiveBlock.clearControllersInChunk(dimension, 0, -1).isEmpty());
            assertEquals(Collections.singletonList(exclusive),
                    VariantActiveBlock.clearControllersInChunk(dimension, -1, 0));
            assertFalse(VariantActiveBlock.isBlockActive(dimension, exclusive));
            assertTrue(VariantActiveBlock.isBlockActive(dimension, shared));
            assertTrue(VariantActiveBlock.clearControllersInChunk(dimension, -1, 0).isEmpty());
            assertEquals(Collections.singletonList(shared),
                    VariantActiveBlock.clearControllersInChunk(dimension, 0, 0));
            assertFalse(VariantActiveBlock.isBlockActive(dimension, shared));
        } finally {
            VariantActiveBlock.clearActiveBlocks(dimension);
        }
    }

    @Test
    void replacingTwoOwnersTogetherRefreshesOnceAndAcceptsNewSnapshot() {
        int dimension = -174;
        BlockPos first = new BlockPos(3, 64, -7);
        BlockPos shared = first.east();
        try {
            VariantActiveBlock.setBlockActive(dimension, shared, true, first);
            VariantActiveBlock.setBlockActive(dimension, shared, true, first);
            VariantActiveBlock.setBlockActive(dimension, shared, true, shared.east());
            assertEquals(Collections.singletonList(shared),
                    VariantActiveBlock.clearControllersInChunk(dimension, 0, -1));
            assertFalse(VariantActiveBlock.isBlockActive(dimension, shared));
            VariantActiveBlock.setBlockActive(dimension, shared, true, first);
            assertTrue(VariantActiveBlock.isBlockActive(dimension, shared));
            VariantActiveBlock.setBlockActive(dimension, shared, false, first);
            assertTrue(VariantActiveBlock.clearControllersInChunk(dimension, 0, -1).isEmpty());
        } finally {
            VariantActiveBlock.clearActiveBlocks(dimension);
        }
    }

    @Test
    void threeArgSetBlockActiveAndUpdateBlockActiveTrackTransitions() {
        int dimension = -175;
        BlockPos pos = new BlockPos(12, 64, 18);
        try {
            assertFalse(VariantActiveBlock.isBlockActive(dimension, pos));
            VariantActiveBlock.setBlockActive(dimension, pos, true);
            assertTrue(VariantActiveBlock.isBlockActive(dimension, pos));
            assertFalse(VariantActiveBlock.updateBlockActive(dimension, pos, true, pos));
            assertTrue(VariantActiveBlock.updateBlockActive(dimension, pos, false, pos));
            assertFalse(VariantActiveBlock.isBlockActive(dimension, pos));
            assertFalse(VariantActiveBlock.updateBlockActive(dimension, pos, false, pos));
        } finally {
            VariantActiveBlock.clearActiveBlocks(dimension);
        }
    }
}
