package gregtech.api.items.toolitem;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeFellingTraversalTest {

    @Test
    void startPositionIsNeverRevisitedEvenWithAdjacentSameLevelLog() {
        Set<BlockPos> logs = new HashSet<>();
        logs.add(new BlockPos(0, 10, 0));
        logs.add(new BlockPos(1, 10, 0));
        logs.add(new BlockPos(1, 10, 1));
        logs.add(new BlockPos(0, 10, 1));
        List<BlockPos> result = ToolStatMath.collectTreeOffsets(0, 10, 0,
                (x, y, z) -> logs.contains(new BlockPos(x, y, z)), 64);
        assertEquals(3, result.size());
        assertFalse(result.contains(new BlockPos(0, 10, 0)));
        assertTrue(result.contains(new BlockPos(1, 10, 1)));
    }

    @Test
    void diagonalBranchesAreDiscoveredAndOrderedHighestFirst() {
        Set<BlockPos> logs = new HashSet<>();
        logs.add(new BlockPos(0, 0, 0));
        logs.add(new BlockPos(1, 1, 1));
        logs.add(new BlockPos(2, 2, 1));
        logs.add(new BlockPos(3, 3, 2));
        List<BlockPos> result = ToolStatMath.collectTreeOffsets(0, 0, 0,
                (x, y, z) -> logs.contains(new BlockPos(x, y, z)), 64);
        assertEquals(3, result.size());
        assertEquals(new BlockPos(3, 3, 2), result.get(0));
        assertEquals(new BlockPos(2, 2, 1), result.get(1));
        assertEquals(new BlockPos(1, 1, 1), result.get(2));
    }

    @Test
    void predicateIsQueriedAtMostOncePerCandidateCoordinate() {
        Set<BlockPos> visited = new HashSet<>();
        int[] calls = new int[1];
        List<BlockPos> result = ToolStatMath.collectTreeOffsets(0, 0, 0, (x, y, z) -> {
            calls[0]++;
            BlockPos pos = new BlockPos(x, y, z);
            assertTrue(visited.add(pos), "duplicate check at " + pos);
            return x >= 0 && x <= 1 && y >= 0 && y <= 1 && z >= 0 && z <= 1;
        }, 64);
        assertEquals(7, result.size());
        assertTrue(calls[0] == visited.size());
    }

    @Test
    void logsBelowStartYAreIgnored() {
        Set<BlockPos> logs = new HashSet<>();
        logs.add(new BlockPos(0, 4, 0));
        logs.add(new BlockPos(0, 5, 0));
        logs.add(new BlockPos(0, 6, 0));
        List<BlockPos> result = ToolStatMath.collectTreeOffsets(0, 5, 0,
                (x, y, z) -> logs.contains(new BlockPos(x, y, z)), 64);
        assertEquals(1, result.size());
        assertEquals(new BlockPos(0, 6, 0), result.get(0));
    }

    @Test
    void singleAxisAndNegativeNeighborsAreDiscoveredWithoutOrigin() {
        Set<BlockPos> originOnlyY = new HashSet<>();
        originOnlyY.add(new BlockPos(5, 11, 5));
        assertEquals(originOnlyY, new HashSet<>(ToolStatMath.collectTreeOffsets(5, 10, 5,
                (x, y, z) -> originOnlyY.contains(new BlockPos(x, y, z)), 16)));

        Set<BlockPos> originOnlyX = new HashSet<>();
        originOnlyX.add(new BlockPos(6, 10, 5));
        assertEquals(originOnlyX, new HashSet<>(ToolStatMath.collectTreeOffsets(5, 10, 5,
                (x, y, z) -> originOnlyX.contains(new BlockPos(x, y, z)), 16)));

        Set<BlockPos> originOnlyZ = new HashSet<>();
        originOnlyZ.add(new BlockPos(5, 10, 6));
        assertEquals(originOnlyZ, new HashSet<>(ToolStatMath.collectTreeOffsets(5, 10, 5,
                (x, y, z) -> originOnlyZ.contains(new BlockPos(x, y, z)), 16)));

        Set<BlockPos> negDiag = new HashSet<>();
        negDiag.add(new BlockPos(4, 11, 4));
        assertEquals(negDiag, new HashSet<>(ToolStatMath.collectTreeOffsets(5, 10, 5,
                (x, y, z) -> negDiag.contains(new BlockPos(x, y, z)), 16)));
    }
}
