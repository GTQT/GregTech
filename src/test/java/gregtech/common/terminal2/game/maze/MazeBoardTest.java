package gregtech.common.terminal2.game.maze;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MazeBoardTest {

    @Test
    void everyCellIsReachableForMultipleSeeds() {
        for (long seed = 0; seed < 20; seed++) {
            MazeBoard board = new MazeBoard(9, new Random(seed));
            assertTrue(allCellsReachable(board));
        }
    }

    @Test
    void outerBoundariesAreClosed() {
        MazeBoard board = new MazeBoard(9, new Random(7));
        for (int i = 0; i < board.getSize(); i++) {
            assertTrue(board.hasWall(i, 0, true));
            assertTrue(board.hasWall(0, i, false));
            assertTrue(board.hasWall(i, board.getSize(), true));
            assertTrue(board.hasWall(board.getSize(), i, false));
        }
        assertTrue(board.hasWall(-1, 0, true));
        assertTrue(board.hasWall(0, -1, false));
    }

    @Test
    void rejectsTooSmallMazes() {
        assertThrows(IllegalArgumentException.class, () -> new MazeBoard(1, new Random(1)));
    }

    private static boolean allCellsReachable(MazeBoard board) {
        int size = board.getSize();
        boolean[][] visited = new boolean[size][size];
        Deque<int[]> queue = new ArrayDeque<>();
        visited[0][0] = true;
        queue.add(new int[] { 0, 0 });
        int reached = 0;
        while (!queue.isEmpty()) {
            int[] cell = queue.poll();
            int x = cell[0];
            int y = cell[1];
            reached++;
            if (!board.hasWall(x, y, false) && !visited[x - 1][y]) {
                visited[x - 1][y] = true;
                queue.add(new int[] { x - 1, y });
            }
            if (!board.hasWall(x + 1, y, false) && !visited[x + 1][y]) {
                visited[x + 1][y] = true;
                queue.add(new int[] { x + 1, y });
            }
            if (!board.hasWall(x, y, true) && !visited[x][y - 1]) {
                visited[x][y - 1] = true;
                queue.add(new int[] { x, y - 1 });
            }
            if (!board.hasWall(x, y + 1, true) && !visited[x][y + 1]) {
                visited[x][y + 1] = true;
                queue.add(new int[] { x, y + 1 });
            }
        }
        return reached == size * size;
    }
}
