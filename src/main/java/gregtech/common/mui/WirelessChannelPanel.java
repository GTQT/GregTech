package gregtech.common.mui;

import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityCloudComputationHatch;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityWirelessController;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityWirelessEnergyHatch;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityWirelessOpticalDataHatch;
import gregtech.common.mui.widget.GTTextFieldWidget;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.animation.Animator;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.DynamicDrawable;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.theme.WidgetTheme;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.Interpolation;
import com.cleanroommc.modularui.value.StringValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.PagedWidget;
import com.cleanroommc.modularui.widgets.ScrollingTextWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.TextWidget;
import org.lwjgl.input.Keyboard;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

public final class WirelessChannelPanel extends ModularPanel {

    private static final int HOME = 0;
    private static final int SELECTION = 1;
    private static final int CHARGING = 2;
    private static final int SETTINGS = 4;
    private static final int CREATE = 5;
    private static final int TEXT = 0xFFB4B4B4;
    private static final int BODY_TOP = 20;

    private final PanelSyncManager sync;
    private final PagedWidget<?> pages = new PagedWidget<>().name("wireless_pages").size(176, 166);
    private final WirelessChannelSnapshot view = new WirelessChannelSnapshot();
    private final StringValue editValue = new StringValue("");
    private final StringValue createValue = new StringValue("");
    private final GTTextFieldWidget editField = field(editValue);
    private final GTTextFieldWidget createField = field(createValue);
    private final DeleteConfirmation confirmation = new DeleteConfirmation();
    private final boolean computation;
    private int editing = -1;
    private int range;
    private boolean charging;

    public static ModularPanel energyHatch(MetaTileEntityWirelessEnergyHatch hatch, PosGuiData data,
                                            PanelSyncManager sync, long voltage, long amps, boolean export) {
        WirelessChannelPanel panel = new WirelessChannelPanel(hatch.metaTileEntityId.getPath(), data, sync,
                hatch::getChannelId, hatch::setChannelId, false, () -> 0);
        IKey mode = export ? IKey.lang("gregtech.wireless.gui.mode.output") :
                IKey.lang("gregtech.wireless.gui.mode.input");
        return panel.build(panel.summary(
                IKey.lang("gregtech.wireless.gui.voltage", voltage),
                IKey.lang("gregtech.wireless.gui.amperage", amps),
                IKey.lang("gregtech.wireless.gui.mode", mode), panel.energy()),
                panel.summary(panel.energy(), panel.input(), panel.output()));
    }

    public static ModularPanel controller(MetaTileEntityWirelessController controller, PosGuiData data,
                                          PanelSyncManager sync, LongSupplier limit) {
        WirelessChannelPanel panel = new WirelessChannelPanel(controller.metaTileEntityId.getPath(), data, sync,
                controller::getChannelId, controller::setChannelId, false, limit);
        return panel.build(panel.summary(
                IKey.lang("gregtech.wireless.gui.pss_transfer", () -> new Object[] { panel.view.transferLimit }),
                panel.energy(), panel.input(), panel.output()), panel.summary(
                        IKey.lang("gregtech.wireless.gui.channel_id", () -> new Object[] { panel.view.selected }),
                        panel.energy(), panel.input(), panel.output()));
    }

    public static ModularPanel cloud(MetaTileEntityCloudComputationHatch hatch, PosGuiData data,
                                     PanelSyncManager sync) {
        WirelessChannelPanel panel = new WirelessChannelPanel(hatch.metaTileEntityId.getPath(), data, sync,
                hatch::getChannelId, hatch::setChannelId, true, () -> 0);
        IKey mode = hatch.isTransmitter() ? IKey.lang("gregtech.wireless.gui.compute.mode.uplink") :
                IKey.lang("gregtech.wireless.gui.compute.mode.downlink");
        return panel.build(panel.summary(IKey.lang("gregtech.wireless.gui.compute.cwut", hatch.maxComputation()),
                panel.allocated(), IKey.lang("gregtech.wireless.gui.mode", mode), panel.capacity()),
                panel.summary(panel.allocated(), panel.perSecond(), panel.nodes()));
    }

    public static ModularPanel opticalData(MetaTileEntityWirelessOpticalDataHatch hatch, PosGuiData data,
                                           PanelSyncManager sync) {
        WirelessChannelPanel panel = new WirelessChannelPanel(hatch.metaTileEntityId.getPath(), data, sync,
                hatch::getChannelId, hatch::setChannelId, true, () -> 0);
        IKey mode = hatch.isTransmitter() ? IKey.lang("gregtech.wireless.gui.optical.mode.source") :
                IKey.lang("gregtech.wireless.gui.optical.mode.target");
        return panel.build(panel.summary(IKey.lang("gregtech.wireless.gui.mode", mode), panel.dataNodes()),
                panel.summary(panel.dataNodes()), panel.summary(panel.dataNodes()));
    }

    private WirelessChannelPanel(String name, PosGuiData data, PanelSyncManager sync, IntSupplier channel,
                                 IntConsumer select, boolean computation, LongSupplier transferLimit) {
        super(name);
        this.sync = sync;
        this.computation = computation;
        WirelessChannelSession session = sync.isClient() ? null :
                new WirelessChannelSession(data.getPlayer().getUniqueID(), computation, channel, select);
        MultiblockUIBuilder state = new MultiblockUIBuilder();
        state.setAction(builder -> {
            if (session != null) view.capture(session.selected(), session.channels(), transferLimit.getAsLong());
            view.sync(builder.getSyncer(), computation);
            if (session == null && editing < 0) {
                int page = pages.getCurrentPageIndex();
                if (page == SETTINGS || page == CHARGING && !computation) enterPage(page);
            }
        });
        state.sync("wireless_state", sync);
        sync.registerServerSyncedAction("wireless_select", packet -> session.select(packet.readVarInt()));
        sync.registerServerSyncedAction("wireless_rename",
                packet -> session.rename(packet.readVarInt(), packet.readString(32)));
        sync.registerServerSyncedAction("wireless_create", packet -> {
            if (session.create(packet.readString(32))) changePage(SELECTION);
        });
        sync.registerServerSyncedAction("wireless_delete", packet -> {
            if (session.delete(packet.readVarInt())) changePage(HOME);
        });
        if (!computation) {
            sync.registerServerSyncedAction("wireless_transfer", packet -> session.transfer(packet.readVarInt()));
            sync.registerServerSyncedAction("wireless_charge",
                    packet -> session.charge(packet.readVarInt(), packet.readBoolean(), packet.readVarInt()));
        }
        sync.registerClientSyncedAction("wireless_page", packet -> pages.setPage(packet.readVarInt()));
    }

    private void changePage(int page) {
        sync.callSyncedAction("wireless_page", packet -> packet.writeVarInt(page));
    }

    private ModularPanel build(ParentWidget<?> home, ParentWidget<?> statistics) {
        return build(home, statistics, computation ? summary(nodes(), capacity(), allocated(), perSecond()) :
                chargingPage());
    }

    private ModularPanel build(ParentWidget<?> home, ParentWidget<?> statistics, ParentWidget<?> information) {
        // Keep the Flux strip inside the panel, below the factory's cover and preview tabs.
        size(176, BODY_TOP + 166);
        pages.onPageChange(this::enterPage)
                .addPage(home)
                .addPage(selection())
                .addPage(information)
                .addPage(statistics)
                .addPage(settings())
                .addPage(create());
        child(pages.top(BODY_TOP).background(WirelessPanelTextures.BACKGROUND).disableHoverThemeBackground(true));
        tab(HOME, IKey.lang("gregtech.wireless.gui.tab.home"));
        tab(SELECTION, IKey.lang("gregtech.wireless.gui.tab.selection"));
        tab(CHARGING, computation ? IKey.lang("gregtech.wireless.gui.tab.information") :
                IKey.lang("gregtech.wireless.gui.tab.wireless"));
        tab(3, IKey.lang("gregtech.wireless.gui.tab.statistics"));
        tab(SETTINGS, IKey.lang("gregtech.wireless.gui.tab.settings"));
        tab(CREATE, IKey.lang("gregtech.wireless.gui.tab.create"));
        return this;
    }

    @Override
    public IDrawable getThemeBackground(WidgetThemeEntry<?> widgetTheme, WidgetTheme activeTheme) {
        boolean machinePage = pages.isValid() ? pages.areAncestorsEnabled() : pages.isEnabled();
        return machinePage ? IDrawable.NONE : super.getThemeBackground(widgetTheme, activeTheme);
    }

    private void tab(int index, IKey tooltip) {
        child(button(index == CREATE ? 148 : 12 + 18 * index, BODY_TOP - 16, 16, 16,
                () -> WirelessPanelTextures.tab(index, pages.getCurrentPageIndex() == index), () -> {
                    if (pages.getCurrentPageIndex() != index) pages.setPage(index);
                }).addTooltipLine(tooltip));
    }

    private void enterPage(int page) {
        if (isValid() && (getContext().isFocused(editField) || getContext().isFocused(createField))) {
            getContext().removeFocus();
        }
        confirmation.reset();
        editing = view.selected;
        if (page == CHARGING && !computation) {
            charging = view.charging;
            range = view.range;
        } else if (page == SETTINGS) {
            editValue.setStringValue(view.name);
            editField.setText(view.name);
        } else if (page == CREATE) {
            createValue.setStringValue("");
            createField.setText("");
        }
    }

    private static GTTextFieldWidget field(StringValue value) {
        return new GTTextFieldWidget().value(value).setMaxLength(32).pos(16, 28).size(144, 12)
                .background(WirelessPanelTextures.FIELD).disableHoverThemeBackground(true);
    }

    private static ButtonWidget<?> button(int x, int y, int width, int height, Supplier<IDrawable> texture,
                                           Runnable click) {
        return new ButtonWidget<>().pos(x, y).size(width, height)
                .background(new DynamicDrawable(texture)).disableHoverThemeBackground(true)
                .onMousePressed(mouseButton -> {
                    click.run();
                    return true;
                });
    }

    private static ButtonWidget<?> action(int x, int y, int width, IKey label, BooleanSupplier enabled,
                                           Runnable click) {
        ButtonWidget<?> button = button(x, y, width, 12,
                () -> WirelessPanelTextures.button(enabled.getAsBoolean(), false), () -> {
                    if (enabled.getAsBoolean()) click.run();
                });
        button.hoverBackground(new DynamicDrawable(() -> WirelessPanelTextures.button(enabled.getAsBoolean(), true)))
                .child(label.asWidget().sizeRel(1f).alignment(Alignment.Center).shadow(false)
                        .scale(width == 52 ? 0.68f : 0.85f)
                        .color(() -> WirelessPanelTextures.buttonColor(enabled.getAsBoolean(), button.isHovering())));
        return button;
    }

    private static IKey channelName(Supplier<String> name) {
        IKey main = IKey.lang("gregtech.wireless.channel.main");
        return IKey.dynamicKey(() -> "Main".equals(name.get()) ? main : IKey.str(name.get()));
    }

    private static ScrollingTextWidget scrollingText(IKey text) {
        return new ScrollingTextWidget(text).animator(new Animator().curve(Interpolation.SINE_INOUT));
    }

    private static TextWidget<?> label(int x, int y, IKey text) {
        return scrollingText(text).pos(x, y).size(174 - x, 12).alignment(Alignment.CenterLeft)
                .color(TEXT).scale(0.85f).shadow(false);
    }

    private ParentWidget<?> summary(IKey... lines) {
        ParentWidget<?> page = new ParentWidget<>().size(176, 166);
        page.child(scrollingText(channelName(() -> view.name)).pos(20, 8).size(135, 12)
                .alignment(Alignment.Center).shadow(false).color(0xFFFFFFFF)
                .background(WirelessPanelTextures.BAR).disableHoverThemeBackground(true));
        for (int i = 0; i < lines.length; i++) page.child(label(12, 30 + 12 * i, lines[i]));
        return page;
    }

    private SlotGroupWidget selection() {
        SlotGroupWidget list = new SlotGroupWidget().size(176, 166).disableSortButtons();
        list.child(label(19, 10, IKey.lang("gregtech.wireless.gui.sort.name")).width(102));
        list.child(label(122, 10, IKey.lang("gregtech.wireless.gui.total", () -> new Object[] { view.total })));
        for (int i = 0; i < WirelessChannelSnapshot.ROWS; i++) {
            int row = i;
            list.child(button(15, 22 + 13 * row, 146, 12,
                    () -> WirelessPanelTextures.row(view.ids[row] == view.selected), () -> {
                        if (row < view.total) sync.callSyncedAction("wireless_select",
                                packet -> packet.writeVarInt(view.ids[row]));
                    }).setEnabledIf(w -> row < view.total)
                    .child(scrollingText(channelName(() -> row < view.total ? view.names[row] : ""))
                            .left(4).size(142, 12).alignment(Alignment.CenterLeft).shadow(false)
                            .color(() -> view.ids[row] == view.selected ? 0xFFFFFFFF : 0xFF404040)));
        }
        return list;
    }

    private SlotGroupWidget chargingPage() {
        SlotGroupWidget page = new SlotGroupWidget().size(176, 166).disableSortButtons();
        page.child(label(68, 12, IKey.lang("gregtech.wireless.gui.wireless_charging")));
        page.child(region(0, 24, 32, 52, 16, 1));
        page.child(region(1, 32, 56, 112, 40, 2));
        page.child(region(2, 32, 104, 112, 16, 2));
        page.child(region(3, 136, 128, 16, 16, 0));
        page.child(region(4, 24, 128, 16, 16, 0));
        page.child(label(20, 155, IKey.lang("gregtech.wireless.gui.enable_wireless"))
                .width(118).color(WirelessPanelTextures.NETWORK_COLOR));
        page.child(button(140, 156, 16, 8, () -> WirelessPanelTextures.toggle(charging, false),
                () -> charging = !charging)
                .hoverBackground(new DynamicDrawable(() -> WirelessPanelTextures.toggle(charging, true))));
        page.child(action(70, 130, 36, IKey.lang("gregtech.wireless.gui.apply"), this::currentDraft,
                () -> sync.callSyncedAction("wireless_charge", packet -> {
                    packet.writeVarInt(editing);
                    packet.writeBoolean(charging);
                    packet.writeVarInt(range);
                })));
        return page;
    }

    private ButtonWidget<?> region(int area, int x, int y, int width, int height, int level) {
        return button(x, y, width, height, () -> WirelessPanelTextures.inventory(area, range >= level),
                () -> range = level);
    }

    private boolean currentDraft() {
        return editing >= 0 && editing == view.selected;
    }

    private ParentWidget<?> settings() {
        ParentWidget<?> page = namePage(editField);
        page.child(action(18, 140, 36, IKey.lang("gregtech.wireless.gui.delete"),
                () -> currentDraft() && confirmation.armed(), () -> {
                    confirmation.reset();
                    sync.callSyncedAction("wireless_delete", packet -> packet.writeVarInt(editing));
                }).addTooltipLine(IKey.lang("gregtech.wireless.gui.delete_hint")));
        if (!computation) {
            page.child(action(62, 140, 52, IKey.lang("gregtech.wireless.gui.transfer_1m"), this::currentDraft,
                    () -> sync.callSyncedAction("wireless_transfer", packet -> packet.writeVarInt(editing))));
        }
        page.child(action(computation ? 62 : 122, 140, computation ? 52 : 36, IKey.lang("gregtech.wireless.gui.apply"),
                () -> currentDraft() && WirelessChannelSession.validName(editField.getText()),
                () -> sync.callSyncedAction("wireless_rename", packet -> {
                    packet.writeVarInt(editing);
                    packet.writeString(editField.getText());
                })));
        return page;
    }

    private ParentWidget<?> create() {
        return namePage(createField).child(action(70, 150, 36, IKey.lang("gregtech.wireless.gui.create"),
                () -> WirelessChannelSession.validName(createField.getText()),
                () -> sync.callSyncedAction("wireless_create", packet -> packet.writeString(createField.getText()))));
    }

    private static ParentWidget<?> namePage(GTTextFieldWidget field) {
        return new ParentWidget<>().size(176, 166)
                .child(label(14, 18, IKey.lang("gregtech.wireless.gui.channel_name")).color(0xFF606060))
                .child(field);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean onKeyPressed(char character, int key) {
        if (!isValid() || !isOpen() || isClosing()) return false;
        boolean shift = key == Keyboard.KEY_LSHIFT || key == Keyboard.KEY_RSHIFT;
        if (!shift) confirmation.reset();
        if (super.onKeyPressed(character, key)) return true;
        if (getScreen().getPanelManager().getTopMostPanel() != this || !pages.areAncestorsEnabled()) return false;
        if (key == Keyboard.KEY_ESCAPE && pages.getCurrentPageIndex() != HOME) {
            pages.setPage(HOME);
            return true;
        }
        if (pages.getCurrentPageIndex() == SETTINGS) {
            confirmation.press(shift);
        }
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean onKeyRelease(char character, int key) {
        if (!isValid() || !isOpen() || isClosing()) return false;
        if (key == Keyboard.KEY_LSHIFT || key == Keyboard.KEY_RSHIFT) confirmation.release();
        return super.onKeyRelease(character, key);
    }

    static final class DeleteConfirmation {

        private boolean held;
        private int presses;

        void press(boolean shift) {
            if (!shift) reset();
            else if (!held) {
                held = true;
                presses++;
            }
        }

        void release() {
            held = false;
        }

        boolean armed() {
            return presses >= 2;
        }

        void reset() {
            held = false;
            presses = 0;
        }
    }

    private IKey energy() {
        return IKey.lang("gregtech.wireless.gui.energy", () -> new Object[] { view.stored });
    }

    private IKey input() {
        return IKey.lang("gregtech.wireless.gui.input_rate", () -> new Object[] { view.input });
    }

    private IKey output() {
        return IKey.lang("gregtech.wireless.gui.output_rate", () -> new Object[] { view.output });
    }

    private IKey nodes() {
        return IKey.lang("gregtech.wireless.gui.compute.nodes", () -> new Object[] { view.nodes });
    }

    private IKey allocated() {
        return IKey.lang("gregtech.wireless.gui.compute.allocated", () -> new Object[] { view.allocated });
    }

    private IKey perSecond() {
        return IKey.lang("gregtech.wireless.gui.compute.allocated_per_second", () -> new Object[] { view.perSecond });
    }

    private IKey capacity() {
        return IKey.lang("gregtech.wireless.gui.compute.capacity", () -> new Object[] { view.capacity });
    }

    private IKey dataNodes() {
        return IKey.lang("gregtech.wireless.gui.optical.nodes", () -> new Object[] { view.dataNodes });
    }
}
