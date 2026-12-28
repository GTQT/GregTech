package gregtech.common.mui;

import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.drawable.ColorType;
import com.cleanroommc.modularui.drawable.Rectangle;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.utils.Alignment;

import static gregtech.api.util.GTUtility.gregtechId;

/** Flux Networks GUI textures (MIT, BloCamLimb). See META-INF/NOTICE. */
final class WirelessPanelTextures {

    static final int NETWORK_COLOR = 0xFF295E8A;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int NORMAL = 0xFF1C4160;
    private static final int DISABLED = 0xFF132D43;
    private static final ResourceLocation BUTTONS = texture("gui_button");
    private static final ResourceLocation BARS = texture("gui_bar");
    private static final ResourceLocation INVENTORY = texture("inventory_configuration");

    static final IDrawable BACKGROUND = IDrawable.of(
            sprite(texture("gui_default_background"), 0, 0, 256, 256, WHITE),
            sprite(texture("gui_default_frame"), 0, 0, 256, 256, NETWORK_COLOR))
            .asIcon().size(256).center();
    static final IDrawable BAR = sprite(BARS, 0, 0, 135, 12, NETWORK_COLOR);
    static final IDrawable FIELD = IDrawable.of(
            new Rectangle().color(0xFFB4B4B4).hollow(),
            new Rectangle().color(0x20000000));

    private static final IDrawable ROW = sprite(BARS, 0, 16, 146, 12, 0xFF1E4667);
    private static final IDrawable SELECTED_ROW = sprite(BARS, 0, 16, 146, 12, NETWORK_COLOR);
    private static final IDrawable BUTTON = new Rectangle().color(NORMAL).hollow();
    private static final IDrawable BUTTON_HOVER = new Rectangle().color(NETWORK_COLOR).hollow();
    private static final IDrawable BUTTON_DISABLED = new Rectangle().color(DISABLED).hollow();
    private static final IDrawable TOGGLE_ON = makeToggle(0, Alignment.CenterRight);
    private static final IDrawable TOGGLE_OFF = makeToggle(16, Alignment.CenterLeft);
    private static final IDrawable TOGGLE_HOVER = makeToggle(0, Alignment.CenterLeft);

    private static final IDrawable[][] TABS = {
            tabStates(0), tabStates(1), tabStates(2), tabStates(4), tabStates(6), tabStates(7)
    };
    private static final IDrawable[] HAND = inventoryStates(52, 80, 16, 16);
    private static final IDrawable[][] AREAS = {
            inventoryStates(0, 80, 52, 16),
            inventoryStates(0, 0, 112, 40),
            inventoryStates(112, 0, 112, 16),
            HAND, HAND
    };

    private WirelessPanelTextures() {}

    static IDrawable tab(int index, boolean active) {
        return TABS[index][active ? 1 : 0];
    }

    static IDrawable row(boolean selected) {
        return selected ? SELECTED_ROW : ROW;
    }

    static IDrawable inventory(int area, boolean active) {
        return AREAS[area][active ? 1 : 0];
    }

    static IDrawable toggle(boolean enabled, boolean hovered) {
        return enabled ? TOGGLE_ON : hovered ? TOGGLE_HOVER : TOGGLE_OFF;
    }

    static IDrawable button(boolean enabled, boolean hovered) {
        return !enabled ? BUTTON_DISABLED : hovered ? BUTTON_HOVER : BUTTON;
    }

    static int buttonColor(boolean enabled, boolean hovered) {
        return !enabled ? DISABLED : hovered ? NETWORK_COLOR : NORMAL;
    }

    private static IDrawable makeToggle(int u, Alignment alignment) {
        return IDrawable.of(sprite(BUTTONS, u, 32, 16, 8, WHITE),
                sprite(BUTTONS, u, 40, 8, 8, WHITE).asIcon().size(8).alignment(alignment));
    }

    private static IDrawable[] tabStates(int icon) {
        return new IDrawable[] {
                sprite(BUTTONS, icon * 16, 0, 16, 16, WHITE),
                sprite(BUTTONS, icon * 16, 16, 16, 16, WHITE)
        };
    }

    private static IDrawable[] inventoryStates(int u, int v, int width, int height) {
        return new IDrawable[] {
                sprite(INVENTORY, u, v, width, height, NETWORK_COLOR),
                sprite(INVENTORY, u, v + height, width, height, NETWORK_COLOR)
        };
    }

    private static ResourceLocation texture(String name) {
        return gregtechId("textures/gui/wireless/flux_style/" + name + ".png");
    }

    private static UITexture sprite(ResourceLocation image, int u, int v, int width, int height, int color) {
        // Flux's 512px images use a logical 256px sprite grid.
        // MUI 3.1.5 drops nonOpaque when withColorOverride copies a texture.
        return new UITexture(image, u / 256f, v / 256f, (u + width) / 256f, (v + height) / 256f,
                ColorType.DEFAULT, true) {

            @Override
            public void applyColor(int themeColor) {
                super.applyColor(color);
            }
        };
    }
}
