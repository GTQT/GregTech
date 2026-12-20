package gregtech.api.pattern.element;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureElementLogicHelperTest {

    @Test
    void formatTooltipLineAndFilterAndTierValidation() {
        assertEquals("", StructureElementLogicHelper.formatTooltipLine(null, null));
        assertEquals("tip", StructureElementLogicHelper.formatTooltipLine("tip", new Object[0]));
        assertEquals("tip 1 x", StructureElementLogicHelper.formatTooltipLine("tip", new Object[]{1, "x"}));
        List<String> filtered = StructureElementLogicHelper.filterNonNullNonEmpty(
                Arrays.asList(null, "", "a", "b"), String::isEmpty);
        assertEquals(Arrays.asList("a", "b"), filtered);
        assertTrue(StructureElementLogicHelper.filterNonNullNonEmpty(null, s -> false).isEmpty());
        assertEquals(2, StructureElementLogicHelper.validateTierIndex(2, 5));
        assertThrows(IllegalArgumentException.class, () -> StructureElementLogicHelper.validateTierIndex(-1, 5));
        assertThrows(IllegalArgumentException.class, () -> StructureElementLogicHelper.validateTierIndex(5, 5));
    }

    @Test
    void resolveSurvivalStepCoversAllOutcomesAndMidDrainFailure() {
        assertEquals(StructureElementLogicHelper.SURVIVAL_SKIP,
                StructureElementLogicHelper.resolveSurvivalStep(true, false, false, false, false, false));
        assertEquals(StructureElementLogicHelper.SURVIVAL_REJECT_CONTINUE,
                StructureElementLogicHelper.resolveSurvivalStep(false, false, true, true, true, true));
        assertEquals(StructureElementLogicHelper.SURVIVAL_REJECT_CONTINUE,
                StructureElementLogicHelper.resolveSurvivalStep(false, true, false, true, true, true));
        assertEquals(StructureElementLogicHelper.SURVIVAL_REJECT,
                StructureElementLogicHelper.resolveSurvivalStep(false, true, true, false, true, true));
        assertEquals(StructureElementLogicHelper.SURVIVAL_REJECT,
                StructureElementLogicHelper.resolveSurvivalStep(false, true, true, true, false, true));
        assertEquals(StructureElementLogicHelper.SURVIVAL_ACCEPT,
                StructureElementLogicHelper.resolveSurvivalStep(false, true, true, true, true, true));
        assertThrows(IllegalStateException.class,
                () -> StructureElementLogicHelper.resolveSurvivalStep(false, true, true, true, true, false));
    }

    @Test
    void laserTierBoundsCheck() {
        assertFalse(StructureElementLogicHelper.matchesLaserOutputTier(-1, 0, true));
        assertTrue(StructureElementLogicHelper.matchesLaserOutputTier(5, 4, true));
        assertFalse(StructureElementLogicHelper.matchesLaserOutputTier(5, 4, false));
    }

    @Test
    void energyZeroAndLaserEqualityBoundaries() {
        assertTrue(StructureElementLogicHelper.matchesEnergyOutput(0L, 0L, 0L, true));
        assertFalse(StructureElementLogicHelper.matchesEnergyOutput(0L, 4L, 10L, true));
        assertFalse(StructureElementLogicHelper.matchesEnergyOutput(4L, 0L, 10L, true));
        assertTrue(StructureElementLogicHelper.matchesEnergyOutput(5L, 2L, 10L, true));
        assertFalse(StructureElementLogicHelper.matchesEnergyOutput(4L, 2L, 10L, true));

        assertTrue(StructureElementLogicHelper.matchesLaserOutputTier(4, 4, true));
        assertFalse(StructureElementLogicHelper.matchesLaserOutputTier(3, 4, true));
        assertTrue(StructureElementLogicHelper.matchesLaserOutputTier(4, 4, false));
        assertTrue(StructureElementLogicHelper.matchesLaserOutputTier(3, 4, false));
    }

    @Property(tries = 100)
    void matchesEnergyOutputMatchesBigIntegerMath(
            @ForAll @IntRange(min = -2, max = 1_000_000) int voltage,
            @ForAll @IntRange(min = -2, max = 1_000_000) int amperage,
            @ForAll long target,
            @ForAll boolean minimumThroughput) {
        long v = voltage == 1_000_000 ? Long.MAX_VALUE / 2 : voltage;
        long a = amperage == 1_000_000 ? 1000L : amperage;
        boolean actual = StructureElementLogicHelper.matchesEnergyOutput(v, a, target, minimumThroughput);
        boolean expected;
        if (v < 0L || a < 0L) {
            expected = false;
        } else if (!minimumThroughput) {
            expected = v <= target;
        } else {
            BigInteger prod = BigInteger.valueOf(v).multiply(BigInteger.valueOf(a));
            expected = prod.compareTo(BigInteger.valueOf(target)) >= 0;
        }
        assertEquals(expected, actual);
    }
}
