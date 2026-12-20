package gregtech.common.metatileentities.multi.electric;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiblockOverclockCoilAndFurnaceTest {

    @Test
    void blastTemperatureAppliesBonusAboveMvAndClampsBounds() {
        assertEquals(1800, MultiblockOverclockHelper.computeBlastTemperature(1800, 0));
        assertEquals(1800, MultiblockOverclockHelper.computeBlastTemperature(1800, 1));
        assertEquals(1800, MultiblockOverclockHelper.computeBlastTemperature(1800, 2));
        assertEquals(1900, MultiblockOverclockHelper.computeBlastTemperature(1800, 3));
        assertEquals(2000, MultiblockOverclockHelper.computeBlastTemperature(1800, 4));
        assertEquals(100, MultiblockOverclockHelper.computeBlastTemperature(-100, 3));
        assertEquals(1800, MultiblockOverclockHelper.computeBlastTemperature(1800, Integer.MIN_VALUE));
        assertEquals(Integer.MAX_VALUE,
                MultiblockOverclockHelper.computeBlastTemperature(Integer.MAX_VALUE - 50, 3));
    }

    @Test
    void blastTemperatureSufficiencyChecksExactThreshold() {
        assertFalse(MultiblockOverclockHelper.isBlastTemperatureSufficient(1799, 1800));
        assertTrue(MultiblockOverclockHelper.isBlastTemperatureSufficient(1800, 1800));
        assertTrue(MultiblockOverclockHelper.isBlastTemperatureSufficient(1801, 1800));
        assertTrue(MultiblockOverclockHelper.isBlastTemperatureSufficient(0, 0));
        assertFalse(MultiblockOverclockHelper.isBlastTemperatureSufficient(0, 1));
        assertTrue(MultiblockOverclockHelper.isBlastTemperatureSufficient(500, -10));
        assertFalse(MultiblockOverclockHelper.isBlastTemperatureSufficient(-1, 0));
        assertTrue(MultiblockOverclockHelper.isBlastTemperatureSufficient(Integer.MAX_VALUE, Integer.MAX_VALUE));
    }

    @ParameterizedTest
    @CsvSource({
            "32, 1, 16",
            "32, 2, 8",
            "32, 0, 16",
            "32, -2, 16",
            "7, 1, 4",
            "8, 1, 4",
            "16, 1, 8",
            "-16, 1, 4"
    })
    void smelterEUtGuardsNonPositiveDiscountAndParallel(int parallel, int discount, int expected) {
        int actual = MultiblockOverclockHelper.getSmelterEUtForParallel(parallel, discount);
        assertEquals(expected, actual);
    }

    @Test
    void smelterMaxParallelRejectsNonPositiveAndSaturates() {
        assertEquals(0, MultiblockOverclockHelper.getSmelterMaxParallel(0, 32));
        assertEquals(0, MultiblockOverclockHelper.getSmelterMaxParallel(-1, 32));
        assertEquals(0, MultiblockOverclockHelper.getSmelterMaxParallel(2, 0));
        assertEquals(0, MultiblockOverclockHelper.getSmelterMaxParallel(2, -16));
        assertEquals(32, MultiblockOverclockHelper.getSmelterMaxParallel(1, 32));
        assertEquals(64, MultiblockOverclockHelper.getSmelterMaxParallel(4, 16));
        assertEquals(Integer.MAX_VALUE, MultiblockOverclockHelper.getSmelterMaxParallel(100_000_000, 32));
        assertEquals(Integer.MAX_VALUE, MultiblockOverclockHelper.getSmelterMaxParallel(Integer.MAX_VALUE, 2));
    }

    @Test
    void smelterDurationClampsToValidPositiveRange() {
        assertEquals(1, MultiblockOverclockHelper.getSmelterDurationForParallel(0, 32));
        assertEquals(1, MultiblockOverclockHelper.getSmelterDurationForParallel(-5, 32));
        assertEquals(256, MultiblockOverclockHelper.getSmelterDurationForParallel(32, 32));
        assertEquals(128, MultiblockOverclockHelper.getSmelterDurationForParallel(16, 32));
        assertEquals(256, MultiblockOverclockHelper.getSmelterDurationForParallel(1, 0));
        assertEquals(256, MultiblockOverclockHelper.getSmelterDurationForParallel(1, -4));
        assertEquals(1, MultiblockOverclockHelper.getSmelterDurationForParallel(1, 1000));
        assertEquals(Integer.MAX_VALUE, MultiblockOverclockHelper.getSmelterDurationForParallel(10_000_000, 1));
    }

    @Test
    void pyrolyseSpeedMatchesCoilTiersAndSaturates() {
        assertEquals(0, MultiblockOverclockHelper.computePyrolyseSpeed(-2));
        assertEquals(0, MultiblockOverclockHelper.computePyrolyseSpeed(-1));
        assertEquals(75, MultiblockOverclockHelper.computePyrolyseSpeed(0));
        assertEquals(100, MultiblockOverclockHelper.computePyrolyseSpeed(1));
        assertEquals(150, MultiblockOverclockHelper.computePyrolyseSpeed(2));
        assertEquals(200, MultiblockOverclockHelper.computePyrolyseSpeed(3));
        assertEquals(250, MultiblockOverclockHelper.computePyrolyseSpeed(4));
        assertEquals(Integer.MAX_VALUE, MultiblockOverclockHelper.computePyrolyseSpeed(50_000_000));
    }

    @Test
    void pyrolyseDurationScalesAndClampsOverflowAndNegativeTiers() {
        assertEquals(120, MultiblockOverclockHelper.scalePyrolyseDuration(120, -1));
        assertEquals(120, MultiblockOverclockHelper.scalePyrolyseDuration(120, -3));
        assertEquals(133, MultiblockOverclockHelper.scalePyrolyseDuration(100, 0));
        assertEquals(1, MultiblockOverclockHelper.scalePyrolyseDuration(0, 0));
        assertEquals(Integer.MAX_VALUE, MultiblockOverclockHelper.scalePyrolyseDuration(2_000_000_000, 0));
        assertEquals(100, MultiblockOverclockHelper.scalePyrolyseDuration(100, 1));
        assertEquals(66, MultiblockOverclockHelper.scalePyrolyseDuration(100, 2));
        assertEquals(50, MultiblockOverclockHelper.scalePyrolyseDuration(100, 3));
        assertEquals(1, MultiblockOverclockHelper.scalePyrolyseDuration(1, 10));
        assertEquals(2_000_000_000, MultiblockOverclockHelper.scalePyrolyseDuration(2_000_000_000, 1));
    }

    @Test
    void largePyrolyserEUtNeverDropsBelowOneForPositiveInput() {
        assertEquals(100L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(100L, 0));
        assertEquals(100L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(100L, 1));
        assertEquals(0L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(0L, 5));
        assertEquals(-20L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(-20L, 5));
        assertEquals(95L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(100L, 2));
        assertEquals(55L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(100L, 10));
        assertEquals(50L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(100L, 11));
        assertEquals(1L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(100L, 21));
        assertEquals(1L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(100L, 30));
        assertEquals(1L, MultiblockOverclockHelper.scaleLargePyrolyserEUt(1L, 5));
    }

    @Test
    void crackingEnergyPercentAndScaledEUtClampAtBounds() {
        assertEquals(100L, MultiblockOverclockHelper.computeCrackingEnergyPercent(-1));
        assertEquals(100L, MultiblockOverclockHelper.computeCrackingEnergyPercent(0));
        assertEquals(90L, MultiblockOverclockHelper.computeCrackingEnergyPercent(1));
        assertEquals(50L, MultiblockOverclockHelper.computeCrackingEnergyPercent(5));
        assertEquals(30L, MultiblockOverclockHelper.computeCrackingEnergyPercent(7));
        assertEquals(20L, MultiblockOverclockHelper.computeCrackingEnergyPercent(8));
        assertEquals(20L, MultiblockOverclockHelper.computeCrackingEnergyPercent(10));
        assertEquals(20L, MultiblockOverclockHelper.computeCrackingEnergyPercent(Integer.MAX_VALUE));
        assertEquals(100L, MultiblockOverclockHelper.scaleCrackingEUt(100L, -1));
        assertEquals(100L, MultiblockOverclockHelper.scaleCrackingEUt(100L, 0));
        assertEquals(0L, MultiblockOverclockHelper.scaleCrackingEUt(0L, 3));
        assertEquals(-10L, MultiblockOverclockHelper.scaleCrackingEUt(-10L, 3));
        assertEquals(90L, MultiblockOverclockHelper.scaleCrackingEUt(100L, 1));
        assertEquals(50L, MultiblockOverclockHelper.scaleCrackingEUt(100L, 5));
        assertEquals(48L, MultiblockOverclockHelper.scaleCrackingEUt(240L, 8));
        assertEquals(20L, MultiblockOverclockHelper.scaleCrackingEUt(100L, 10));
        assertEquals(2L, MultiblockOverclockHelper.scaleCrackingEUt(6L, 15));
        assertEquals(Long.MAX_VALUE / 5L + 1L,
                MultiblockOverclockHelper.scaleCrackingEUt(Long.MAX_VALUE, Integer.MAX_VALUE));
    }
}
