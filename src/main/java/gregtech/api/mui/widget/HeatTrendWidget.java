package gregtech.api.mui.widget;

import gregtech.api.heat.HeatTrendBuffer;
import gregtech.api.heat.HeatTrendBuffer.MarginKind;
import gregtech.api.util.TextFormattingUtil;

import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.drawable.IRichTextBuilder;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.screen.viewport.ModularGuiContext;
import com.cleanroommc.modularui.theme.WidgetThemeEntry;
import com.cleanroommc.modularui.widget.Widget;

import java.util.EnumSet;
import java.util.Locale;

public final class HeatTrendWidget extends Widget<HeatTrendWidget> {

    public enum Trace {
        TEMPERATURE,
        STORED,
        SUPPLY,
        DEMAND,
        NET_FLUX,
        SAFETY_MARGIN
    }

    private static final int BG_COLOR = 0xFF13212D;
    private static final int GRID_COLOR = 0xFF293F50;
    private static final int ZERO_FLUX_COLOR = 0xFF355268;
    private static final int MAX_TEMP_LINE_COLOR = 0xFFE05252;
    private static final int REQ_TEMP_LINE_COLOR = 0xFFFFBF56;
    private static final int STORED_CURVE_COLOR = 0xFFE68A2E;
    private static final int SUPPLY_CURVE_COLOR = 0xFF4ADE80;
    private static final int DEMAND_CURVE_COLOR = 0xFFF472B6;
    private static final int FLUX_CURVE_COLOR = 0xFFA3E635;
    private static final int MARGIN_CURVE_COLOR = 0xFFA78BFA;
    private static final int TEMP_CURVE_COLOR = 0xFF56E6DD;
    private static final int TEMP_WARN_COLOR = 0xFFFFAA33;
    private static final int TEMP_OVERHEAT_COLOR = 0xFFFF5555;
    private static final int CURSOR_COLOR = 0xAAFFFFFF;

    private final HeatTrendBuffer history = new HeatTrendBuffer();
    private final EnumSet<Trace> visibleTraces = EnumSet.allOf(Trace.class);
    private boolean paused;
    private int hoveredIndex = -1;

    private int latestTempK = HeatTrendBuffer.DEFAULT_AMBIENT_K;
    private int latestRequiredTempK;
    private int latestMaxTempK = HeatTrendBuffer.DEFAULT_AMBIENT_K;
    private int latestOverheatAttemptK;
    private long latestStoredHu;
    private long latestCapacityHu;
    private long latestInputHuPerTick;
    private long latestOutputHuPerTick;

    public HeatTrendWidget() {
        tooltipAutoUpdate(true);
        tooltipBuilder(this::buildHoverTooltip);
    }

    @Override
    public void onInit() {
        super.onInit();
        history.clear();
        visibleTraces.clear();
        visibleTraces.addAll(EnumSet.allOf(Trace.class));
        paused = false;
        hoveredIndex = -1;
    }

    public HeatTrendBuffer getHistory() {
        return history;
    }

    public boolean isPaused() {
        return paused;
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isTraceVisible(Trace trace) {
        return visibleTraces.contains(trace);
    }

    public void setTraceVisible(Trace trace, boolean visible) {
        if (visible) {
            visibleTraces.add(trace);
        } else {
            visibleTraces.remove(trace);
        }
    }

    public void toggleTrace(Trace trace) {
        setTraceVisible(trace, !isTraceVisible(trace));
    }

    public int getHoveredIndex() {
        return hoveredIndex >= 0 && hoveredIndex < history.size() ? hoveredIndex : -1;
    }

    public void setHoveredIndex(int hoveredIndex) {
        this.hoveredIndex = hoveredIndex;
    }

    public int getSelectedSampleIndex() {
        int hovered = getHoveredIndex();
        if (hovered >= 0) {
            return hovered;
        }
        return history.size() > 0 ? history.size() - 1 : -1;
    }

    public void acceptServerFrame(long alignedTick, int temperatureK, int requiredTempK, int maxTempK,
                                  int overheatAttemptK, long storedHu, long capacityHu,
                                  long inputHuPerTick, long outputHuPerTick) {
        if (paused) {
            return;
        }
        this.latestTempK = temperatureK;
        this.latestRequiredTempK = requiredTempK;
        this.latestMaxTempK = maxTempK;
        this.latestOverheatAttemptK = overheatAttemptK;
        this.latestStoredHu = storedHu;
        this.latestCapacityHu = capacityHu;
        this.latestInputHuPerTick = inputHuPerTick;
        this.latestOutputHuPerTick = outputHuPerTick;
        history.recordSample(alignedTick, temperatureK, requiredTempK, maxTempK, overheatAttemptK,
                storedHu, capacityHu, inputHuPerTick, outputHuPerTick);
    }

    public int getDisplayTemperatureK() {
        int idx = getSelectedSampleIndex();
        return idx >= 0 ? history.temperatureK(idx) : latestTempK;
    }

    public int getDisplayRequiredTemperatureK() {
        int idx = getSelectedSampleIndex();
        return idx >= 0 ? history.requiredTemperatureK(idx) : latestRequiredTempK;
    }

    public int getDisplayMaxTemperatureK() {
        int idx = getSelectedSampleIndex();
        return idx >= 0 ? history.maxTemperatureK(idx) : latestMaxTempK;
    }

    String getDisplayMarginKey() {
        int idx = getSelectedSampleIndex();
        return marginKey(idx >= 0 ? history.marginKind(idx) : HeatTrendBuffer.classifyMarginKind(
                latestTempK, latestRequiredTempK, latestMaxTempK, latestOverheatAttemptK));
    }

    private static String marginKey(MarginKind kind) {
        return switch (kind) {
            case OVERHEAT_REJECTED -> "gregtech.heat.trend.margin.overheat_rejected";
            case PROCESS_HEADROOM -> "gregtech.heat.trend.margin.process_headroom";
            case RATING_HEADROOM -> "gregtech.heat.trend.margin.rating_headroom";
        };
    }

    public int getDisplaySafetyMarginK() {
        int idx = getSelectedSampleIndex();
        if (idx >= 0) {
            return history.safetyMarginK(idx);
        }
        return HeatTrendBuffer.computeSafetyMarginK(
                latestTempK, latestRequiredTempK, latestMaxTempK, latestOverheatAttemptK);
    }

    public long getDisplayStoredHu() {
        int idx = getSelectedSampleIndex();
        return idx >= 0 ? history.storedHu(idx) : latestStoredHu;
    }

    public long getDisplayCapacityHu() {
        int idx = getSelectedSampleIndex();
        return idx >= 0 ? history.capacityHu(idx) : latestCapacityHu;
    }

    public long getDisplayInputHuPerTick() {
        int idx = getSelectedSampleIndex();
        return idx >= 0 ? history.inputHuPerTick(idx) : latestInputHuPerTick;
    }

    public long getDisplayOutputHuPerTick() {
        int idx = getSelectedSampleIndex();
        return idx >= 0 ? history.outputHuPerTick(idx) : latestOutputHuPerTick;
    }

    public long getDisplayNetFluxHuPerTick() {
        int idx = getSelectedSampleIndex();
        return idx >= 0 ? history.netFluxHuPerTick(idx) : (latestInputHuPerTick - latestOutputHuPerTick);
    }

    private void buildHoverTooltip(IRichTextBuilder<?> tooltip) {
        int idx = getHoveredIndex();
        if (idx < 0) {
            return;
        }
        String ageText = String.format(Locale.ROOT, "-%.2fs", history.ageSeconds(idx));
        int temp = history.temperatureK(idx);
        int req = history.requiredTemperatureK(idx);
        int max = history.maxTemperatureK(idx);
        int margin = history.safetyMarginK(idx);
        long stored = history.storedHu(idx);
        long cap = history.capacityHu(idx);
        long inHu = history.inputHuPerTick(idx);
        long outHu = history.outputHuPerTick(idx);
        long flux = history.netFluxHuPerTick(idx);

        tooltip.addLine(IKey.lang("gregtech.heat.trend.cursor.time", ageText));
        tooltip.addLine(IKey.lang("gregtech.heat.trend.cursor.temp", temp, max));
        if (req > 0) {
            tooltip.addLine(IKey.lang("gregtech.heat.trend.cursor.required", req));
        }
        TextFormatting marginColor = margin < 0 ? TextFormatting.RED : TextFormatting.GREEN;
        String key = marginKey(history.marginKind(idx));
        tooltip.addLine(IKey.lang(key, formatSigned(margin)).style(marginColor));
        tooltip.addLine(IKey.lang(key + ".tooltip"));
        tooltip.addLine(IKey.lang("gregtech.heat.trend.cursor.stored",
                TextFormattingUtil.formatNumbers(stored), TextFormattingUtil.formatNumbers(cap)));
        tooltip.addLine(IKey.lang("gregtech.heat.trend.cursor.supply", TextFormattingUtil.formatNumbers(inHu)));
        tooltip.addLine(IKey.lang("gregtech.heat.trend.cursor.demand", TextFormattingUtil.formatNumbers(outHu)));
        tooltip.addLine(IKey.lang("gregtech.heat.trend.cursor.flux", formatSignedLong(flux)));
    }

    public static String formatSigned(int value) {
        return value >= 0 ? "+" + value : Integer.toString(value);
    }

    public static String formatSignedLong(long value) {
        if (value >= 0L) {
            return "+" + TextFormattingUtil.formatNumbers(value);
        }
        if (value == Long.MIN_VALUE) {
            return "-9,223,372,036,854,775,808";
        }
        return "-" + TextFormattingUtil.formatNumbers(-value);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> theme) {
        int width = getArea().width;
        int height = getArea().height;
        GuiDraw.drawRect(0, 0, width, height, BG_COLOR);
        for (int i = 1; i < 4; i++) {
            GuiDraw.drawRect(0, height * i / 4, width, 1, GRID_COLOR);
            GuiDraw.drawRect(width * i / 4, 0, 1, height, GRID_COLOR);
        }
        GuiDraw.drawRect(0, ordinate(0.5D, height), width, 1, ZERO_FLUX_COLOR);

        int size = history.size();
        if (isHovering() && size > 0 && width > 7) {
            double frac = (context.getMouseX() - 3.0D) / (double) (width - 7);
            hoveredIndex = history.indexAtFraction(frac);
        } else {
            hoveredIndex = -1;
        }

        int plotMin = history.plotMinTemperatureK();
        int plotMax = history.plotMaxTemperatureK();
        int refMaxK = getDisplayMaxTemperatureK();
        int refReqK = getDisplayRequiredTemperatureK();
        if (refMaxK > plotMin) {
            int maxLineY = ordinate(HeatTrendBuffer.linearProgress(refMaxK, plotMin, plotMax), height);
            drawDashedHorizontal(width, maxLineY, MAX_TEMP_LINE_COLOR);
        }
        if (refReqK > 0) {
            int reqLineY = ordinate(HeatTrendBuffer.linearProgress(refReqK, plotMin, plotMax), height);
            drawDashedHorizontal(width, reqLineY, REQ_TEMP_LINE_COLOR);
        }
        if (size == 0) {
            return;
        }

        if (isTraceVisible(Trace.STORED)) {
            drawSeries(size, width, height, idx -> ordinate(history.normalizedStoredHu(idx), height),
                    idx -> STORED_CURVE_COLOR);
        }
        if (isTraceVisible(Trace.SUPPLY)) {
            drawSeries(size, width, height, idx -> ordinate(history.normalizedSupplyFlux(idx), height),
                    idx -> SUPPLY_CURVE_COLOR);
        }
        if (isTraceVisible(Trace.DEMAND)) {
            drawSeries(size, width, height, idx -> ordinate(history.normalizedDemandFlux(idx), height),
                    idx -> DEMAND_CURVE_COLOR);
        }
        if (isTraceVisible(Trace.NET_FLUX)) {
            drawSeries(size, width, height, idx -> ordinate(history.normalizedNetFlux(idx), height),
                    idx -> FLUX_CURVE_COLOR);
        }
        if (isTraceVisible(Trace.SAFETY_MARGIN)) {
            drawSeries(size, width, height, idx -> ordinate(history.normalizedSafetyMargin(idx), height),
                    idx -> MARGIN_CURVE_COLOR);
        }
        if (isTraceVisible(Trace.TEMPERATURE)) {
            drawSeries(size, width, height, idx -> ordinate(history.normalizedTemperature(idx), height),
                    this::temperatureColorAt);
        }

        int cursorIdx = getHoveredIndex();
        if (cursorIdx >= 0) {
            int cx = sampleX(cursorIdx, size, width);
            GuiDraw.drawRect(cx, 1, 1, height - 2, CURSOR_COLOR);
            drawCursorDot(Trace.STORED, cx, ordinate(history.normalizedStoredHu(cursorIdx), height), STORED_CURVE_COLOR);
            drawCursorDot(Trace.SUPPLY, cx, ordinate(history.normalizedSupplyFlux(cursorIdx), height), SUPPLY_CURVE_COLOR);
            drawCursorDot(Trace.DEMAND, cx, ordinate(history.normalizedDemandFlux(cursorIdx), height), DEMAND_CURVE_COLOR);
            drawCursorDot(Trace.NET_FLUX, cx, ordinate(history.normalizedNetFlux(cursorIdx), height), FLUX_CURVE_COLOR);
            drawCursorDot(Trace.SAFETY_MARGIN, cx, ordinate(history.normalizedSafetyMargin(cursorIdx), height),
                    MARGIN_CURVE_COLOR);
            drawCursorDot(Trace.TEMPERATURE, cx, ordinate(history.normalizedTemperature(cursorIdx), height),
                    temperatureColorAt(cursorIdx));
        }
    }

    @SideOnly(Side.CLIENT)
    private void drawCursorDot(Trace trace, int cx, int cy, int color) {
        if (isTraceVisible(trace)) {
            GuiDraw.drawRect(cx - 1, cy - 1, 3, 3, color);
        }
    }

    @SideOnly(Side.CLIENT)
    private int temperatureColorAt(int index) {
        if (history.overheatMarginK(index) < 0) {
            return TEMP_OVERHEAT_COLOR;
        }
        return history.safetyMarginK(index) < 0 ? TEMP_WARN_COLOR : TEMP_CURVE_COLOR;
    }

    @SideOnly(Side.CLIENT)
    private static void drawDashedHorizontal(int width, int y, int color) {
        for (int x = 2; x < width - 4; x += 7) {
            GuiDraw.drawRect(x, y, 4, 1, color);
        }
    }

    @SideOnly(Side.CLIENT)
    private static void drawSeries(int size, int width, int height, IntToOrdinate yFn, IntToColor colorFn) {
        int prevX = 0;
        int prevY = 0;
        for (int i = 0; i < size; i++) {
            int x = sampleX(i, size, width);
            int y = yFn.apply(i);
            int color = colorFn.apply(i);
            if (i == 0) {
                GuiDraw.drawRect(x, y, 2, 2, color);
            } else {
                GuiDraw.drawRect(prevX, prevY, Math.max(1, x - prevX), 1, color);
                GuiDraw.drawRect(x, Math.min(y, prevY), 1, Math.abs(y - prevY) + 1, color);
            }
            prevX = x;
            prevY = y;
        }
    }

    private static int sampleX(int index, int size, int width) {
        int age = size - 1 - index;
        return width - 4 - age * (width - 7) / (HeatTrendBuffer.CAPACITY - 1);
    }

    private static int ordinate(double normalized, int height) {
        double clamped = Math.max(0.0D, Math.min(1.0D, normalized));
        return height - 4 - (int) Math.round((height - 7) * clamped);
    }

    @FunctionalInterface
    private interface IntToOrdinate {
        int apply(int index);
    }

    @FunctionalInterface
    private interface IntToColor {
        int apply(int index);
    }
}
