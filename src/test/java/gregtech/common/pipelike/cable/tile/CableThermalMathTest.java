package gregtech.common.pipelike.cable.tile;

import gregtech.common.pipelike.cable.tile.CableThermalMath.ThermalStep;
import gregtech.common.pipelike.cable.tile.CableThermalMath.TickAction;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CableThermalMathTest {

    @Test
    void computesOverAmperageHeatWithZeroThresholdAndOverflowSaturation() {
        assertEquals(0, CableThermalMath.computeOverAmperageHeat(4L, 4L));
        assertEquals(0, CableThermalMath.computeOverAmperageHeat(2L, 4L));
        assertEquals(40, CableThermalMath.computeOverAmperageHeat(5L, 4L));
        assertEquals(200, CableThermalMath.computeOverAmperageHeat(9L, 4L));

        int saturated = CableThermalMath.computeOverAmperageHeat(Long.MAX_VALUE, 0L);
        assertEquals((Integer.MAX_VALUE / 40) * 40, saturated);
    }

    @Test
    void computesOverVoltageHeatAndDeliveredVoltageBoundaries() {
        assertEquals(36, CableThermalMath.computeOverVoltageHeat(5, 5));
        assertEquals(36, CableThermalMath.computeOverVoltageHeat(4, 6));
        assertEquals((int) (Math.log(3) * 45 + 36.5), CableThermalMath.computeOverVoltageHeat(5, 2));

        assertEquals(0L, CableThermalMath.computeDeliveredVoltage(0L, 0L, 32L));
        assertEquals(0L, CableThermalMath.computeDeliveredVoltage(-32L, 0L, 32L));
        assertEquals(0L, CableThermalMath.computeDeliveredVoltage(32L, 32L, 128L));
        assertEquals(0L, CableThermalMath.computeDeliveredVoltage(32L, 40L, 128L));
        assertEquals(28L, CableThermalMath.computeDeliveredVoltage(32L, 4L, 128L));
        assertEquals(16L, CableThermalMath.computeDeliveredVoltage(32L, 4L, 16L));
        assertEquals(32L, CableThermalMath.computeDeliveredVoltage(32L, -5L, 0L));
    }

    @Test
    void handlesHeatAccumulationTickScheduleAndCoolingCurve() {
        assertEquals(150, CableThermalMath.accumulateHeat(100, 50));
        assertEquals(Integer.MAX_VALUE, CableThermalMath.accumulateHeat(Integer.MAX_VALUE - 10, 50));

        assertFalse(CableThermalMath.shouldTickTemperature(293, 0));
        assertFalse(CableThermalMath.shouldTickTemperature(200, -1));
        assertTrue(CableThermalMath.shouldTickTemperature(294, 0));
        assertTrue(CableThermalMath.shouldTickTemperature(293, 1));

        assertEquals(293, CableThermalMath.computeCooledTemperature(293));
        assertEquals(250, CableThermalMath.computeCooledTemperature(250));
        assertEquals(293, CableThermalMath.computeCooledTemperature(294));
        int cooled = CableThermalMath.computeCooledTemperature(1000);
        assertEquals((int) (1000 - Math.pow(707, 0.35)), cooled);
        assertTrue(cooled < 1000 && cooled > 293);
    }

    @Test
    void stepsTemperatureThroughMeltStopUninsulateAndCoolingBranches() {
        ThermalStep melt = CableThermalMath.stepTemperatureTick(2950, 50, true, 0.5f);
        assertEquals(3000, melt.getTemperature());
        assertEquals(50, melt.getHeatQueue());
        assertEquals(TickAction.MELT, melt.getAction());

        ThermalStep stop = CableThermalMath.stepTemperatureTick(293, 0, true, 0.0f);
        assertEquals(293, stop.getTemperature());
        assertEquals(TickAction.STOP, stop.getAction());

        ThermalStep uninsulate = CableThermalMath.stepTemperatureTick(1500, 0, true, 0.05f);
        assertEquals(1500, uninsulate.getTemperature());
        assertEquals(TickAction.UNINSULATE, uninsulate.getAction());

        ThermalStep noUninsulateBare = CableThermalMath.stepTemperatureTick(1600, 0, false, 0.01f);
        assertEquals(TickAction.CONTINUE, noUninsulateBare.getAction());
        assertTrue(noUninsulateBare.getTemperature() < 1600);
    }

    @Test
    void distinguishesInsulationRollThresholdAndQueuedHeatClearing() {
        ThermalStep rollMiss = CableThermalMath.stepTemperatureTick(1500, 0, true, 0.1f);
        assertEquals(TickAction.CONTINUE, rollMiss.getAction());
        assertTrue(rollMiss.getTemperature() < 1500);

        ThermalStep belowUninsulate = CableThermalMath.stepTemperatureTick(1499, 0, true, 0.0f);
        assertEquals(TickAction.CONTINUE, belowUninsulate.getAction());
        assertTrue(belowUninsulate.getTemperature() < 1499);

        ThermalStep heating = CableThermalMath.stepTemperatureTick(500, 100, true, 0.5f);
        assertEquals(600, heating.getTemperature());
        assertEquals(0, heating.getHeatQueue());
        assertEquals(TickAction.CONTINUE, heating.getAction());

        ThermalStep negativeQueue = CableThermalMath.stepTemperatureTick(500, -5, false, 0.5f);
        assertEquals(500, negativeQueue.getTemperature());
        assertEquals(0, negativeQueue.getHeatQueue());
        assertEquals(TickAction.CONTINUE, negativeQueue.getAction());
    }

    @Test
    void computesBlockLightValueAndElectrocutionDamageBoundaries() {
        assertEquals(0, CableThermalMath.computeLightValue(500));
        assertEquals(0, CableThermalMath.computeLightValue(293));
        assertEquals(5, CableThermalMath.computeLightValue(2000));
        assertEquals(14, CableThermalMath.computeLightValue(4999));
        assertEquals(15, CableThermalMath.computeLightValue(5000));
        assertEquals(15, CableThermalMath.computeLightValue(6000));

        assertEquals(0.0f, CableThermalMath.computeElectrocutionDamage(-1, 2.0));
        assertEquals(0.0f, CableThermalMath.computeElectrocutionDamage(1, 0.0));
        assertEquals(0.0f, CableThermalMath.computeElectrocutionDamage(1, -0.5));
        assertEquals(16.0f, CableThermalMath.computeElectrocutionDamage(1, 2.0), 1e-6f);
    }
}
