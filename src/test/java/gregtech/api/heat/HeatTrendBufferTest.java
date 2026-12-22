package gregtech.api.heat;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.heat.HeatTrendBuffer.MarginKind;
import gregtech.api.mui.widget.SidePanel;
import gregtech.api.util.HeatHatchUtil;

import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class HeatTrendBufferTest {

    @Test
    void recordsOnlyFiveTickAlignedSamplesWrapsAtOneHundredTwentyAndClearsOnTimeRollback() {
        HeatTrendBuffer buffer = new HeatTrendBuffer();
        for (long tick = 0; tick < 625; tick++) {
            buffer.recordSample(tick, (int) (300 + tick), 573, 673, tick * 2, 2048L, 10L);
        }
        assertEquals(HeatTrendBuffer.CAPACITY, buffer.size());
        assertEquals(25L, buffer.tickAt(0));
        assertEquals(620L, buffer.tickAt(HeatTrendBuffer.CAPACITY - 1));
        assertEquals(325, buffer.temperatureK(0));
        assertEquals(920, buffer.temperatureK(HeatTrendBuffer.CAPACITY - 1));

        buffer.recordSample(620L, 999, 573, 673, 100L, 2048L, 5L);
        assertEquals(920, buffer.temperatureK(HeatTrendBuffer.CAPACITY - 1));

        buffer.recordSample(10L, 400, 0, 673, 500L, 2048L, -15L);
        assertEquals(1, buffer.size());
        assertEquals(10L, buffer.tickAt(0));
        assertEquals(400, buffer.temperatureK(0));
    }

    @Test
    void computesStrictlyLinearOrdinatesForTemperatureEnthalpyAndSignedFlux() {
        HeatTrendBuffer buffer = new HeatTrendBuffer();
        buffer.recordSample(0L, 293, 0, 693, 512L, 2048L, -40L);
        buffer.recordSample(5L, 493, 0, 693, 1024L, 2048L, 0L);
        buffer.recordSample(10L, 693, 0, 693, 2048L, 2048L, 40L);

        assertEquals(0.0D, buffer.normalizedTemperature(0), 1e-9D);
        assertEquals(0.5D, buffer.normalizedTemperature(1), 1e-9D);
        assertEquals(1.0D, buffer.normalizedTemperature(2), 1e-9D);

        assertEquals(0.25D, buffer.normalizedStoredHu(0), 1e-9D);
        assertEquals(0.50D, buffer.normalizedStoredHu(1), 1e-9D);
        assertEquals(1.00D, buffer.normalizedStoredHu(2), 1e-9D);

        assertEquals(0.0D, buffer.normalizedNetFlux(0), 1e-9D);
        assertEquals(0.5D, buffer.normalizedNetFlux(1), 1e-9D);
        assertEquals(1.0D, buffer.normalizedNetFlux(2), 1e-9D);
    }

    @Test
    void preservesSignedNegativeSafetyMarginOnUnderheatAndOverheatAttempts() {
        HeatTrendBuffer buffer = new HeatTrendBuffer();
        buffer.recordSample(0L, 540, 573, 673, 0, 800L, 2048L, 30L);
        buffer.recordSample(5L, 620, 573, 673, 0, 1500L, 2048L, 10L);
        buffer.recordSample(10L, 660, 573, 673, 873, 1900L, 2048L, 0L);
        buffer.recordSample(15L, 700, 0, 673, 0, 2048L, 2048L, -5L);

        assertEquals(-33, buffer.safetyMarginK(0));
        assertEquals(-33, buffer.operatingMarginK(0));
        assertEquals(47, buffer.safetyMarginK(1));
        assertEquals(-200, buffer.safetyMarginK(2));
        assertEquals(-200, buffer.overheatMarginK(2));
        assertEquals(-27, buffer.safetyMarginK(3));
        assertEquals(-200, buffer.minSafetyMarginK());
        assertEquals(47, buffer.maxSafetyMarginK());
    }

    @Test
    void onlyStrictOverheatTakesPrecedenceOverTheRecipeRequirement() {
        assertEquals(MarginKind.PROCESS_HEADROOM, HeatTrendBuffer.classifyMarginKind(500, 573, 673, 0));
        assertEquals(MarginKind.PROCESS_HEADROOM, HeatTrendBuffer.classifyMarginKind(573, 573, 673, 0));
        assertEquals(MarginKind.PROCESS_HEADROOM, HeatTrendBuffer.classifyMarginKind(620, 573, 673, 673));
        assertEquals(MarginKind.RATING_HEADROOM, HeatTrendBuffer.classifyMarginKind(673, 0, 673, 0));
        assertEquals(MarginKind.RATING_HEADROOM, HeatTrendBuffer.classifyMarginKind(620, 0, 673, 673));

        assertEquals(MarginKind.OVERHEAT_REJECTED, HeatTrendBuffer.classifyMarginKind(500, 573, 673, 674));
        assertEquals(MarginKind.OVERHEAT_REJECTED, HeatTrendBuffer.classifyMarginKind(620, 0, 673, 674));
        assertEquals(MarginKind.OVERHEAT_REJECTED, HeatTrendBuffer.classifyMarginKind(674, 573, 673, 0));
    }

    @Test
    void equalNegativeMarginsKeepTheirDistinctMeaningsAfterTheHistoryWraps() {
        HeatTrendBuffer buffer = new HeatTrendBuffer();
        long tick = 0L;
        for (int i = 0; i < HeatTrendBuffer.CAPACITY; i++) {
            buffer.recordSample(tick, 600, 0, 673, 20L, 100L, 0L);
            tick += HeatTrendBuffer.SAMPLE_INTERVAL_TICKS;
        }
        buffer.recordSample(tick, 500, 573, 673, 0, 20L, 100L, 0L);
        buffer.recordSample(tick + HeatTrendBuffer.SAMPLE_INTERVAL_TICKS, 620, 573, 673, 746, 20L, 100L, 0L);

        int last = buffer.size() - 1;
        assertEquals(MarginKind.RATING_HEADROOM, buffer.marginKind(0));
        assertEquals(-73, buffer.safetyMarginK(last - 1));
        assertEquals(-73, buffer.safetyMarginK(last));
        assertEquals(MarginKind.PROCESS_HEADROOM, buffer.marginKind(last - 1));
        assertEquals(MarginKind.OVERHEAT_REJECTED, buffer.marginKind(last));
    }

    @Test
    void mapsHoverCursorFractionAndAgeAcrossPartialAndFullThirtySecondWindows() {
        HeatTrendBuffer buffer = new HeatTrendBuffer();
        buffer.recordSample(0L, 400, 573, 673, 500L, 2048L, 20L);
        buffer.recordSample(5L, 500, 573, 673, 700L, 2048L, 20L);
        buffer.recordSample(10L, 600, 573, 673, 900L, 2048L, 20L);

        assertEquals(2, buffer.indexAtFraction(1.0D));
        assertEquals(0, buffer.indexAtFraction(0.0D));
        assertEquals(0.50D, buffer.ageSeconds(0), 1e-9D);
        assertEquals(0.25D, buffer.ageSeconds(1), 1e-9D);
        assertEquals(0.00D, buffer.ageSeconds(2), 1e-9D);
    }

    @Test
    void sidePanelResolveMergesButtonsIntoExistingSingleColumnWithoutDuplicatingContainers() {
        ModularPanel panel = ModularPanel.defaultPanel("test_heat_panel", 198, 202);
        PosGuiData guiData = mock(PosGuiData.class);
        PanelSyncManager syncManager = mock(PanelSyncManager.class);

        SidePanel multiblockSide = new SidePanel(guiData, syncManager);
        multiblockSide.add(new ButtonWidget<>().name("btn_structure").size(18, 18));
        multiblockSide.attachTo(panel);

        SidePanel mteSide = SidePanel.resolve(guiData, syncManager, panel);
        mteSide.add(new ButtonWidget<>().name("btn_heat_trend").size(18, 18));
        mteSide.attachTo(panel);

        assertEquals(1, panel.getChildren().size());
        IWidget column = panel.getChildren().get(0);
        IWidget content = column.getChildren().get(0);
        assertEquals(2, content.getChildren().size());
    }

    @Test
    void mixedTierHatchesUseThreatenedHatchLimitForActiveOverheatMarginEvenWhileHigherHatchIsHot() {
        StubEndpointHatch ulvHatch = new StubEndpointHatch(350, 473);
        StubEndpointHatch mvHatch = new StubEndpointHatch(800, 873);
        ulvHatch.warning.record(673, 473, 10L, false);
        List<IHeatable> hatches = Arrays.asList(ulvHatch, mvHatch);

        int threatenedMax = HeatHatchUtil.getTrendMaxTemperatureK(hatches, 20L);
        int attempt = HeatHatchUtil.getTrendOverheatAttemptK(hatches, 20L);
        assertEquals(473, threatenedMax);
        assertEquals(673, attempt);
        assertEquals(-200, HeatTrendBuffer.computeSafetyMarginK(800, 0, threatenedMax, attempt));

        int expiredMax = HeatHatchUtil.getTrendMaxTemperatureK(hatches, 60L);
        int expiredAttempt = HeatHatchUtil.getTrendOverheatAttemptK(hatches, 60L);
        assertEquals(873, expiredMax);
        assertEquals(0, expiredAttempt);
        assertEquals(73, HeatTrendBuffer.computeSafetyMarginK(800, 0, expiredMax, expiredAttempt));
    }

    private static final class StubEndpointHatch implements IHeatable, IThermalEndpoint {
        private final int tempK;
        private final int maxTempK;
        private final OverheatWarning warning = new OverheatWarning();

        StubEndpointHatch(int tempK, int maxTempK) {
            this.tempK = tempK;
            this.maxTempK = maxTempK;
        }

        @Override public OverheatWarning getOverheatWarning() { return warning; }
        @Override public long getUsableHeat(int requiredTemperature) { return 0L; }
        @Override public long tryConsumeHeat(long amount, int requiredTemperature, boolean simulate) { return 0L; }
        @Override public RecipeFailureCode getLastThermalFailure() { return RecipeFailureCode.NONE; }
        @Override public long transferHeat(long heatToTransfer, int sourceTemperature) { return 0L; }
        @Override public long changeHeat(long heatToAdd) { return 0L; }
        @Override public long getHeatStored() { return 100L; }
        @Override public long getHeatCapacity() { return 1000L; }
        @Override public int getTemperature() { return tempK; }
        @Override public void setTemperature(int temperature) {}
        @Override public int getMaxTemperature() { return maxTempK; }
        @Override public void setMaxTemperature(int maxTemperature) {}
        @Override public boolean canAcceptHeat() { return true; }
        @Override public boolean canOutputHeat() { return false; }
    }
}
