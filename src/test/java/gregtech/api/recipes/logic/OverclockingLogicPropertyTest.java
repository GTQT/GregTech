package gregtech.api.recipes.logic;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertTrue;

class OverclockingLogicPropertyTest {

    @Property
    void standardOCRespectsVoltageBoundsAndMonotonicityInMaxVoltage(
            @ForAll @LongRange(min = 1, max = 1_000_000_000L) long eut,
            @ForAll @IntRange(min = 1, max = 100_000) int duration,
            @ForAll @IntRange(min = 0, max = 10) int ocAmount,
            @ForAll @LongRange(min = 1, max = 1_000_000_000L) long extraVoltage) {
        long maxLow = eut;
        long maxHigh = eut + extraVoltage;
        OCParams params = new OCParams();
        OCResult low = new OCResult();
        OCResult high = new OCResult();
        params.initialize(eut, duration, ocAmount);

        OverclockingLogic.standardOC(params, low, maxLow, 0.5, 4.0);
        OverclockingLogic.standardOC(params, high, maxHigh, 0.5, 4.0);

        assertTrue(low.duration() >= 1 && high.duration() >= 1);
        assertTrue(low.eut() <= maxLow && high.eut() <= maxHigh);
        assertTrue(high.eut() >= low.eut());
        assertTrue(high.duration() <= low.duration());
    }

    @Property
    void subTickNonParallelOCNeverDropsBelowOneTickOrExceedsMaxVoltage(
            @ForAll @LongRange(min = 1, max = 1_000_000_000L) long eut,
            @ForAll @IntRange(min = 1, max = 10_000) int duration,
            @ForAll @IntRange(min = 0, max = 10) int ocAmount) {
        long maxVoltage = eut * 64L;
        OCParams params = new OCParams();
        OCResult low = new OCResult();
        OCResult high = new OCResult();
        params.initialize(eut, duration, ocAmount);

        OverclockingLogic.subTickNonParallelOC(params, low, maxVoltage, 0.5, 4.0);
        params.setOcAmount(ocAmount + 1);
        OverclockingLogic.subTickNonParallelOC(params, high, maxVoltage, 0.5, 4.0);

        assertTrue(low.duration() >= 1 && high.duration() >= 1);
        assertTrue(low.eut() >= 1 && low.eut() <= maxVoltage);
        assertTrue(high.eut() >= 1 && high.eut() <= maxVoltage);
        assertTrue(high.duration() <= low.duration());
    }

    @Property
    void subTickParallelOCMonotonicInOcAmountAndWithinBudget(
            @ForAll @LongRange(min = 1, max = 1_000_000L) long eut,
            @ForAll @IntRange(min = 1, max = 10_000) int duration,
            @ForAll @IntRange(min = 0, max = 8) int ocAmount) {
        long maxVoltage = eut * 1024L;
        OCParams params = new OCParams();
        OCResult low = new OCResult();
        OCResult high = new OCResult();
        params.initialize(eut, duration, ocAmount);

        OverclockingLogic.subTickParallelOC(params, low, maxVoltage, 0.5, 4.0);
        params.setOcAmount(ocAmount + 1);
        OverclockingLogic.subTickParallelOC(params, high, maxVoltage, 0.5, 4.0);

        assertTrue(low.duration() >= 1 && high.duration() >= 1);
        assertTrue(low.parallel() >= 1 && high.parallel() >= low.parallel());
        assertTrue(low.parallelEUt() <= maxVoltage && high.parallelEUt() <= maxVoltage);
        assertTrue(high.parallelEUt() >= low.parallelEUt());
        assertTrue(high.duration() <= low.duration());
    }

    @Property
    void heatingCoilOCMonotonicInProvidedTemperature(
            @ForAll @LongRange(min = 1, max = 1_000_000L) long eut,
            @ForAll @IntRange(min = 1, max = 10_000) int duration,
            @ForAll @IntRange(min = 0, max = 6) int ocAmount,
            @ForAll @IntRange(min = 900, max = 9000) int requiredTemp,
            @ForAll @IntRange(min = 0, max = 5400) int tempGain) {
        long maxVoltage = eut * 256L;
        OCParams params = new OCParams();
        OCResult low = new OCResult();
        OCResult high = new OCResult();
        params.initialize(eut, duration, ocAmount);

        OverclockingLogic.heatingCoilOC(params, low, maxVoltage, requiredTemp, requiredTemp);
        OverclockingLogic.heatingCoilOC(params, high, maxVoltage, requiredTemp + tempGain, requiredTemp);

        assertTrue(low.duration() >= 1 && high.duration() >= 1);
        assertTrue(low.parallelEUt() <= maxVoltage && high.parallelEUt() <= maxVoltage);
        assertTrue(high.duration() <= low.duration());
        assertTrue(high.parallel() >= low.parallel());
    }

    @Property
    void heatingCoilNonSubTickOCBoundsAndNoLongOverflow(
            @ForAll @LongRange(min = 1, max = Long.MAX_VALUE / 4) long eut,
            @ForAll @IntRange(min = 1, max = 100_000) int duration,
            @ForAll @IntRange(min = 0, max = 10) int ocAmount,
            @ForAll @IntRange(min = 900, max = 9000) int requiredTemp,
            @ForAll @IntRange(min = 0, max = 5400) int tempGain) {
        OCParams params = new OCParams();
        OCResult low = new OCResult();
        OCResult high = new OCResult();
        params.initialize(eut, duration, ocAmount);

        OverclockingLogic.heatingCoilNonSubTickOC(params, low, Long.MAX_VALUE, requiredTemp, requiredTemp);
        OverclockingLogic.heatingCoilNonSubTickOC(params, high, Long.MAX_VALUE, requiredTemp + tempGain, requiredTemp);

        assertTrue(low.eut() >= eut && high.eut() >= eut);
        assertTrue(low.duration() >= 1 && low.duration() <= duration);
        assertTrue(high.duration() >= 1 && high.duration() <= duration);
        if (ocAmount == 1 && duration >= 4) {
            assertTrue(high.duration() <= low.duration());
        }
    }
}
