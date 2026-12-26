package gregtech.common.terminal2.game.maze;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Pure maze layout for the terminal maze app. Generates a perfect maze (every cell reachable exactly one way) using a
 * randomized depth-first search.
 */
public final class MazeBoard {

    private static final int DIRECTION_LEFT = 0;
    private static final int DIRECTION_RIGHT = 1;
    private static final int DIRECTION_UP = 2;
    private static final int DIRECTION_DOWN = 3;

    private final int size;
    private final boolean[][] topWalls;
    private final boolean[][] leftWalls;

    public MazeBoard(int size, Random random) {
        if (size < 2) {
            throw new IllegalArgumentException("Maze size must be at least 2: " + size);
        }
        this.size = size;
        this.topWalls = new boolean[size][size];
        this.leftWalls = new boolean[size][size];
        generate(random);
    }

    public int getSize() {
        return size;
    }

    /**
     * @param top {@code true} for the top edge of the cell, {@code false} for its left edge
     * @return {@code true} when the edge has a wall (out of bounds always has a wall)
     */
    public boolean hasWall(int x, int y, boolean top) {
        if (x < 0 || y < 0 || x >= size || y >= size) {
            return true;
        }
        if (top) {
            return y == 0 || topWalls[x][y];
        }
        return x == 0 || leftWalls[x][y];
    }

    private void generate(Random random) {
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                topWalls[x][y] = true;
                leftWalls[x][y] = true;
            }
        }
        boolean[][] visited = new boolean[size][size];
        Deque<int[]> stack = new ArrayDeque<>();
        int startX = random.nextInt(size);
        int startY = random.nextInt(size);
        visited[startX][startY] = true;
        stack.push(new int[] { startX, startY });
        while (!stack.isEmpty()) {
            int[] current = stack.peek();
            int x = current[0];
            int y = current[1];
            List<Integer> directions = new ArrayList<>(4);
            if (x > 0 && !visited[x - 1][y]) {
                directions.add(DIRECTION_LEFT);
            }
            if (x < size - 1 && !visited[x + 1][y]) {
                directions.add(DIRECTION_RIGHT);
            }
            if (y > 0 && !visited[x][y - 1]) {
                directions.add(DIRECTION_UP);
            }
            if (y < size - 1 && !visited[x][y + 1]) {
                directions.add(DIRECTION_DOWN);
            }
            if (directions.isEmpty()) {
                stack.pop();
                continue;
            }
            int direction = directions.get(random.nextInt(directions.size()));
            if (direction == DIRECTION_LEFT) {
                leftWalls[x][y] = false;
                visited[x - 1][y] = true;
                stack.push(new int[] { x - 1, y });
            } else if (direction == DIRECTION_RIGHT) {
                leftWalls[x + 1][y] = false;
                visited[x + 1][y] = true;
                stack.push(new int[] { x + 1, y });
            } else if (direction == DIRECTION_UP) {
                topWalls[x][y] = false;
                visited[x][y - 1] = true;
                stack.push(new int[] { x, y - 1 });
            } else {
                topWalls[x][y + 1] = false;
                visited[x][y + 1] = true;
                stack.push(new int[] { x, y + 1 });
            }
        }
    }
}
