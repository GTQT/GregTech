package gregtech.common.terminal2.game.maze;

import gregtech.api.GTValues;
import gregtech.client.utils.ClientKeyCodes;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.widget.Widget;

public class MazeWidget extends Widget<MazeWidget> implements Interactable {

    private static final int TILE = 10;
    private static final int BUTTON_WIDTH = 70;
    private static final int BUTTON_HEIGHT = 20;
    private static final int WALL_COLOR = 0xFFFFFFFF;
    private static final int PLAYER_COLOR = 0xFFAAAAFF;
    private static final int ENEMY_COLOR = 0xFFFFAAAA;
    private static final int OVERLAY_COLOR = 0x90000000;
    private static final int BUTTON_COLOR = 0xFF2F5D50;
    private static final int BUTTON_HOVER_COLOR = 0xFF3F7A68;

    private final MazeGame game;
    private boolean pauseHeld;

    public MazeWidget(MazeGame game) {
        this.game = game;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!GTValues.isClientSide() || !areAncestorsEnabled()) {
            return;
        }
        boolean pauseDown = Interactable.isKeyPressed(ClientKeyCodes.PAUSE);
        if (pauseDown && !pauseHeld) {
            game.togglePause();
        }
        pauseHeld = pauseDown;
        if (game.getState() == MazeGame.State.PLAYING) {
            boolean left = Interactable.isKeyPressed(ClientKeyCodes.LEFT);
            boolean right = Interactable.isKeyPressed(ClientKeyCodes.RIGHT);
            boolean up = Interactable.isKeyPressed(ClientKeyCodes.UP);
            boolean down = Interactable.isKeyPressed(ClientKeyCodes.DOWN);
            if (left != right) {
                game.attemptMove(left ? MazeGame.DIR_LEFT : MazeGame.DIR_RIGHT);
            }
            if (up != down) {
                game.attemptMove(up ? MazeGame.DIR_UP : MazeGame.DIR_DOWN);
            }
            game.tick();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        WidgetTheme theme = widgetTheme.getTheme();
        int width = getArea().width;
        int height = getArea().height;
        switch (game.getState()) {
            case TITLE:
                drawCentered(context, IKey.lang("terminal.maze.title"), 70, width, theme);
                drawButton(context, IKey.lang("terminal.maze.play"), width, height, theme);
                break;
            case PLAYING:
                drawMaze(width, height);
                break;
            case PAUSED:
                drawMaze(width, height);
                GuiDraw.drawRect(0, 0, width, height, OVERLAY_COLOR);
                drawCentered(context, IKey.lang("terminal.maze.pause"), 90, width, theme);
                drawButton(context, IKey.lang("terminal.maze.continue"), width, height, theme);
                break;
            case DEAD:
                drawMaze(width, height);
                GuiDraw.drawRect(0, 0, width, height, OVERLAY_COLOR);
                drawCentered(context, IKey.lang("terminal.maze.death.1"), 75, width, theme);
                drawCentered(context, IKey.lang("terminal.maze.death.2", game.getMazesSolved()), 90, width, theme);
                drawCentered(context, IKey.lang("terminal.maze.death.3"), 105, width, theme);
                drawButton(context, IKey.lang("terminal.maze.retry"), width, height, theme);
                break;
            default:
                break;
        }
    }

    @SideOnly(Side.CLIENT)
    private void drawButton(ModularGuiContext context, IKey label, int width, int height, WidgetTheme theme) {
        int x = buttonX(width);
        int y = buttonY(height);
        boolean hovered = isMouseOverButton(context.getMouseX(), context.getMouseY(), width, height);
        GuiDraw.drawRect(x, y, BUTTON_WIDTH, BUTTON_HEIGHT, hovered ? BUTTON_HOVER_COLOR : BUTTON_COLOR);
        label.draw(context, x, y, BUTTON_WIDTH, BUTTON_HEIGHT, theme);
    }

    @SideOnly(Side.CLIENT)
    private static void drawCentered(ModularGuiContext context, IKey key, int y, int width, WidgetTheme theme) {
        key.draw(context, 0, y, width, 10, theme);
    }

    @SideOnly(Side.CLIENT)
    private void drawMaze(int width, int height) {
        MazeBoard board = game.getBoard();
        int size = board.getSize();
        int originX = (width - size * TILE) / 2;
        int originY = (height - size * TILE) / 2;
        GuiDraw.drawRect(originX - 2, originY - 2, size * TILE + 4, 2, WALL_COLOR);
        GuiDraw.drawRect(originX - 2, originY + size * TILE, size * TILE + 4, 2, WALL_COLOR);
        GuiDraw.drawRect(originX - 2, originY, 2, size * TILE, WALL_COLOR);
        GuiDraw.drawRect(originX + size * TILE, originY, 2, size * TILE, WALL_COLOR);
        for (int x = 1; x < size; x++) {
            for (int y = 0; y < size; y++) {
                if (board.hasWall(x, y, false)) {
                    GuiDraw.drawRect(originX + x * TILE - 1, originY + y * TILE, 2, TILE, WALL_COLOR);
                }
            }
        }
        for (int y = 1; y < size; y++) {
            for (int x = 0; x < size; x++) {
                if (board.hasWall(x, y, true)) {
                    GuiDraw.drawRect(originX + x * TILE, originY + y * TILE - 1, TILE, 2, WALL_COLOR);
                }
            }
        }
        GuiDraw.drawRect(originX + game.getPlayerX() * TILE + 1, originY + game.getPlayerY() * TILE + 1, TILE - 2,
                TILE - 2, PLAYER_COLOR);
        if (game.getEnemyX() >= 0) {
            GuiDraw.drawRect(originX + game.getEnemyX() * TILE + 1, originY + game.getEnemyY() * TILE + 1, TILE - 2,
                    TILE - 2, ENEMY_COLOR);
        }
    }

    @Override
    public Result onMousePressed(int mouseButton) {
        if (mouseButton != 0) {
            return Result.IGNORE;
        }
        int width = getArea().width;
        int height = getArea().height;
        if (!isMouseOverButton(getContext().getMouseX(), getContext().getMouseY(), width, height)) {
            return Result.IGNORE;
        }
        if (game.getState() == MazeGame.State.TITLE || game.getState() == MazeGame.State.DEAD) {
            game.start();
            return Result.SUCCESS;
        }
        if (game.getState() == MazeGame.State.PAUSED) {
            game.togglePause();
            return Result.SUCCESS;
        }
        return Result.IGNORE;
    }

    private static int buttonX(int width) {
        return (width - BUTTON_WIDTH) / 2;
    }

    private static int buttonY(int height) {
        return height / 2 + 20;
    }

    private static boolean isMouseOverButton(int mouseX, int mouseY, int width, int height) {
        int x = buttonX(width);
        int y = buttonY(height);
        return mouseX >= x && mouseX < x + BUTTON_WIDTH && mouseY >= y && mouseY < y + BUTTON_HEIGHT;
    }
}
