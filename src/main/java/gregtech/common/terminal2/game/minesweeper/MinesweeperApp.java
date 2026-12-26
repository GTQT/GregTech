package gregtech.common.terminal2.game.minesweeper;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.terminal2.ITerminalApp;
import gregtech.api.terminal2.Terminal2;
import gregtech.api.terminal2.Terminal2Theme;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.ParentWidget;

public class MinesweeperApp implements ITerminalApp {

    @Override
    public IWidget buildWidgets(HandGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings,
                                ModularPanel panel) {
        MinesweeperGame game = new MinesweeperGame();
        int boardWidth = MinesweeperGame.WIDTH * MinesweeperWidget.TILE;
        int boardHeight = MinesweeperGame.HEIGHT * MinesweeperWidget.TILE;

        return new ParentWidget<>()
                .sizeRel(1.0F)
                .background(Terminal2Theme.COLOR_BACKGROUND_1)
                .child(IKey.lang("terminal.minesweeper.flags", () -> new Object[] {
                        game.getBoard().getFlagsPlaced(), game.getBoard().getMineCount() })
                        .asWidget()
                        .pos(10, 12)
                        .size(130, 12)
                        .textAlign(Alignment.CenterLeft))
                .child(IKey.lang("terminal.minesweeper.time", () -> new Object[] { game.getTimerSeconds() })
                        .asWidget()
                        .pos(200, 12)
                        .size(130, 12)
                        .textAlign(Alignment.CenterRight))
                .child(new MinesweeperWidget(game)
                        .pos((Terminal2.SCREEN_WIDTH - boardWidth) / 2, 38)
                        .size(boardWidth, boardHeight));
    }

    @Override
    public IDrawable getIcon() {
        return GTGuiTextures.MINESWEEPER_APP_ICON;
    }
}
