package gregtech.common.terminal2.game.minesweeper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Pure minefield state for the terminal minesweeper app. No Minecraft or UI dependencies, so it can be unit tested
 * directly.
 */
public final class MinesweeperBoard {

    private final int width;
    private final int height;
    private final int mineCount;
    private final Random random;

    private final boolean[][] mines;
    private final boolean[][] flagged;
    private final boolean[][] revealed;
    private final int[][] adjacentMines;

    private boolean prepared;
    private boolean lost;
    private boolean won;
    private int flagsPlaced;
    private int revealedCount;

    public MinesweeperBoard(int width, int height, int mineCount, Random random) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Board size must be positive: " + width + "x" + height);
        }
        if (mineCount < 0) {
            throw new IllegalArgumentException("Mine count must not be negative: " + mineCount);
        }
        this.width = width;
        this.height = height;
        this.mineCount = mineCount;
        this.random = random;
        this.mines = new boolean[width][height];
        this.flagged = new boolean[width][height];
        this.revealed = new boolean[width][height];
        this.adjacentMines = new int[width][height];
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getMineCount() {
        return mineCount;
    }

    public int getFlagsPlaced() {
        return flagsPlaced;
    }

    public boolean isLost() {
        return lost;
    }

    public boolean isWon() {
        return won;
    }

    public boolean isInside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    public boolean isMine(int x, int y) {
        return isInside(x, y) && mines[x][y];
    }

    public boolean isFlagged(int x, int y) {
        return isInside(x, y) && flagged[x][y];
    }

    public boolean isRevealed(int x, int y) {
        return isInside(x, y) && revealed[x][y];
    }

    public int getAdjacentMines(int x, int y) {
        return isInside(x, y) ? adjacentMines[x][y] : 0;
    }

    public void reset() {
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                mines[x][y] = false;
                flagged[x][y] = false;
                revealed[x][y] = false;
                adjacentMines[x][y] = 0;
            }
        }
        prepared = false;
        lost = false;
        won = false;
        flagsPlaced = 0;
        revealedCount = 0;
    }

    /**
     * Reveals a cell. Returns {@code true} when the board state changed.
     */
    public boolean reveal(int x, int y) {
        if (lost || won || !isInside(x, y) || revealed[x][y] || flagged[x][y]) {
            return false;
        }
        if (!prepared) {
            prepare(x, y);
        }
        if (mines[x][y]) {
            revealed[x][y] = true;
            lost = true;
            return true;
        }
        revealConnectedSafeCells(x, y);
        if (revealedCount == width * height - mineCount) {
            won = true;
        }
        return true;
    }

    /**
     * Toggles a flag on an unrevealed cell. Returns {@code true} when the flag state changed.
     */
    public boolean toggleFlag(int x, int y) {
        if (lost || won || !isInside(x, y) || revealed[x][y]) {
            return false;
        }
        flagged[x][y] = !flagged[x][y];
        flagsPlaced += flagged[x][y] ? 1 : -1;
        return true;
    }

    private void prepare(int startX, int startY) {
        List<Integer> candidates = new ArrayList<>();
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (!isInSafeZone(x, y, startX, startY)) {
                    candidates.add(x * height + y);
                }
            }
        }
        if (candidates.size() < mineCount) {
            throw new IllegalArgumentException("Cannot place " + mineCount + " mines in the remaining " +
                    candidates.size() + " cells of a " + width + "x" + height + " board");
        }
        Collections.shuffle(candidates, random);
        for (int i = 0; i < mineCount; i++) {
            int index = candidates.get(i);
            mines[index / height][index % height] = true;
        }
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                if (mines[x][y]) {
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dy = -1; dy <= 1; dy++) {
                            int nx = x + dx;
                            int ny = y + dy;
                            if (isInside(nx, ny) && !(dx == 0 && dy == 0)) {
                                adjacentMines[nx][ny]++;
                            }
                        }
                    }
                }
            }
        }
        prepared = true;
    }

    private static boolean isInSafeZone(int x, int y, int startX, int startY) {
        return Math.abs(x - startX) < 3 && Math.abs(y - startY) < 3;
    }

    private void revealConnectedSafeCells(int startX, int startY) {
        Deque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[] { startX, startY });
        while (!queue.isEmpty()) {
            int[] cell = queue.poll();
            int x = cell[0];
            int y = cell[1];
            if (!isInside(x, y) || revealed[x][y] || flagged[x][y]) {
                continue;
            }
            revealed[x][y] = true;
            revealedCount++;
            if (adjacentMines[x][y] != 0) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    int nx = x + dx;
                    int ny = y + dy;
                    if ((dx != 0 || dy != 0) && isInside(nx, ny) && !revealed[nx][ny] && !flagged[nx][ny]) {
                        queue.add(new int[] { nx, ny });
                    }
                }
            }
        }
    }
}
