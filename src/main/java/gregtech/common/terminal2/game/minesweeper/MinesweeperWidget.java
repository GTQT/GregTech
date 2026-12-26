package gregtech.common.terminal2.game.minesweeper;

import gregtech.api.GTValues;
import gregtech.api.util.GTUtility;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.widget.Widget;

public class MinesweeperWidget extends Widget<MinesweeperWidget> implements Interactable {

    public static final int TILE = 16;

    private static final UITexture COVERED = UITexture
            .fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/covered.png"));
    private static final UITexture FLAG = UITexture
            .fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/flag.png"));
    private static final UITexture BOMB = UITexture
            .fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/bomb.png"));
    private static final UITexture[] NUMBERS = {
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/blank.png")),
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/1.png")),
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/2.png")),
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/3.png")),
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/4.png")),
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/5.png")),
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/6.png")),
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/7.png")),
            UITexture.fullImage(GTUtility.gregtechId("textures/gui/terminal/minesweeper/8.png"))
    };

    private final MinesweeperGame game;

    public MinesweeperWidget(MinesweeperGame game) {
        this.game = game;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (GTValues.isClientSide() && areAncestorsEnabled()) {
            game.tick();
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        MinesweeperBoard board = game.getBoard();
        for (int x = 0; x < board.getWidth(); x++) {
            for (int y = 0; y < board.getHeight(); y++) {
                tileDrawable(board, x, y).draw(x * TILE, y * TILE, TILE, TILE);
            }
        }
        if (board.isLost() || board.isWon()) {
            int width = getArea().width;
            int height = getArea().height;
            GuiDraw.drawRect(0, 0, width, height, 0xB0000000);
            WidgetTheme theme = widgetTheme.getTheme();
            IKey message = board.isLost() ?
                    IKey.lang("terminal.minesweeper.lose", game.getRestartSeconds()) :
                    IKey.lang("terminal.minesweeper.won", game.getTimerSeconds(), game.getRestartSeconds());
            message.draw(context, 0, height / 2 - 5, width, 10, theme);
        }
    }

    private static UITexture tileDrawable(MinesweeperBoard board, int x, int y) {
        if (board.isLost() && board.isMine(x, y)) {
            return BOMB;
        }
        if (board.isRevealed(x, y)) {
            return board.isMine(x, y) ? BOMB : NUMBERS[board.getAdjacentMines(x, y)];
        }
        if (board.isFlagged(x, y)) {
            return FLAG;
        }
        return COVERED;
    }

    @Override
    public Result onMousePressed(int mouseButton) {
        MinesweeperBoard board = game.getBoard();
        int x = getContext().getMouseX() / TILE;
        int y = getContext().getMouseY() / TILE;
        if (!board.isInside(x, y)) {
            return Result.IGNORE;
        }
        if (mouseButton == 0) {
            board.reveal(x, y);
        } else if (mouseButton == 1) {
            board.toggleFlag(x, y);
        } else {
            return Result.IGNORE;
        }
        return Result.SUCCESS;
    }
}
