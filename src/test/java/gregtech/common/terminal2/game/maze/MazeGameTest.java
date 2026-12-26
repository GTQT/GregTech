package gregtech.common.terminal2.game.maze;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MazeGameTest {

    @Test
    void startsAtTitleAndEntersPlayingOnStart() {
        MazeGame game = new MazeGame(new Random(1));
        assertEquals(MazeGame.State.TITLE, game.getState());
        game.start();
        assertEquals(MazeGame.State.PLAYING, game.getState());
        assertEquals(0, game.getPlayerX());
        assertEquals(0, game.getPlayerY());
        assertEquals(0, game.getMazesSolved());
        assertEquals(MazeGame.START_SIZE, game.getBoard().getSize());
    }

    @Test
    void wallsBlockMovementUntilTheRateLimitExpires() {
        MazeGame game = new MazeGame(new Random(2));
        game.start();
        assertTrue(game.getBoard().hasWall(0, 0, true));
        assertFalse(game.attemptMove(MazeGame.DIR_UP));
        game.tick();
        game.tick();

        int direction = findOpenDirection(game);
        assertTrue(game.attemptMove(direction));
        assertFalse(game.attemptMove(direction ^ 1));
        game.tick();
        game.tick();
        assertTrue(game.attemptMove(direction ^ 1));
        assertEquals(0, game.getPlayerX());
        assertEquals(0, game.getPlayerY());
    }

    @Test
    void pauseTogglesOnlyBetweenPlayingAndPaused() {
        MazeGame game = new MazeGame(new Random(3));
        game.togglePause();
        assertEquals(MazeGame.State.TITLE, game.getState());
        game.start();
        game.togglePause();
        assertEquals(MazeGame.State.PAUSED, game.getState());
        game.tick();
        game.togglePause();
        assertEquals(MazeGame.State.PLAYING, game.getState());
    }

    @Test
    void enemyCatchesStationaryPlayerAfterSpawnCountdown() {
        MazeGame game = new MazeGame(new Random(4));
        game.start();
        for (int i = 0; i < 224; i++) {
            game.tick();
        }
        assertEquals(MazeGame.State.DEAD, game.getState());
        assertEquals(0, game.getEnemyX());
        assertEquals(0, game.getEnemyY());
    }

    private static int findOpenDirection(MazeGame game) {
        MazeBoard board = game.getBoard();
        if (!board.hasWall(1, 0, false)) {
            return MazeGame.DIR_RIGHT;
        }
        assertFalse(board.hasWall(0, 1, true));
        return MazeGame.DIR_DOWN;
    }
}
