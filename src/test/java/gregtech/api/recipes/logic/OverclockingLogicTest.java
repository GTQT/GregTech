package gregtech.api.recipes.logic;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverclockingLogicTest {

    @Test
    void preservesLongPrecisionAndRejectsAnUnrepresentableUpgrade() {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        long base = Long.MAX_VALUE / 4 + 1;
        params.initialize(base, 24, 1);

        OverclockingLogic.standardOC(params, result, Long.MAX_VALUE, 0.5, 4);

        assertEquals(base, result.eut());
        assertEquals(base, result.parallelEUt());
        assertEquals(24, result.duration());
    }

    @Test
    void coilDoesNotChargeForAnUpgradeThatCannotFitInOneTick() {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        params.initialize(128, 3, 2);

        OverclockingLogic.heatingCoilNonSubTickOC(params, result, 8192, 3600, 1800);

        assertEquals(128, result.eut());
        assertEquals(3, result.duration());
    }

    @Test
    void fallingBelowOneTickUsesOneTickForBothSubTickModes() {
        OCParams params = new OCParams();
        OCResult single = new OCResult();
        OCResult parallel = new OCResult();
        params.initialize(128, 3, 1);

        OverclockingLogic.subTickNonParallelOC(params, single, 8192, 0.25, 4);
        OverclockingLogic.subTickParallelOC(params, parallel, 8192, 0.25, 4);

        assertEquals(1, single.duration());
        assertEquals(32, single.eut());
        assertEquals(1, parallel.duration());
        assertEquals(4, parallel.parallel());
        assertEquals(512, parallel.parallelEUt());
    }

    @ParameterizedTest
    @CsvSource({ "100, 20, 2", "15, 13, 4", "13, 9, 8" })
    void standardFractionalScalingRoundsOnlyAfterVoltageAndDurationChecks(long max, long eut, int duration) {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        params.initialize(9, 8, 2);

        OverclockingLogic.standardOC(params, result, max, 0.5, 1.5);

        assertEquals(eut, result.eut());
        assertEquals(duration, result.duration());
        assertEquals(result.eut(), result.parallelEUt());
    }

    @Test
    void fractionalVoltageBeyondLongRangeLeavesTheOriginalRecipeUnchanged() {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        long originalEUt = Long.MAX_VALUE / 2 + 1;
        params.initialize(originalEUt, 32, 2);

        OverclockingLogic.standardOC(params, result, Long.MAX_VALUE, 0.5, 2.5);

        assertEquals(originalEUt, result.eut());
        assertEquals(32, result.duration());
    }

    @ParameterizedTest
    @CsvSource({ "16, 8, 0.5, 4, 80, 64, 4", "1, 3, 0.25, 4, 100, 1, 3",
            "1, 4, 0.5, 0.5, 100, 1, 4", "24, 1, 0.5, 0.25, 6, 24, 1" })
    void subTickSingleRunRespectsBothVoltageAndMinimumEnergy(long base, int duration, double durationFactor,
                                                           double voltageFactor, long max, long eut, int ticks) {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        params.initialize(base, duration, 3);

        OverclockingLogic.subTickNonParallelOC(params, result, max, durationFactor, voltageFactor);

        assertEquals(eut, result.eut());
        assertEquals(ticks, result.duration());
        assertEquals(0, result.parallel());
    }

    @Test
    void subTickParallelUsesTheRemainingVoltageForBatches() {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        params.initialize(16, 8, 6);

        OverclockingLogic.subTickParallelOC(params, result, 16384, 0.5, 4);

        assertEquals(1024, result.eut());
        assertEquals(1, result.duration());
        assertEquals(4, result.parallel());
        assertEquals(16384, result.parallelEUt());
    }

    @ParameterizedTest
    @CsvSource({ "4, 5400, 5, 8192, 128, 16, 8192, 1", "3, 5400, 1, 8192, 32, 4, 128, 1",
            "1, 1800, 2, 8192, 32, 4, 512, 1", "8, 1800, 1, 100, 32, 1, 32, 8" })
    void heatingCoilsUsePerfectBatchesBeforeStandardBatches(int duration, int provided, int attempts,
                                                            long max, long eut, int parallel, long total, int ticks) {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        params.initialize(32, duration, attempts);

        OverclockingLogic.heatingCoilOC(params, result, max, provided, 1800);

        assertEquals(eut, result.eut());
        assertEquals(parallel, result.parallel());
        assertEquals(total, result.parallelEUt());
        assertEquals(ticks, result.duration());
    }

    @ParameterizedTest
    @CsvSource({ "5400, 8192, 128, 2", "1800, 8192, 512, 2", "1800, 64, 32, 8" })
    void heatingWithoutSubTickPreservesVoltageAndTickLimits(int provided, long max, long eut, int duration) {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        params.initialize(32, 8, 2);

        OverclockingLogic.heatingCoilNonSubTickOC(params, result, max, provided, 1800);

        assertEquals(eut, result.eut());
        assertEquals(duration, result.duration());
        assertEquals(0, result.parallel());
    }

    @Test
    void coilEnergyDiscountStartsAtTheRequiredThresholdAndUsesEachExtraStep() {
        assertEquals(1000, OverclockingLogic.applyCoilEUtDiscount(1000, 4500, 899));
        assertEquals(1000, OverclockingLogic.applyCoilEUtDiscount(1000, 2699, 1800));
        assertEquals(1000, OverclockingLogic.applyCoilEUtDiscount(1000, 1700, 1800));

        long atThreshold = OverclockingLogic.applyCoilEUtDiscount(1000, 2700, 1800);
        long twoSteps = OverclockingLogic.applyCoilEUtDiscount(1000, 3600, 1800);
        assertEquals(950, atThreshold);
        assertEquals(902, twoSteps);
    }

    @Property
    void standardOverclocksOnlyTradeDurationForPowerInsideBounds(
            @ForAll @LongRange(min = 1) long eut,
            @ForAll @IntRange(min = 1) int duration,
            @ForAll @IntRange(min = 0, max = 32) int requested) {
        OCParams params = new OCParams();
        OCResult previous = new OCResult();
        OCResult result = new OCResult();
        params.initialize(eut, duration, requested);
        OverclockingLogic.standardOC(params, previous, Long.MAX_VALUE, 0.5, 4);
        params.setOcAmount(requested + 1);
        OverclockingLogic.standardOC(params, result, Long.MAX_VALUE, 0.5, 4);

        assertTrue(previous.eut() >= eut);
        assertTrue(previous.duration() <= duration);
        assertTrue(result.eut() >= previous.eut());
        assertTrue(result.duration() >= 1 && result.duration() <= previous.duration());
        assertEquals(0, result.parallel());
    }
}
