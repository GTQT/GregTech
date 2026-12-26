package gregtech.common.terminal2.game.pong;

import java.util.Random;

/**
 * Pure pong simulation for the terminal app. No Minecraft or UI dependencies.
 */
public final class PongGame {

    public static final int WIDTH = 330;
    public static final int HEIGHT = 222;
    public static final float BALL_SIZE = 8f;
    public static final float PADDLE_WIDTH = 4f;
    public static final float PADDLE_HEIGHT = 20f;
    public static final float WALL_HEIGHT = 10f;
    public static final float LEFT_PADDLE_X = 16f;
    public static final float RIGHT_PADDLE_X = WIDTH - 16f - PADDLE_WIDTH;

    private static final float BALL_SPEED = 2f;
    private static final float PADDLE_SPEED = 2f;
    private static final float MAX_BOUNCE_ANGLE = 0.6f;
    private static final float TWO_PI = (float) (Math.PI * 2);
    private static final int SUBSTEPS = 4;

    private final Random random;
    private float ballX;
    private float ballY;
    private float theta;
    private float leftPaddleY;
    private float rightPaddleY;
    private int leftScore;
    private int rightScore;
    private int timer;

    public PongGame() {
        this(new Random());
    }

    PongGame(Random random) {
        this.random = random;
        leftPaddleY = (HEIGHT - PADDLE_HEIGHT) / 2f;
        rightPaddleY = leftPaddleY;
        ballX = WIDTH / 2f - BALL_SIZE / 2f;
        ballY = HEIGHT / 2f - BALL_SIZE / 2f;
        theta = (random.nextBoolean() ? (float) Math.PI : (float) (Math.PI / 2)) + random.nextFloat() * 0.2f;
    }

    /**
     * Advances the game by one client tick.
     *
     * @param leftInput 0 = move down, 1 = move up, anything else = no input
     */
    public void tick(int leftInput) {
        timer++;
        leftPaddleY = movePaddle(leftPaddleY, leftInput);
        rightPaddleY = movePaddle(rightPaddleY, aiInput());
        moveBall();
    }

    private static float movePaddle(float y, int input) {
        if (input == 1) {
            y -= PADDLE_SPEED;
        } else if (input == 0) {
            y += PADDLE_SPEED;
        }
        return clamp(y, WALL_HEIGHT, HEIGHT - WALL_HEIGHT - PADDLE_HEIGHT);
    }

    private int aiInput() {
        if (timer % 3 == 0) {
            return -1;
        }
        float paddleCenter = rightPaddleY + PADDLE_HEIGHT / 2f;
        float target = (ballY + BALL_SIZE / 2f + 2f * paddleCenter) / 3f;
        if (target < paddleCenter) {
            return 1;
        }
        if (target > paddleCenter) {
            return 0;
        }
        return -1;
    }

    private void moveBall() {
        float deltaX = (float) Math.cos(theta) * BALL_SPEED;
        float deltaY = (float) Math.sin(theta) * BALL_SPEED;
        for (int i = 0; i < SUBSTEPS; i++) {
            ballX += deltaX / SUBSTEPS;
            ballY += deltaY / SUBSTEPS;
            bounceOffHorizontalWalls();
            bounceOffPaddle(LEFT_PADDLE_X, leftPaddleY, true);
            bounceOffPaddle(RIGHT_PADDLE_X, rightPaddleY, false);
        }
        if (ballX + BALL_SIZE < 0) {
            score(false);
        } else if (ballX > WIDTH) {
            score(true);
        }
    }

    private void bounceOffHorizontalWalls() {
        if (ballY < WALL_HEIGHT) {
            ballY = WALL_HEIGHT;
            theta = normalizeTheta(-theta);
        } else if (ballY + BALL_SIZE > HEIGHT - WALL_HEIGHT) {
            ballY = HEIGHT - WALL_HEIGHT - BALL_SIZE;
            theta = normalizeTheta(-theta);
        }
    }

    private void bounceOffPaddle(float paddleX, float paddleY, boolean leftPaddle) {
        boolean overlaps = ballX < paddleX + PADDLE_WIDTH && ballX + BALL_SIZE > paddleX &&
                ballY < paddleY + PADDLE_HEIGHT && ballY + BALL_SIZE > paddleY;
        if (!overlaps) {
            return;
        }
        ballX = leftPaddle ? paddleX + PADDLE_WIDTH : paddleX - BALL_SIZE;
        theta = (float) Math.PI - theta;
        float offset = clamp((ballY + BALL_SIZE / 2f - (paddleY + PADDLE_HEIGHT / 2f)) / (PADDLE_HEIGHT / 2f), -1f,
                1f);
        theta += (leftPaddle ? 1f : -1f) * offset * MAX_BOUNCE_ANGLE;
        theta = normalizeTheta(theta);
        steepenTheta();
    }

    private void steepenTheta() {
        float halfPi = (float) (Math.PI / 2);
        float threeHalfPi = halfPi * 3f;
        if (theta > halfPi - 0.5f && theta < halfPi + 0.5f) {
            theta = theta <= halfPi ? halfPi - 0.51f : halfPi + 0.51f;
        } else if (theta > threeHalfPi - 0.5f && theta < threeHalfPi + 0.5f) {
            theta = theta <= threeHalfPi ? threeHalfPi - 0.51f : threeHalfPi + 0.51f;
        }
    }

    private static float normalizeTheta(float theta) {
        theta %= TWO_PI;
        if (theta < 0) {
            theta += TWO_PI;
        }
        return theta;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private void score(boolean leftScored) {
        if (leftScored) {
            leftScore++;
        } else {
            rightScore++;
        }
        ballX = WIDTH / 2f - BALL_SIZE / 2f;
        ballY = HEIGHT / 2f - BALL_SIZE / 2f;
        theta = (leftScored ? 0f : (float) Math.PI) + random.nextFloat() * 0.2f;
    }

    public float getBallX() {
        return ballX;
    }

    public float getBallY() {
        return ballY;
    }

    public float getTheta() {
        return theta;
    }

    public float getLeftPaddleY() {
        return leftPaddleY;
    }

    public float getRightPaddleY() {
        return rightPaddleY;
    }

    public int getLeftScore() {
        return leftScore;
    }

    public int getRightScore() {
        return rightScore;
    }
}
