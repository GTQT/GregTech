package gregtech.api.mui.widget;

import gregtech.api.heat.HeatTrendBuffer;
import gregtech.api.heat.IHeatTrendSource;
import gregtech.api.mui.GTGuiTextures;
import gregtech.api.mui.GTGuis;
import gregtech.api.mui.widget.HeatTrendWidget.Trace;
import gregtech.api.util.TextFormattingUtil;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.TextFormatting;

import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Color;
import com.cleanroommc.modularui.value.BoolValue;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.ToggleButton;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;
import java.util.function.BooleanSupplier;

public final class HeatTrendPanel {

    public static final String SYNC_KEY = "gregtech_heat_trend";
    private static final String PANEL_NAME = "gregtech_heat_trend_popup";

    private HeatTrendPanel() {}

    public static @NotNull IPanelHandler registerPanel(@NotNull PanelSyncManager mainSyncManager,
                                                       @NotNull ItemStack iconStack,
                                                       @NotNull IHeatTrendSource source) {
        Objects.requireNonNull(mainSyncManager, "mainSyncManager");
        Objects.requireNonNull(iconStack, "iconStack");
        Objects.requireNonNull(source, "source");
        IPanelHandler existing = mainSyncManager.findPanelHandlerNullable(SYNC_KEY);
        if (existing != null) {
            return existing;
        }
        return mainSyncManager.syncedPanel(SYNC_KEY, true,
                (popupSyncManager, syncHandler) -> buildPopupPanel(popupSyncManager, syncHandler, iconStack, source));
    }

    public static @NotNull IWidget createButton(@NotNull PanelSyncManager mainSyncManager,
                                                @NotNull ItemStack iconStack,
                                                @NotNull IHeatTrendSource source) {
        IPanelHandler handler = registerPanel(mainSyncManager, iconStack, source);
        // Zero SyncValues are registered on mainSyncManager: when the popup is closed, zero trend packets are sent.
        return new ButtonWidget<>()
                .name("heat_trend_button")
                .size(18, 18)
                .overlay(GTGuiTextures.TT_OVERLAY_BUTTON_STATISTICS.asIcon().size(16))
                .addTooltipLine(IKey.lang("gregtech.heat.trend.button.tooltip"))
                .onMousePressed(mouseButton -> {
                    if (handler.isPanelOpen()) {
                        handler.closePanel();
                    } else {
                        handler.openPanel();
                    }
                    return true;
                });
    }

    private static @NotNull ModularPanel buildPopupPanel(@NotNull PanelSyncManager popupSyncManager,
                                                         @NotNull IPanelHandler syncHandler,
                                                         @NotNull ItemStack iconStack,
                                                         @NotNull IHeatTrendSource source) {
        HeatTrendWidget chart = new HeatTrendWidget();
        HeatTrendFrameSyncHandler frameSync = new HeatTrendFrameSyncHandler(
                source, chart, syncHandler::isPanelOpen);
        popupSyncManager.syncValue("heat_trend_frame", frameSync);

        ToggleButton pauseButton = new ToggleButton()
                .name("heat_trend_pause")
                .pos(174, 4)
                .size(36, 16)
                .value(new BoolValue.Dynamic(chart::isPaused, chart::setPaused))
                .overlay(IKey.dynamic(() -> IKey.lang(chart.isPaused() ?
                        "gregtech.heat.trend.resume" : "gregtech.heat.trend.pause").get())
                        .color(Color.WHITE.main)
                        .scale(0.8f)
                        .shadow(false))
                .addTooltipLine(IKey.lang("gregtech.heat.trend.pause.tooltip"));

        return GTGuis.createPopupPanel(PANEL_NAME, 232, 198, true)
                .child(GTGuis.popupTitle(iconStack, "gregtech.heat.trend.title"))
                .child(pauseButton)
                .child(IKey.dynamic(() -> {
                    int req = chart.getDisplayRequiredTemperatureK();
                    String reqText = req > 0 ? req + " K" : IKey.lang("gregtech.heat.trend.none").get();
                    return IKey.lang("gregtech.heat.trend.header.temp",
                            chart.getDisplayTemperatureK(), chart.getDisplayMaxTemperatureK(), reqText).get();
                }).asWidget().pos(10, 26).tooltipAutoUpdate(true)
                        .addTooltipLine(IKey.lang("gregtech.heat.trend.header.temp.tooltip")))
                .child(IKey.lang(chart::getDisplayMarginKey, () -> {
                    int margin = chart.getDisplaySafetyMarginK();
                    TextFormatting color = margin < 0 ? TextFormatting.RED : TextFormatting.GREEN;
                    return new Object[] { IKey.str(HeatTrendWidget.formatSigned(margin)).style(color) };
                }).asWidget().pos(10, 39).tooltipAutoUpdate(true)
                        .tooltipBuilder(t -> t.addLine(IKey.lang(chart.getDisplayMarginKey() + ".tooltip"))))
                .child(IKey.dynamic(() -> IKey.lang("gregtech.heat.trend.header.stored",
                        TextFormattingUtil.formatNumbers(chart.getDisplayStoredHu()),
                        TextFormattingUtil.formatNumbers(chart.getDisplayCapacityHu())).get())
                        .asWidget().pos(10, 52).tooltipAutoUpdate(true)
                        .addTooltipLine(IKey.lang("gregtech.heat.trend.header.stored.tooltip")))
                .child(IKey.dynamic(() -> IKey.lang("gregtech.heat.trend.header.flux",
                        HeatTrendWidget.formatSignedLong(chart.getDisplayNetFluxHuPerTick()),
                        TextFormattingUtil.formatNumbers(chart.getDisplayInputHuPerTick()),
                        TextFormattingUtil.formatNumbers(chart.getDisplayOutputHuPerTick())).get())
                        .asWidget().pos(10, 65).tooltipAutoUpdate(true)
                        .addTooltipLine(IKey.lang("gregtech.heat.trend.header.flux.tooltip")))
                .child(createTraceChip(chart, Trace.TEMPERATURE, "gregtech.heat.trend.trace.temp",
                        TextFormatting.AQUA, 10, 34))
                .child(createTraceChip(chart, Trace.STORED, "gregtech.heat.trend.trace.stored",
                        TextFormatting.GOLD, 45, 36))
                .child(createTraceChip(chart, Trace.SUPPLY, "gregtech.heat.trend.trace.supply",
                        TextFormatting.DARK_GREEN, 82, 32))
                .child(createTraceChip(chart, Trace.DEMAND, "gregtech.heat.trend.trace.demand",
                        TextFormatting.LIGHT_PURPLE, 115, 33))
                .child(createTraceChip(chart, Trace.NET_FLUX, "gregtech.heat.trend.trace.net",
                        TextFormatting.GREEN, 149, 32))
                .child(createTraceChip(chart, Trace.SAFETY_MARGIN, "gregtech.heat.trend.trace.margin",
                        TextFormatting.DARK_PURPLE, 182, 40))
                .child(chart.pos(10, 92).size(212, 86))
                .child(IKey.lang("gregtech.heat.trend.axis.past").asWidget().pos(10, 181))
                .child(IKey.lang("gregtech.heat.trend.axis.now").asWidget().pos(200, 181));
    }

    private static IWidget createTraceChip(HeatTrendWidget chart, Trace trace, String langKey,
                                           TextFormatting activeColor, int x, int width) {
        return new ButtonWidget<>()
                .name("heat_trend_trace_" + trace.name())
                .pos(x, 79)
                .size(width, 11)
                .overlay(IKey.dynamicKey(() -> IKey.lang(langKey).style(
                        chart.isTraceVisible(trace) ? activeColor : TextFormatting.DARK_GRAY))
                        .scale(0.75f).shadow(false))
                .addTooltipLine(IKey.lang(langKey + ".tooltip"))
                .addTooltipLine(IKey.lang("gregtech.heat.trend.trace.toggle.tooltip"))
                .onMousePressed(button -> {
                    chart.toggleTrace(trace);
                    return true;
                });
    }

    static class HeatTrendFrameSyncHandler extends SyncHandler {

        private static final int SYNC_FRAME = 0;

        private final IHeatTrendSource source;
        private final HeatTrendWidget widget;
        private final BooleanSupplier openSupplier;
        private long lastSentAlignedTick = Long.MIN_VALUE;

        HeatTrendFrameSyncHandler(@NotNull IHeatTrendSource source,
                                  @NotNull HeatTrendWidget widget,
                                  @NotNull BooleanSupplier openSupplier) {
            this.source = source;
            this.widget = widget;
            this.openSupplier = openSupplier;
        }

        boolean isServerSyncActive() {
            PanelSyncManager syncManager = getSyncManager();
            return syncManager != null && !syncManager.isClient() && openSupplier.getAsBoolean();
        }

        void emitFramePacket(int tempK, int reqK, int maxK, int overheatK,
                             long alignedTick, long storedHu, long capHu, long inHu, long outHu) {
            syncToClient(SYNC_FRAME, buf -> {
                buf.writeVarLong(alignedTick);
                buf.writeVarInt(tempK);
                buf.writeVarInt(reqK);
                buf.writeVarInt(maxK);
                buf.writeVarInt(overheatK);
                buf.writeVarLong(storedHu);
                buf.writeVarLong(capHu);
                buf.writeVarLong(inHu);
                buf.writeVarLong(outHu);
            });
        }

        @Override
        public void detectAndSendChanges(boolean init) {
            if (!isServerSyncActive()) {
                return;
            }
            long rawTick = Math.max(0L, source.getTrendWorldTick());
            long alignedTick = (rawTick / HeatTrendBuffer.SAMPLE_INTERVAL_TICKS) *
                    HeatTrendBuffer.SAMPLE_INTERVAL_TICKS;
            if (!init && alignedTick == lastSentAlignedTick) {
                return;
            }
            lastSentAlignedTick = alignedTick;

            emitFramePacket(
                    source.getTrendTemperatureK(),
                    source.getTrendRequiredTemperatureK(),
                    source.getTrendMaxTemperatureK(),
                    source.getTrendOverheatAttemptK(),
                    alignedTick,
                    source.getTrendStoredHu(),
                    source.getTrendCapacityHu(),
                    source.getTrendInputHuPerTick(),
                    source.getTrendOutputHuPerTick());
        }

        @Override
        public void readOnClient(int id, PacketBuffer buf) {
            if (id != SYNC_FRAME) {
                return;
            }
            long alignedTick = buf.readVarLong();
            int tempK = buf.readVarInt();
            int reqK = buf.readVarInt();
            int maxK = buf.readVarInt();
            int overheatK = buf.readVarInt();
            long storedHu = buf.readVarLong();
            long capHu = buf.readVarLong();
            long inHu = buf.readVarLong();
            long outHu = buf.readVarLong();
            widget.acceptServerFrame(alignedTick, tempK, reqK, maxK, overheatK, storedHu, capHu, inHu, outHu);
        }

        @Override
        public void readOnServer(int id, PacketBuffer buf) {
            // Read-only telemetry stream (server -> client only).
        }
    }
}
