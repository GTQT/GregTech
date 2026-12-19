package gregtech.api.recipes.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OverclockingLogicEdgeTest {

    @Test
    void heatingCoilPerfectOverclockContinuesScalingInSubTickParallelMode() {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        params.initialize(32, 2, 2);

        OverclockingLogic.heatingCoilOC(params, result, 1024, 5400, 1800);

        assertEquals(32, result.eut());
        assertEquals(1, result.duration());
        assertEquals(16, result.parallel());
        assertEquals(512, result.parallelEUt());
    }

    @Test
    void heatingCoilMixedPerfectAndStandardInSubTickParallelMode() {
        OCParams params = new OCParams();
        OCResult result = new OCResult();
        params.initialize(32, 2, 3);

        OverclockingLogic.heatingCoilOC(params, result, 4096, 5400, 1800);

        assertEquals(32, result.eut());
        assertEquals(1, result.duration());
        assertEquals(32, result.parallel());
        assertEquals(2048, result.parallelEUt());
    }

    @Test
    void standardOCNonPositiveWholeFactorAndNegativeEUtUseFloatingPath() {
        OCParams params = new OCParams();
        OCResult fractional = new OCResult();
        params.initialize(100, 16, 2);
        OverclockingLogic.standardOC(params, fractional, 1000, 0.5, 0.5);
        assertEquals(25, fractional.eut());
        assertEquals(4, fractional.duration());

        OCResult negative = new OCResult();
        params.initialize(-32, 16, 2);
        OverclockingLogic.standardOC(params, negative, 1024, 0.5, 4.0);
        assertEquals(-512, negative.eut());
        assertEquals(4, negative.duration());

        OCResult nonWhole = new OCResult();
        params.initialize(10, 16, 1);
        OverclockingLogic.standardOC(params, nonWhole, 100, 0.5, 1.5);
        assertEquals(15, nonWhole.eut());
        assertEquals(8, nonWhole.duration());
    }

    @Test
    void standardOCStopsAtVoltageCeilingAndOneTickDuration() {
        OCParams params = new OCParams();
        OCResult byVoltage = new OCResult();
        params.initialize(32, 32, 5);
        OverclockingLogic.standardOC(params, byVoltage, 511, 0.5, 4.0);
        assertEquals(128, byVoltage.eut());
        assertEquals(16, byVoltage.duration());

        OCResult byExactVoltage = new OCResult();
        OverclockingLogic.standardOC(params, byExactVoltage, 512, 0.5, 4.0);
        assertEquals(512, byExactVoltage.eut());
        assertEquals(8, byExactVoltage.duration());

        OCResult byDuration = new OCResult();
        params.initialize(4, 3, 5);
        OverclockingLogic.standardOC(params, byDuration, 100000, 0.5, 4.0);
        assertEquals(16, byDuration.eut());
        assertEquals(1, byDuration.duration());
    }

    @Test
    void applyCoilEUtDiscountExactTemperatureBoundaries() {
        assertEquals(1000L, OverclockingLogic.applyCoilEUtDiscount(1000L, 1800, 899));
        assertEquals(1000L, OverclockingLogic.applyCoilEUtDiscount(1000L, 1799, 900));
        assertEquals(950L, OverclockingLogic.applyCoilEUtDiscount(1000L, 1800, 900));
        assertEquals(950L, OverclockingLogic.applyCoilEUtDiscount(1000L, 2699, 900));
        assertEquals(902L, OverclockingLogic.applyCoilEUtDiscount(1000L, 2700, 900));
        assertEquals(1000L, OverclockingLogic.applyCoilEUtDiscount(1000L, 900, 900));
        assertEquals(1000L, OverclockingLogic.applyCoilEUtDiscount(1000L, 0, 900));
    }

    @Test
    void ocParamsGettersSettersInitializeAndReset() {
        OCParams params = new OCParams();
        params.initialize(120L, 40, 3);
        assertEquals(120L, params.eut());
        assertEquals(40, params.duration());
        assertEquals(3, params.ocAmount());

        params.setEut(240L);
        params.setDuration(20);
        params.setOcAmount(5);
        assertEquals(240L, params.eut());
        assertEquals(20, params.duration());
        assertEquals(5, params.ocAmount());

        params.reset();
        assertEquals(0L, params.eut());
        assertEquals(0, params.duration());
        assertEquals(0, params.ocAmount());
    }

    @Test
    void ocResultInitSettersResetAndToString() {
        OCResult result = new OCResult();
        result.init(100L, 20);
        assertEquals(100L, result.eut());
        assertEquals(20, result.duration());
        assertEquals(0, result.parallel());
        assertEquals(100L, result.parallelEUt());

        result.init(50L, 10, 4);
        assertEquals(200L, result.parallelEUt());
        assertEquals("OCResult[EUt=50, duration=10, parallel=4, parallelEUt=200]", result.toString());

        result.setEut(60L);
        result.setDuration(8);
        result.setParallel(2);
        result.setParallelEUt(120L);
        assertEquals(60L, result.eut());
        assertEquals(8, result.duration());
        assertEquals(2, result.parallel());
        assertEquals(120L, result.parallelEUt());

        result.reset();
        assertEquals(0L, result.eut());
        assertEquals(0L, result.parallelEUt());
        assertEquals(0, result.duration());
        assertEquals(0, result.parallel());
    }

    @Test
    void heatingCoilNonSubTickPinsPreExistingShortDurationBreakQuirk() {
        // Pre-existing upstream quirk (review-13-r1 §5 #1): perfect 0.25x drops <1 and breaks at duration=2
        OCParams params = new OCParams();
        OCResult standard = new OCResult();
        OCResult perfect = new OCResult();
        params.initialize(32, 2, 1);

        OverclockingLogic.heatingCoilNonSubTickOC(params, standard, 8192, 1800, 1800);
        OverclockingLogic.heatingCoilNonSubTickOC(params, perfect, 8192, 3600, 1800);

        assertEquals(128L, standard.eut());
        assertEquals(1, standard.duration());
        assertEquals(32L, perfect.eut());
        assertEquals(2, perfect.duration());
    }
}
