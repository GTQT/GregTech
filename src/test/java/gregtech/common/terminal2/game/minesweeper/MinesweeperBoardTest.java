package gregtech.common.terminal2.game.minesweeper;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class MinesweeperBoardTest {

    @Test
    void firstRevealNeverHitsAMineAndRevealsTheCell() {
        MinesweeperBoard board = new MinesweeperBoard(20, 12, 40, new Random(42));
        assertTrue(board.reveal(10, 6));
        assertFalse(board.isMine(10, 6));
        assertTrue(board.isRevealed(10, 6));
        assertFalse(board.isLost());
        assertFalse(board.isWon());
    }

    @Test
    void flagsCanOnlyBePlacedOnUnrevealedCells() {
        MinesweeperBoard board = new MinesweeperBoard(20, 12, 40, new Random(7));
        assertTrue(board.reveal(0, 0));
        int[] hidden = findUnrevealed(board);
        assertNotNull(hidden);
        assertTrue(board.toggleFlag(hidden[0], hidden[1]));
        assertTrue(board.isFlagged(hidden[0], hidden[1]));
        assertEquals(1, board.getFlagsPlaced());
        assertFalse(board.reveal(hidden[0], hidden[1]));
        assertFalse(board.toggleFlag(0, 0));
        assertTrue(board.toggleFlag(hidden[0], hidden[1]));
        assertEquals(0, board.getFlagsPlaced());
    }

    @Test
    void revealingAMineLosesTheGameAndBlocksFurtherInput() {
        MinesweeperBoard board = new MinesweeperBoard(9, 9, 10, new Random(1));
        assertTrue(board.reveal(4, 4));
        int[] mine = findUnrevealedMine(board);
        assertNotNull(mine);
        assertTrue(board.reveal(mine[0], mine[1]));
        assertTrue(board.isLost());
        assertFalse(board.reveal(8, 7));
        assertFalse(board.toggleFlag(8, 7));
    }

    @Test
    void revealingAllSafeCellsWinsTheGame() {
        MinesweeperBoard board = new MinesweeperBoard(9, 9, 1, new Random(3));
        assertTrue(board.reveal(4, 4));
        for (int x = 0; x < board.getWidth(); x++) {
            for (int y = 0; y < board.getHeight(); y++) {
                if (!board.isMine(x, y)) {
                    board.reveal(x, y);
                }
            }
        }
        assertTrue(board.isWon());
        assertFalse(board.isLost());
        assertFalse(board.toggleFlag(0, 0));
    }

    @Test
    void resetClearsMinesFlagsAndOutcome() {
        MinesweeperBoard board = new MinesweeperBoard(9, 9, 10, new Random(1));
        board.reveal(4, 4);
        int[] mine = findUnrevealedMine(board);
        assertNotNull(mine);
        board.reveal(mine[0], mine[1]);
        assertTrue(board.isLost());
        board.reset();
        assertFalse(board.isLost());
        assertFalse(board.isWon());
        assertEquals(0, board.getFlagsPlaced());
        assertFalse(board.isRevealed(0, 0));
        assertTrue(board.reveal(0, 0));
        assertFalse(board.isMine(0, 0));
    }

    @Test
    void rejectsFirstRevealsThatCannotFitTheRequestedMines() {
        MinesweeperBoard board = new MinesweeperBoard(9, 9, 73, new Random(1));
        assertThrows(IllegalArgumentException.class, () -> board.reveal(0, 0));
    }

    private static int[] findUnrevealed(MinesweeperBoard board) {
        for (int x = 0; x < board.getWidth(); x++) {
            for (int y = 0; y < board.getHeight(); y++) {
                if (!board.isRevealed(x, y)) {
                    return new int[] { x, y };
                }
            }
        }
        return null;
    }

    private static int[] findUnrevealedMine(MinesweeperBoard board) {
        for (int x = 0; x < board.getWidth(); x++) {
            for (int y = 0; y < board.getHeight(); y++) {
                if (board.isMine(x, y) && !board.isRevealed(x, y)) {
                    return new int[] { x, y };
                }
            }
        }
        return null;
    }
}
