package gregtech.integration.theoneprobe.provider;

import net.minecraft.util.text.TextFormatting;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearReactorDisplayHelperTest {

    @Test
    void heatPercentPreventsIntOverflowAndHandlesInvalidBounds() {
        assertEquals(0, NuclearReactorDisplayHelper.computeHeatPercent(100, 0));
        assertEquals(0, NuclearReactorDisplayHelper.computeHeatPercent(100, -5));
        assertEquals(0, NuclearReactorDisplayHelper.computeHeatPercent(-50, 1000));
        assertEquals(0, NuclearReactorDisplayHelper.computeHeatPercent(0, 1000));
        assertEquals(50, NuclearReactorDisplayHelper.computeHeatPercent(500, 1000));
        // Previously (50_000_000 * 100) overflowed 32-bit int!
        assertEquals(50, NuclearReactorDisplayHelper.computeHeatPercent(50_000_000, 100_000_000));
        assertEquals(100, NuclearReactorDisplayHelper.computeHeatPercent(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, NuclearReactorDisplayHelper.computeHeatPercent(Integer.MAX_VALUE, 1));
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0x44FF44, false",
            "39, 0x44FF44, false",
            "40, 0xFFFF00, false",
            "69, 0xFFFF00, false",
            "70, 0xFFAA00, false",
            "84, 0xFFAA00, false",
            "85, 0xFFAA00, true",
            "89, 0xFFAA00, true",
            "90, 0xFF4444, true",
            "100, 0xFF4444, true"
    })
    void barColorAndOverheatWarningMatchExactThresholds(int percent, String colorHex, boolean warning) {
        int expectedColor = Integer.parseInt(colorHex.substring(2), 16);
        assertEquals(expectedColor, NuclearReactorDisplayHelper.heatBarColor(percent));
        assertEquals(warning, NuclearReactorDisplayHelper.isOverheatWarning(percent));
    }

    @Test
    void formatsCompactNumbersEnergyOutputAndHeatSuffix() {
        assertEquals("999", NuclearReactorDisplayHelper.formatCompactNumber(999L));
        assertEquals("1.0K", NuclearReactorDisplayHelper.formatCompactNumber(1_000L));
        assertEquals("1.0M", NuclearReactorDisplayHelper.formatCompactNumber(1_000_000L));
        assertEquals("2.5M", NuclearReactorDisplayHelper.formatCompactNumber(2_500_000L));

        assertEquals("1234567", NuclearReactorDisplayHelper.formatEnergyOutput(1_234_567L, true));
        assertEquals("9999", NuclearReactorDisplayHelper.formatEnergyOutput(9_999L, false));
        assertEquals("10.0K", NuclearReactorDisplayHelper.formatEnergyOutput(10_000L, false));
        assertEquals("1.0M", NuclearReactorDisplayHelper.formatEnergyOutput(1_000_000L, false));

        assertEquals("5000 / 9999 HU", NuclearReactorDisplayHelper.formatHeatSuffix(5_000, 9_999, false));
        assertEquals("5.0K / 10.0K HU", NuclearReactorDisplayHelper.formatHeatSuffix(5_000, 10_000, false));
        assertEquals("5000 / 20000 HU", NuclearReactorDisplayHelper.formatHeatSuffix(5_000, 20_000, true));
        assertEquals("5.0K / 20.0K HU", NuclearReactorDisplayHelper.formatHeatSuffix(5_000, 20_000, false));
    }

    @Test
    void formatsReactorStatusAndChecksComponentsAndDepletion() {
        assertEquals(TextFormatting.RED + "✗ " + TextFormatting.BOLD + "反应堆熔毁",
                NuclearReactorDisplayHelper.formatReactorStatus(true, true));
        assertEquals(TextFormatting.GREEN + "✓ " + TextFormatting.BOLD + "运行中",
                NuclearReactorDisplayHelper.formatReactorStatus(false, true));
        assertEquals(TextFormatting.GRAY + "○ " + TextFormatting.BOLD + "待机",
                NuclearReactorDisplayHelper.formatReactorStatus(false, false));

        assertFalse(NuclearReactorDisplayHelper.hasAnyComponents(0, 0, 0, 0));
        assertTrue(NuclearReactorDisplayHelper.hasAnyComponents(1, 0, 0, 0));
        assertTrue(NuclearReactorDisplayHelper.hasAnyComponents(0, 1, 0, 0));
        assertTrue(NuclearReactorDisplayHelper.hasAnyComponents(0, 0, 1, 0));
        assertTrue(NuclearReactorDisplayHelper.hasAnyComponents(0, 0, 0, 1));

        assertFalse(NuclearReactorDisplayHelper.isComponentDepleted(10, 0));
        assertFalse(NuclearReactorDisplayHelper.isComponentDepleted(9, 10));
        assertTrue(NuclearReactorDisplayHelper.isComponentDepleted(10, 10));
        assertTrue(NuclearReactorDisplayHelper.isComponentDepleted(11, 10));
    }
}
