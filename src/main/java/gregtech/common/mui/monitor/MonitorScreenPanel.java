package gregtech.common.mui.monitor;

import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.util.FacingPos;
import gregtech.client.renderer.monitor.MonitorScreenRenderer;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;

import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Platform;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.slot.ItemSlot;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import java.util.function.Supplier;

import static gregtech.common.mui.monitor.PluginEditor.button;

public final class MonitorScreenPanel {

    private MonitorScreenPanel() {}

    public static ModularPanel build(MetaTileEntityMonitorScreen screen, PanelSyncManager manager, UISettings settings) {
        if (!manager.isClient()) settings.canInteractWith(screen::canEditScreen);
        ModularPanel panel = ModularPanel.defaultPanel("monitor_screen", 316, 234);
        MonitorScreenSync controls = new MonitorScreenSync(screen);
        manager.syncValue("screen_controls", controls);
        PluginSyncHandler plugins = PluginSyncHandler.installed(screen, manager, panel);

        panel.child(IKey.lang("gregtech.machine.monitor_screen.name").asWidget().pos(8, 11));
        panel.child(button(110, 6, 52, IKey.lang("monitor.gui.title.back"), () -> controls.back()));
        counter(panel, 31, IKey.lang("monitor.gui.title.scale"), () -> Float.toString(screen.scale),
                () -> controls.scale(-1, Interactable.hasShiftDown()),
                () -> controls.scale(1, Interactable.hasShiftDown()));
        counter(panel, 55, IKey.lang("monitor.gui.title.slot"), () -> Integer.toString(screen.slot),
                () -> controls.slot(-1), () -> controls.slot(1));
        panel.child(IKey.lang("monitor.gui.title.argb").asWidget().pos(9, 84));
        panel.child(PluginEditor.color(62, 79, 18, () -> screen.frameColor, argb -> controls.color(argb)));
        panel.child(IKey.lang("monitor.gui.title.plugin").asWidget().pos(9, 112));
        panel.child(new ItemSlot().slot(pluginSlot(screen, plugins)).pos(62, 107).disableHoverThemeBackground(true));
        panel.child(button(87, 107, 75, IKey.lang("monitor.gui.title.config"), () -> plugins.open())
                .setEnabledIf(widget -> plugins.isAvailable()));

        for (CoverDigitalInterface.MODE mode : CoverDigitalInterface.MODE.VALUES) {
            panel.child(new ButtonWidget<>().pos(173 + mode.ordinal() * 28, 6).size(22)
                    .background(new DynamicDrawable(() -> mode.getOverlay(screen.mode == mode)))
                    .disableHoverThemeBackground(true).tooltipAutoUpdate(true)
                    .tooltipBuilder(tip -> tip.add(mode.getLangKey(screen.mode == mode)))
                    .onMousePressed(mouse -> {
                        if (mouse != 0) return false;
                        controls.mode(mode);
                        return true;
                    }));
        }
        for (int i = 0; i < MonitorScreenSync.ROWS; i++) {
            int row = i;
            panel.child(button(171, 31 + i * 19, 137, IKey.dynamic(() -> describe(controls.row(row), screen.coverPos)),
                    () -> controls.select(row)).setEnabledIf(widget -> controls.row(row) != null));
        }
        panel.child(button(171, 109, 20, IKey.str("<"), () -> controls.turn(-1)));
        panel.child(IKey.dynamic(controls::pageLabel).asWidget().pos(191, 109).size(49, 18).alignment(Alignment.Center));
        panel.child(button(240, 109, 20, IKey.str(">"), () -> controls.turn(1)));
        panel.child(button(263, 109, 45, IKey.lang("monitor.gui.clear"), () -> controls.clear()));

        if (manager.isClient()) addPreview(panel, plugins);
        return panel.bindPlayerInventory();
    }

    private static ModularSlot pluginSlot(MetaTileEntityMonitorScreen screen, PluginSyncHandler plugins) {
        // Forge's default slot probes temporarily empty the handler, which would unload the live plugin.
        return new ModularSlot(screen.getItemInventory(), 0) {
            @Override
            public boolean isItemValid(ItemStack stack) {
                return !stack.isEmpty() && MonitorPluginBaseBehavior.getBehavior(stack) != null;
            }

            @Override
            public int getItemStackLimit(ItemStack stack) {
                return 1;
            }
        }.singletonSlotGroup().changeListener((stack, amount, client, init) -> {
            if (!client && !init) screen.refreshPlugin();
            if (client) plugins.syncClientPlugin(stack, null);
        });
    }

    private static void counter(ModularPanel panel, int y, IKey label, Supplier<String> value,
                                Runnable decrease, Runnable increase) {
        panel.child(label.asWidget().pos(9, y + 5));
        panel.child(button(62, y, 18, IKey.str("-"), decrease));
        panel.child(IKey.dynamic(value).asWidget().pos(80, y).size(64, 18).alignment(Alignment.Center));
        panel.child(button(144, y, 18, IKey.str("+"), increase));
    }

    private static String describe(FacingPos key, FacingPos selection) {
        if (key == null) return "";
        BlockPos pos = key.getPos();
        return (key.equals(selection) ? "> " : "") + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() +
                " " + key.getFacing().name().charAt(0);
    }

    @SideOnly(Side.CLIENT)
    private static void addPreview(ModularPanel panel, PluginSyncHandler plugins) {
        panel.child(new ButtonWidget<>().pos(8, 156).size(62).disableThemeBackground(true)
                .disableHoverThemeBackground(true).overlay((ctx, x, y, width, height, theme) -> {
                    GuiDraw.drawRect(x, y, width, height, 0xFF181E24);
                    MetaTileEntityMonitorScreen live = plugins.liveScreen();
                    if (live != null) MonitorScreenRenderer.preview(live, x, y, width, ctx);
                    Platform.setupDrawTex();
                }));
    }
}
