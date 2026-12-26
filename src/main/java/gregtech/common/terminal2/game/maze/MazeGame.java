package gregtech.common.terminal2.game.maze;

import java.util.ArrayDeque;
import java.util.Random;

/**
 * Pure game state for Theseus's Escape. No Minecraft or UI dependencies.
 */
public final class MazeGame {

    public static final int START_SIZE = 9;
    public static final int DIR_LEFT = 0;
    public static final int DIR_RIGHT = 1;
    public static final int DIR_UP = 2;
    public static final int DIR_DOWN = 3;
    private static final float START_SPEED = 25f;

    public enum State {
        TITLE,
        PLAYING,
        PAUSED,
        DEAD
    }

    private final Random random;
    private final ArrayDeque<Integer> movementStore = new ArrayDeque<>();

    private State state = State.TITLE;
    private MazeBoard board;
    private int size = START_SIZE;
    private float speed = START_SPEED;
    private int timer;
    private int lastPlayerInput = -5;
    private int mazesSolved;
    private int playerX;
    private int playerY;
    private int enemyX = -100;
    private int enemyY = -100;

    public MazeGame() {
        this(new Random());
    }

    MazeGame(Random random) {
        this.random = random;
        this.board = new MazeBoard(size, random);
    }

    /**
     * Starts a new run from the title screen or retries after losing.
     */
    public void start() {
        if (state != State.TITLE && state != State.DEAD) {
            return;
        }
        size = START_SIZE;
        speed = START_SPEED;
        mazesSolved = 0;
        state = State.PLAYING;
        resetGame();
    }

    public void togglePause() {
        if (state == State.PLAYING) {
            state = State.PAUSED;
        } else if (state == State.PAUSED) {
            state = State.PLAYING;
        }
    }

    /**
     * Advances the game by one client tick.
     */
    public void tick() {
        if (state != State.PLAYING) {
            return;
        }
        timer++;
        if (enemyX < 0 && timer % (speed * size - 1f) < 1f) {
            enemyX = 0;
            enemyY = 0;
        } else if (timer % speed < 1f) {
            moveEnemy();
        }
        if (enemyX == playerX && enemyY == playerY) {
            state = State.DEAD;
        }
    }

    /**
     * Tries to move the player one cell in the given direction, or to finish the current maze.
     *
     * @return {@code true} when the player moved or finished the maze
     */
    public boolean attemptMove(int direction) {
        if (state != State.PLAYING || timer < lastPlayerInput + 2) {
            return false;
        }
        lastPlayerInput = timer;
        if (playerX == size - 1 && playerY == size - 1 && direction == DIR_DOWN) {
            mazesSolved++;
            speed *= 0.95f;
            if (mazesSolved % 4 == 0) {
                size += 2;
                speed *= 1.07f;
            }
            resetGame();
            return true;
        }
        int deltaX = 0;
        int deltaY = 0;
        if (direction == DIR_LEFT) {
            if (board.hasWall(playerX, playerY, false)) {
                return false;
            }
            deltaX = -1;
        } else if (direction == DIR_RIGHT) {
            if (board.hasWall(playerX + 1, playerY, false)) {
                return false;
            }
            deltaX = 1;
        } else if (direction == DIR_UP) {
            if (board.hasWall(playerX, playerY, true)) {
                return false;
            }
            deltaY = -1;
        } else if (direction == DIR_DOWN) {
            if (board.hasWall(playerX, playerY + 1, true)) {
                return false;
            }
            deltaY = 1;
        } else {
            throw new IllegalArgumentException("Unknown maze direction: " + direction);
        }
        playerX += deltaX;
        playerY += deltaY;
        int opposite = direction ^ 1;
        if (!movementStore.isEmpty() && movementStore.peekLast() == opposite) {
            movementStore.removeLast();
        } else {
            movementStore.addLast(direction);
        }
        return true;
    }

    private void moveEnemy() {
        if (enemyX < 0 || movementStore.isEmpty()) {
            return;
        }
        int direction = movementStore.removeFirst();
        if (direction == DIR_LEFT) {
            enemyX--;
        } else if (direction == DIR_RIGHT) {
            enemyX++;
        } else if (direction == DIR_UP) {
            enemyY--;
        } else {
            enemyY++;
        }
    }

    private void resetGame() {
        board = new MazeBoard(size, random);
        playerX = 0;
        playerY = 0;
        enemyX = -100;
        enemyY = -100;
        movementStore.clear();
        timer = 0;
        lastPlayerInput = -5;
    }

    public State getState() {
        return state;
    }

    public MazeBoard getBoard() {
        return board;
    }

    public int getMazesSolved() {
        return mazesSolved;
    }

    public int getPlayerX() {
        return playerX;
    }

    public int getPlayerY() {
        return playerY;
    }

    public int getEnemyX() {
        return enemyX;
    }

    public int getEnemyY() {
        return enemyY;
    }
}
