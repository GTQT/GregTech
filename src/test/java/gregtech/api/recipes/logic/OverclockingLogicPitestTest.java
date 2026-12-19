package gregtech.api.recipes.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OverclockingLogicPitestTest {

    @Test
    void heatingCoilNonSubTickDividesDiscountAndHonorsExactBoundaries() {
        OCParams params = new OCParams();
        OCResult mixed = new OCResult();
        params.initialize(32, 16, 2);
        OverclockingLogic.heatingCoilNonSubTickOC(params, mixed, 8192, 3600, 1800);
        assertEquals(512L, mixed.eut());
        assertEquals(2, mixed.duration());

        OCResult exactDurAndVolt = new OCResult();
        params.initialize(32, 4, 1);
        OverclockingLogic.heatingCoilNonSubTickOC(params, exactDurAndVolt, 128, 3600, 1800);
        assertEquals(128L, exactDurAndVolt.eut());
        assertEquals(1, exactDurAndVolt.duration());
    }

    @Test
    void standardOCHonorsExactOneTickDurationAndFloatingVoltageCeiling() {
        OCParams params = new OCParams();
        OCResult stdDur = new OCResult();
        params.initialize(32, 2, 1);
        OverclockingLogic.standardOC(params, stdDur, 128, 0.5, 4.0);
        assertEquals(128L, stdDur.eut());
        assertEquals(1, stdDur.duration());

        OCResult stdFloat = new OCResult();
        params.initialize(10, 16, 1);
        OverclockingLogic.standardOC(params, stdFloat, 15, 0.5, 1.5);
        assertEquals(15L, stdFloat.eut());
        assertEquals(8, stdFloat.duration());
    }

    @Test
    void subTickNonParallelOCHonorsExactVoltageAndDurationBounds() {
        OCParams params = new OCParams();
        OCResult subExact = new OCResult();
        params.initialize(32, 2, 1);
        OverclockingLogic.subTickNonParallelOC(params, subExact, 128, 0.5, 4.0);
        assertEquals(128L, subExact.eut());
        assertEquals(1, subExact.duration());

        OCResult subFloor = new OCResult();
        params.initialize(2, 4, 1);
        OverclockingLogic.subTickNonParallelOC(params, subFloor, 100, 0.5, 0.5);
        assertEquals(1L, subFloor.eut());
        assertEquals(2, subFloor.duration());

        OCResult subTickFloor = new OCResult();
        params.initialize(2, 1, 1);
        OverclockingLogic.subTickNonParallelOC(params, subTickFloor, 100, 0.5, 4.0);
        assertEquals(1L, subTickFloor.eut());
        assertEquals(1, subTickFloor.duration());

        OCResult subTickCeil = new OCResult();
        params.initialize(4, 1, 1);
        OverclockingLogic.subTickNonParallelOC(params, subTickCeil, 2, 0.5, 0.5);
        assertEquals(2L, subTickCeil.eut());
        assertEquals(1, subTickCeil.duration());
    }
}
