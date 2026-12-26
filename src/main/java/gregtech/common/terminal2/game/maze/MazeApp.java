package gregtech.common.terminal2.game.maze;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.terminal2.ITerminalApp;
import gregtech.api.terminal2.Terminal2;
import gregtech.api.terminal2.Terminal2Theme;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.ParentWidget;

public class MazeApp implements ITerminalApp {

    @Override
    public IWidget buildWidgets(HandGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings,
                                ModularPanel panel) {
        return new ParentWidget<>()
                .sizeRel(1.0F)
                .background(Terminal2Theme.COLOR_BACKGROUND_1)
                .child(new MazeWidget(new MazeGame()).size(Terminal2.SCREEN_WIDTH, Terminal2.SCREEN_HEIGHT));
    }

    @Override
    public IDrawable getIcon() {
        return GTGuiTextures.MAZE_APP_ICON;
    }
}
