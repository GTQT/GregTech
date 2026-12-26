package gregtech.common.terminal2.game.minesweeper;

import java.util.Random;

/**
 * Timed wrapper around {@link MinesweeperBoard} for the terminal app. Pure logic, no UI dependencies.
 */
public final class MinesweeperGame {

    public static final int WIDTH = 20;
    public static final int HEIGHT = 12;
    public static final int MINES = 40;
    private static final int RESTART_DELAY_TICKS = 100;

    private final MinesweeperBoard board;
    private int timerTicks;
    private int restartTicks = RESTART_DELAY_TICKS;

    public MinesweeperGame() {
        this(new Random());
    }

    MinesweeperGame(Random random) {
        this.board = new MinesweeperBoard(WIDTH, HEIGHT, MINES, random);
    }

    public MinesweeperBoard getBoard() {
        return board;
    }

    public int getTimerSeconds() {
        return timerTicks / 20;
    }

    public int getRestartSeconds() {
        return Math.max(0, restartTicks) / 20;
    }

    /**
     * Advances the game by one client tick.
     */
    public void tick() {
        if (board.isLost() || board.isWon()) {
            if (--restartTicks <= 0) {
                restart();
            }
        } else {
            timerTicks++;
        }
    }

    private void restart() {
        board.reset();
        timerTicks = 0;
        restartTicks = RESTART_DELAY_TICKS;
    }
}
