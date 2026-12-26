package gregtech.common.terminal2.game.minesweeper;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MinesweeperGameTest {

    @Test
    void timerAdvancesWhileTheBoardIsActive() {
        MinesweeperGame game = new MinesweeperGame(new Random(1));
        for (int i = 0; i < 100; i++) {
            game.tick();
        }
        assertEquals(5, game.getTimerSeconds());
    }

    @Test
    void countdownRestartsTheBoardAfterAWin() {
        MinesweeperGame game = new MinesweeperGame(new Random(5));
        for (int i = 0; i < 40; i++) {
            game.tick();
        }
        MinesweeperBoard board = game.getBoard();
        board.reveal(0, 0);
        for (int x = 0; x < board.getWidth(); x++) {
            for (int y = 0; y < board.getHeight(); y++) {
                if (!board.isMine(x, y)) {
                    board.reveal(x, y);
                }
            }
        }
        assertTrue(board.isWon());
        assertEquals(2, game.getTimerSeconds());

        for (int i = 0; i < 100; i++) {
            game.tick();
        }
        assertFalse(game.getBoard().isWon());
        assertEquals(0, game.getTimerSeconds());
        assertEquals(5, game.getRestartSeconds());
    }
}
