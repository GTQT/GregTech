package gregtech.common.mui.clipboard;

import gregtech.api.mui.factory.MetaItemGuiFactory;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntityClipboard;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.StringValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

public final class ClipboardEditor {

    private static final int INK = 0xFF1E1E1E;
    private static final UITexture BACKGROUND = UITexture.fullImage("gregtech", "gui/base/clipboard_background");
    private static final UITexture LINE = UITexture.builder().location("gregtech", "gui/widget/clipboard_text_box")
            .imageSize(9, 18).adaptable(1).build();
    private static final UITexture LEFT = UITexture.fullImage("gregtech", "gui/widget/left");
    private static final UITexture RIGHT = UITexture.fullImage("gregtech", "gui/widget/right");
    private static final UITexture[] CHECKS = new UITexture[4];

    static {
        ResourceLocation strip = new ResourceLocation("gregtech", "gui/widget/clipboard_button");
        for (int i = 0; i < CHECKS.length; i++) {
            CHECKS[i] = new UITexture(strip, 0, i / 4f, 1, (i + 1) / 4f, null);
        }
    }

    private final ClipboardSyncHandler sync;
    private final TextFieldWidget[] fields = new TextFieldWidget[ClipboardData.TASK_COUNT + 1];

    private ClipboardEditor(ClipboardSyncHandler sync) {
        this.sync = sync;
    }

    public static ModularPanel held(HandGuiData data, PanelSyncManager manager, UISettings settings) {
        ItemStack stack = data.getUsedItemStack();
        if (!manager.isClient()) {
            settings.canInteractWith(player -> player == data.getPlayer() && player.isEntityAlive() &&
                    !player.isSpectator() && data.getUsedItemStack() == stack &&
                    MetaItems.CLIPBOARD.isItemEqual(stack) &&
                    MetaItemGuiFactory.INSTANCE.canInteractWith(player, data));
        }
        return new ClipboardEditor(new ClipboardSyncHandler(stack, null)).build(manager);
    }

    public static ModularPanel placed(MetaTileEntityClipboard tile, PosGuiData data, PanelSyncManager manager,
                                      UISettings settings) {
        ItemStack stack = tile.getClipboard();
        if (!manager.isClient()) {
            settings.canInteractWith(player -> player == data.getPlayer() && tile.canEdit(player) &&
                    tile.getClipboard() == stack);
        }
        return new ClipboardEditor(new ClipboardSyncHandler(stack, tile)).build(manager);
    }

    private ModularPanel build(PanelSyncManager manager) {
        manager.syncValue("clipboard", sync);
        ModularPanel panel = ModularPanel.defaultPanel("clipboard", 186, 263)
                .background(BACKGROUND).disableHoverThemeBackground(true);
        panel.child(field(0, 28, 28, 130, ClipboardData.TITLE_LIMIT).setTextAlignment(Alignment.Center));
        for (int i = 0; i < ClipboardData.TASK_COUNT; i++) {
            int row = i;
            panel.child(new ButtonWidget<>()
                    .pos(14, 55 + 22 * i).size(ClipboardLayout.CHECK_SIZE)
                    .background(new DynamicDrawable(() -> CHECKS[sync.button(row)]))
                    .disableHoverThemeBackground(true)
                    .onMousePressed(button -> {
                        if (!sync.editable() || (button != 0 && button != 1)) return false;
                        flushFocus();
                        sync.cycle(row, button == 0 ? 1 : -1);
                        return true;
                    }));
            panel.child(field(i + 1, 32, 58 + 22 * i, 140, ClipboardData.TASK_LIMIT));
        }
        panel.child(arrow(38, LEFT, -1));
        panel.child(arrow(132, RIGHT, 1));
        panel.child(IKey.dynamic(sync::pageNumber).color(INK).asWidget()
                .pos(54, 231).size(78, 16).alignment(Alignment.Center));
        if (manager.isClient()) {
            for (TextFieldWidget field : fields) field.setEnabled(false);
            sync.onReset(this::resetFields);
            panel.onCloseAction(this::flushFocus);
        }
        return panel;
    }

    private TextFieldWidget field(int index, int x, int y, int width, int limit) {
        TextFieldWidget field = new TextFieldWidget().pos(x, y).size(width, 12).padding(2, 0)
                .background(LINE).disableHoverThemeBackground(true).setMaxLength(limit).setTextColor(INK)
                .value(new StringValue.Dynamic(() -> sync.text(index), value -> sync.commit(index, value)));
        fields[index] = field;
        return field;
    }

    private ButtonWidget<?> arrow(int x, UITexture icon, int direction) {
        return new ButtonWidget<>().pos(x, 231).size(ClipboardLayout.ARROW_SIZE)
                .background(icon).disableHoverThemeBackground(true)
                .onMousePressed(button -> {
                    if (button != 0 || !sync.editable()) return false;
                    flushFocus();
                    sync.turn(direction * (Interactable.hasShiftDown() ? 10 : 1));
                    if (!sync.editable()) {
                        for (TextFieldWidget field : fields) field.setEnabled(false);
                    }
                    return true;
                });
    }

    @SideOnly(Side.CLIENT)
    private void flushFocus() {
        for (int i = 0; i < fields.length; i++) {
            TextFieldWidget field = fields[i];
            if (field.isValid() && field.isFocused()) {
                sync.commit(i, field.getText());
                field.getContext().removeFocus();
                return;
            }
        }
    }

    @SideOnly(Side.CLIENT)
    private void resetFields() {
        for (int i = 0; i < fields.length; i++) {
            TextFieldWidget field = fields[i];
            if (field.isValid() && field.isFocused()) field.getContext().removeFocus();
            field.setText(sync.text(i));
            field.setEnabled(true);
        }
    }
}
