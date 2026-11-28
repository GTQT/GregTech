package gregtech.api.mui.widget;

import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.widgets.PageButton;
import com.cleanroommc.modularui.widgets.PagedWidget;

/**
 * 页签按钮：选中态也使用主题的全局颜色，而不是 toggleButton 主题的 selectedColor。
 *
 * <p>
 * ModularUI 的页签贴图是灰度的，绘制时按控件主题的 {@code color} 着色。选中的页签会取
 * {@code SelectableTheme.getSelected()}，也就是 toggleButton 主题的 {@code selectedColor}。
 * GT 的青铜/钢主题把 {@code selectedColor} 设为白色，因为它们的 toggleButton 贴图本身已经
 * 上过色；但页签用的是灰度贴图，于是蒸汽机器选中页签仍然是灰色，与青铜/钢面板不一致。
 *
 * <p>
 * 这里保留选中主题的其余属性（文字、图标颜色等），只把颜色换成主题的基础颜色。对于
 * {@code selectedColor} 与主题色相同的普通主题（例如 STANDARD），行为不变。
 */
public class GTPageButton extends PageButton {

    public GTPageButton(int index, PagedWidget.Controller controller) {
        super(index, controller);
    }

    @Override
    protected WidgetTheme getActiveWidgetTheme(WidgetThemeEntry<?> widgetTheme, boolean hover) {
        WidgetTheme base = widgetTheme.getTheme(hover);
        WidgetTheme active = super.getActiveWidgetTheme(widgetTheme, hover);
        if (active != base && active.getColor() != base.getColor()) {
            return new WidgetTheme(active.getDefaultWidth(), active.getDefaultHeight(), active.getBackground(),
                    base.getColor(), active.getTextColor(), active.getTextShadow(), active.getIconColor());
        }
        return active;
    }
}
