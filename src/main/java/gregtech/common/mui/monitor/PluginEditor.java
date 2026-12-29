package gregtech.common.mui.monitor;

import gregtech.api.items.behavior.MonitorPluginBaseBehavior;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.BoolValue;
import com.cleanroommc.modularui.value.DoubleValue;
import com.cleanroommc.modularui.value.StringValue;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.SliderWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public final class PluginEditor {

    private final PluginSyncHandler sync;
    private final long generation;
    private ModularPanel panel;
    private int y = 26;

    PluginEditor(PluginSyncHandler sync, long generation) {
        this.sync = sync;
        this.generation = generation;
    }

    ModularPanel build(MonitorPluginBaseBehavior plugin) {
        panel = new ModularPanel("monitor_" + plugin.getClass().getSimpleName()) {
            @Override
            public boolean disablePanelsBelow() {
                return true;
            }
        };
        panel.child(IKey.lang("monitor.gui.title.config").asWidget().pos(10, 10));
        panel.child(button(208, 6, 66, IKey.lang("monitor.gui.title.back"), panel::closeIfOpen));
        plugin.buildConfig(this);
        return panel.size(284, y + 6);
    }

    static ButtonWidget<?> button(int x, int y, int width, IKey label, Runnable click) {
        return new ButtonWidget<>().pos(x, y).size(width, 18).overlay(label)
                .disableHoverThemeBackground(true).onMousePressed(mouse -> {
                    if (mouse != 0) return false;
                    click.run();
                    return true;
                });
    }

    static TextFieldWidget color(int x, int y, int height, IntSupplier getter, IntConsumer setter) {
        return new TextFieldWidget().pos(x, y).size(62, height).padding(2, 0).setMaxLength(8)
                .disableHoverThemeBackground(true).autoUpdateOnChange(true)
                .value(new StringValue.Dynamic(() -> String.format(Locale.ROOT, "%08X", getter.getAsInt()), value -> {
                    if (!value.matches("[0-9a-fA-F]{8}")) return;
                    int color = Integer.parseUnsignedInt(value, 16);
                    if (color != getter.getAsInt()) setter.accept(color);
                }));
    }

    public void line(int row, int limit, Supplier<String> text, Consumer<String> setText, IntSupplier argb,
                     IntConsumer setColor) {
        panel.child(IKey.str(Integer.toString(row + 1)).asWidget().pos(5, y).size(16, 12).alignment(Alignment.Center));
        panel.child(new TextFieldWidget().pos(22, y).size(186, 12).padding(2, 0).setMaxLength(limit)
                .disableHoverThemeBackground(true).autoUpdateOnChange(true)
                .value(new StringValue.Dynamic(text, value -> {
                    if (value.length() > limit || text.get().equals(value)) return;
                    setText.accept(value);
                    sync.send(generation, row * 2, buf -> buf.writeString(value));
                })));
        panel.child(color(212, y, 12, argb, value -> {
            setColor.accept(value);
            sync.send(generation, row * 2 + 1, buf -> buf.writeInt(value));
        }));
        y += 13;
    }

    public void url(String initial, Consumer<String> confirm) {
        TextFieldWidget url = new TextFieldWidget().pos(10, y).size(196, 18).setMaxLength(200)
                .disableHoverThemeBackground(true).value(new StringValue(initial));
        panel.child(url);
        panel.child(button(210, y, 64, IKey.lang("monitor.gui.confirm"), () -> {
            String value = url.getText();
            if (value.length() <= 200) {
                confirm.accept(value);
                sync.send(generation, 0, buf -> buf.writeString(value));
            }
        }));
        y += 24;
    }

    public void slider(int field, String key, double min, double max, double step, DoubleSupplier getter,
                       DoubleConsumer setter) {
        panel.child(IKey.lang(key).asWidget().pos(10, y + 4));
        panel.child(new SliderWidget().pos(87, y).size(138, 16).bounds(min, max).stopper(step).stopperTexture(null)
                .value(new DoubleValue.Dynamic(getter, value -> {
                    float next = (float) value;
                    if ((float) getter.getAsDouble() == next) return;
                    setter.accept(next);
                    sync.send(generation, field, buf -> buf.writeFloat(next));
                })));
        panel.child(IKey.dynamic(() -> Float.toString((float) getter.getAsDouble())).asWidget().pos(230, y + 4));
        y += 23;
    }

    public void toggle(int field, String key, BooleanSupplier getter, Consumer<Boolean> setter) {
        panel.child(new ToggleButton().pos(10, y).size(264, 18).disableHoverThemeBackground(true)
                .overlay(false, IKey.lang(key)).overlay(true, IKey.lang(key))
                .value(new BoolValue.Dynamic(getter, value -> {
                    setter.accept(value);
                    sync.send(generation, field, buf -> buf.writeBoolean(value));
                })));
        y += 22;
    }

    public void part(IntSupplier getter, IntConsumer setter) {
        panel.child(IKey.lang("monitor.gui.target.part").asWidget().pos(10, y + 5));
        panel.child(button(90, y, 24, IKey.str("-"), () -> changePart(getter.getAsInt() - 1, setter)));
        panel.child(IKey.dynamic(() -> Integer.toString(getter.getAsInt())).asWidget()
                .pos(114, y).size(130, 18).alignment(Alignment.Center));
        panel.child(button(244, y, 24, IKey.str("+"), () -> changePart(getter.getAsInt() + 1, setter)));
        y += 24;
    }

    private void changePart(int value, IntConsumer setter) {
        if (value < 0) return;
        setter.accept(value);
        sync.send(generation, 0, buf -> buf.writeInt(value));
    }
}
