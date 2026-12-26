package gregtech.common.terminal2.calculator;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.terminal2.ITerminalApp;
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
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.TextWidget;
import com.cleanroommc.modularui.widgets.layout.Grid;

import java.util.ArrayList;
import java.util.List;

public class CalculatorApp implements ITerminalApp {

    private static final String[][] KEY_ROWS = {
            { "C", "(", ")", "/" },
            { "7", "8", "9", "*" },
            { "4", "5", "6", "-" },
            { "1", "2", "3", "+" },
            { "0", ".", "<", "=" }
    };

    @Override
    public IWidget buildWidgets(HandGuiData guiData, PanelSyncManager guiSyncManager, UISettings settings,
                                ModularPanel panel) {
        Calculator calculator = new Calculator();
        IKey displayKey = IKey.dynamicKey(() -> calculator.isError() ?
                IKey.lang("terminal.calculator.error") :
                IKey.str(calculator.getDisplay()));

        List<List<IWidget>> rows = new ArrayList<>(KEY_ROWS.length);
        for (String[] keyRow : KEY_ROWS) {
            List<IWidget> row = new ArrayList<>(keyRow.length);
            for (String key : keyRow) {
                row.add(new ButtonWidget<>()
                        .overlay(IKey.str(key))
                        .size(50, 30)
                        .onMousePressed(button -> {
                            calculator.press(key.charAt(0));
                            return true;
                        }));
            }
            rows.add(row);
        }
        Grid grid = new Grid()
                .pos(58, 52)
                .size(224, 180)
                .minElementMargin(3)
                .minColWidth(50)
                .minRowHeight(30)
                .matrix(rows);

        TextWidget<?> display = displayKey.asWidget();
        display.pos(20, 14)
                .size(300, 28)
                .background(Terminal2Theme.COLOR_BACKGROUND_2)
                .textAlign(Alignment.CenterRight);

        return new ParentWidget<>()
                .sizeRel(1.0F)
                .background(Terminal2Theme.COLOR_BACKGROUND_1)
                .child(display)
                .child(grid);
    }

    @Override
    public IDrawable getIcon() {
        return GTGuiTextures.CALCULATOR_APP_ICON;
    }
}
