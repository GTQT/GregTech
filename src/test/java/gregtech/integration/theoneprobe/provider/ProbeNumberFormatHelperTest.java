package gregtech.integration.theoneprobe.provider;

import mcjty.theoneprobe.api.NumberFormat;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbeNumberFormatHelperTest {

    @Test
    void compactSelectionRespectsExactFlagAndTenThousandThreshold() {
        assertFalse(ProbeNumberFormatHelper.shouldUseCompact(9_999L, false));
        assertTrue(ProbeNumberFormatHelper.shouldUseCompact(10_000L, false));
        assertFalse(ProbeNumberFormatHelper.shouldUseCompact(10_000L, true));
        assertFalse(ProbeNumberFormatHelper.shouldUseCompact(-9_999L, false));
        assertTrue(ProbeNumberFormatHelper.shouldUseCompact(-10_000L, false));
        assertFalse(ProbeNumberFormatHelper.shouldUseCompact(-10_000L, true));

        assertEquals(NumberFormat.COMMAS,
                ProbeNumberFormatHelper.selectProgressFormat(9_999L, false, NumberFormat.COMMAS));
        assertEquals(NumberFormat.COMPACT,
                ProbeNumberFormatHelper.selectProgressFormat(10_000L, false, NumberFormat.COMMAS));
        assertEquals(NumberFormat.FULL,
                ProbeNumberFormatHelper.selectProgressFormat(10_000L, true, NumberFormat.FULL));
    }

    @Test
    void formatsSuffixesFluidsAndEuValuesInExactAndCompactModes() {
        assertEquals(" / 9,999 EU",
                ProbeNumberFormatHelper.formatProgressSuffix(9_999L, false, NumberFormat.COMMAS, " EU", "EU"));
        assertTrue(ProbeNumberFormatHelper.formatProgressSuffix(25_000L, false, NumberFormat.COMMAS, " EU", "EU")
                .startsWith(" / "));
        assertEquals(" / 25,000 EU",
                ProbeNumberFormatHelper.formatProgressSuffix(25_000L, true, NumberFormat.COMMAS, " EU", "EU"));

        assertEquals("9,999 L", ProbeNumberFormatHelper.formatFluidAmount(9_999L, false));
        assertEquals("25,000 L", ProbeNumberFormatHelper.formatFluidAmount(25_000L, true));
        assertTrue(ProbeNumberFormatHelper.formatFluidAmount(25_000L, false).endsWith("L"));

        assertEquals("512 EU/t", ProbeNumberFormatHelper.formatEuPerTick(512L, false));
        assertEquals("20,480 EU/t", ProbeNumberFormatHelper.formatEuPerTick(20_480L, true));
        assertTrue(ProbeNumberFormatHelper.formatEuPerTick(20_480L, false).endsWith("EU/t"));
    }

    @Test
    void feDisplayAndSaturatingMultiplyPrevent32BitAnd64BitOverflow() {
        assertEquals(0L, ProbeNumberFormatHelper.toFeDisplay(0L, 16L, 4));
        assertEquals(0L, ProbeNumberFormatHelper.toFeDisplay(32L, 0L, 4));
        assertEquals(0L, ProbeNumberFormatHelper.toFeDisplay(32L, 16L, 0));
        assertEquals(0L, ProbeNumberFormatHelper.toFeDisplay(-32L, 16L, 4));

        // UIV 16A x 4 FE/EU = 2,147,483,648 (previously overflowed 32-bit int to -2,147,483,648)
        assertEquals(2_147_483_648L, ProbeNumberFormatHelper.toFeDisplay(33_554_432L, 16L, 4));
        assertEquals(Long.MAX_VALUE, ProbeNumberFormatHelper.toFeDisplay(Long.MAX_VALUE / 2L, 4L, 4));
        assertEquals(Long.MAX_VALUE, ProbeNumberFormatHelper.saturatingMultiply(Long.MAX_VALUE, 2L));
        assertEquals(0L, ProbeNumberFormatHelper.saturatingMultiply(-1L, 5L));
        assertEquals(0L, ProbeNumberFormatHelper.saturatingMultiply(5L, -1L));
        assertEquals(42L, ProbeNumberFormatHelper.saturatingMultiply(6L, 7L));
    }

    @Test
    void pipeTotalsUseLongArithmeticAndIgnoreNegativeOrNullAmounts() {
        assertEquals(0L, ProbeNumberFormatHelper.totalPipeCapacity(0, 4));
        assertEquals(0L, ProbeNumberFormatHelper.totalPipeCapacity(1000, 0));
        assertEquals(0L, ProbeNumberFormatHelper.totalPipeCapacity(-100, 4));
        // 9 channels x 500,000,000 L = 4,500,000,000 L (previously overflowed 32-bit int!)
        assertEquals(4_500_000_000L, ProbeNumberFormatHelper.totalPipeCapacity(500_000_000, 9));

        assertEquals(0L, ProbeNumberFormatHelper.sumFluidAmounts(null));
        assertEquals(0L, ProbeNumberFormatHelper.sumFluidAmounts(new int[0]));
        assertEquals(3_000_000_000L,
                ProbeNumberFormatHelper.sumFluidAmounts(new int[] { 1_500_000_000, -50, 0, 1_500_000_000 }));
        assertEquals(50L, ProbeNumberFormatHelper.averagePerTickFromPerSec(1000L));
        assertFalse(ProbeNumberFormatHelper.hasValidCapacity(0L));
        assertFalse(ProbeNumberFormatHelper.hasValidCapacity(-5L));
        assertTrue(ProbeNumberFormatHelper.hasValidCapacity(1L));
    }

    @Test
    void temperatureOpticalSteamFuelPollutionAndTickStatsHandleEdges() {
        assertEquals(0, ProbeNumberFormatHelper.computeTemperaturePercent(100, 0));
        assertEquals(0, ProbeNumberFormatHelper.computeTemperaturePercent(-10, 100));
        assertEquals(50, ProbeNumberFormatHelper.computeTemperaturePercent(50_000_000, 100_000_000));
        assertEquals(100, ProbeNumberFormatHelper.computeTemperaturePercent(150, 100));
        assertEquals("2.50%", ProbeNumberFormatHelper.formatHeatLossPercent(0.025F));

        assertEquals(0, ProbeNumberFormatHelper.toOpticalSignalPercent(Double.NaN));
        assertEquals(0, ProbeNumberFormatHelper.toOpticalSignalPercent(-0.1D));
        assertEquals(76, ProbeNumberFormatHelper.toOpticalSignalPercent(0.756D));
        assertEquals(100, ProbeNumberFormatHelper.toOpticalSignalPercent(1.5D));

        assertEquals(0, ProbeNumberFormatHelper.toSteamPerTick(0));
        assertEquals(0, ProbeNumberFormatHelper.toSteamPerTick(-20));
        assertEquals(12, ProbeNumberFormatHelper.toSteamPerTick(125));
    }

    @Test
    void fuelPercentPollutionLineAndAverageTickNanosValidateInputs() {
        assertEquals(0, ProbeNumberFormatHelper.toFuelPercent(Double.NaN));
        assertEquals(0, ProbeNumberFormatHelper.toFuelPercent(-0.2D));
        assertEquals(49, ProbeNumberFormatHelper.toFuelPercent(0.499D));
        assertEquals(100, ProbeNumberFormatHelper.toFuelPercent(1.2D));

        assertEquals("{*gregtech.top.pollution*} 800.00/s (2.000 flux/s)",
                ProbeNumberFormatHelper.formatPollutionLine(800.0D));

        assertTrue(Double.isNaN(ProbeNumberFormatHelper.computeAverageTickNanos(null, 20)));
        assertTrue(Double.isNaN(ProbeNumberFormatHelper.computeAverageTickNanos(new double[] { 100.0D }, 20)));
        assertTrue(Double.isNaN(ProbeNumberFormatHelper.computeAverageTickNanos(new double[] { 100.0D, 50.0D }, 0)));
        assertEquals(25.0D,
                ProbeNumberFormatHelper.computeAverageTickNanos(new double[] { 500.0D, 80.0D }, 20), 1.0E-9D);
    }
}
