package gregtech.common.terminal2.game.pong;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PongGameTest {

    @Test
    void paddlesStayWithinThePlayfield() {
        PongGame game = new PongGame(new Random(1));
        for (int i = 0; i < 500; i++) {
            game.tick(1);
            assertTrue(game.getLeftPaddleY() >= PongGame.WALL_HEIGHT);
            assertTrue(game.getLeftPaddleY() + PongGame.PADDLE_HEIGHT <=
                    PongGame.HEIGHT - PongGame.WALL_HEIGHT);
            assertTrue(game.getRightPaddleY() >= PongGame.WALL_HEIGHT);
            assertTrue(game.getRightPaddleY() + PongGame.PADDLE_HEIGHT <=
                    PongGame.HEIGHT - PongGame.WALL_HEIGHT);
        }
        assertEquals(PongGame.WALL_HEIGHT, game.getLeftPaddleY(), 0.0001f);
    }

    @Test
    void ballScoresAfterLeavingThePlayfieldAndRespawnsCentered() {
        PongGame game = new PongGame(new Random(2));
        int ticks = 0;
        while (game.getLeftScore() + game.getRightScore() == 0 && ticks < 100000) {
            game.tick(0);
            assertTrue(game.getBallX() >= -PongGame.BALL_SIZE);
            assertTrue(game.getBallX() <= PongGame.WIDTH);
            assertTrue(game.getBallY() >= PongGame.WALL_HEIGHT - 0.001f);
            assertTrue(game.getBallY() + PongGame.BALL_SIZE <=
                    PongGame.HEIGHT - PongGame.WALL_HEIGHT + 0.001f);
            ticks++;
        }
        assertEquals(1, game.getLeftScore() + game.getRightScore());
        assertEquals(PongGame.WIDTH / 2f - PongGame.BALL_SIZE / 2f, game.getBallX(), 0.5f);
        assertEquals(PongGame.HEIGHT / 2f - PongGame.BALL_SIZE / 2f, game.getBallY(), 0.5f);
        assertTrue(game.getTheta() >= 0f);
        assertTrue(game.getTheta() < (float) (Math.PI * 2));
    }
}
