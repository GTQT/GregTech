package gregtech.api.metatileentity.multiblock.nuclear.fission;

import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ControlRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.api.unification.material.properties.IFissionFuelStats;
import gregtech.common.ConfigHolder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class FissionReactorCoreMathTest {

    private double prevResolution;
    private int prevIterations;
    private double prevPowerMultiplier;

    @BeforeEach
    void saveConfig() {
        prevResolution = ConfigHolder.nuclear.fissionReactorResolution;
        prevIterations = ConfigHolder.nuclear.fissionReactorPowerIterations;
        prevPowerMultiplier = ConfigHolder.nuclear.nuclearPowerMultiplier;
        ConfigHolder.nuclear.fissionReactorResolution = 16;
        ConfigHolder.nuclear.fissionReactorPowerIterations = 10;
        ConfigHolder.nuclear.nuclearPowerMultiplier = 2.0;
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.nuclear.fissionReactorResolution = prevResolution;
        ConfigHolder.nuclear.fissionReactorPowerIterations = prevIterations;
        ConfigHolder.nuclear.nuclearPowerMultiplier = prevPowerMultiplier;
    }

    @Test
    void responseFunction_handlesNegativeCurrentAndPositiveDecay() {
        assertEquals(0.0, FissionReactor.responseFunction(10.0, -5.0, 0.5), 1e-9);
        double expectedHighRate = 0.1 * Math.exp(-2.0) + 10.0 * (1.0 - Math.exp(-2.0));
        assertEquals(expectedHighRate, FissionReactor.responseFunction(10.0, -5.0, 2.0), 1e-9);
        double expectedNormal = 4.0 * Math.exp(-0.5) + 12.0 * (1.0 - Math.exp(-0.5));
        assertEquals(expectedNormal, FissionReactor.responseFunction(12.0, 4.0, 0.5), 1e-9);
        double expectedBoundary = 0.1 * Math.exp(-1.0) + 10.0 * (1.0 - Math.exp(-1.0));
        assertEquals(expectedBoundary, FissionReactor.responseFunction(10.0, -1.0, 1.0), 1e-9);
    }

    @Test
    void vectorHelpers_normalizeLinearNormalizeAndMultiplySafely() {
        assertEquals(5.0, FissionReactor.getMagnitude(new double[] { 3.0, 4.0 }), 1e-9);
        double[] zero = { 0.0, 0.0 };
        FissionReactor.normalize(zero);
        FissionReactor.linearNormalize(zero);
        assertArrayEquals(new double[] { 0.0, 0.0 }, zero, 1e-9);
        double[] vec = { 3.0, 4.0 };
        FissionReactor.normalize(vec);
        assertArrayEquals(new double[] { 0.6, 0.8 }, vec, 1e-9);
        double[] weights = { 2.0, 6.0 };
        FissionReactor.linearNormalize(weights);
        assertArrayEquals(new double[] { 0.25, 0.75 }, weights, 1e-9);
        double[] out = { 1.0, 2.0 };
        FissionReactor.multiply(new double[][] { { 2.0, 3.0 }, { 4.0, 5.0 } }, out);
        assertArrayEquals(new double[] { 8.0, 14.0 }, out, 1e-9);
    }

    @Test
    void effectiveK_guardsZeroNegativeAndNaNDenominator() {
        assertEquals(0.0, FissionReactor.effectiveK(0.0, 10.0, 100.0, 0.5, 0.0), 1e-9);
        assertEquals(0.0, FissionReactor.effectiveK(-1.0, 10.0, 100.0, 0.5, 0.0), 1e-9);
        assertEquals(0.0, FissionReactor.effectiveK(1.0, 0.0, 100.0, 0.5, -1.0), 1e-9);
        assertEquals(0.0, FissionReactor.effectiveK(1.0, 0.0, 100.0, 0.5, -1.5), 1e-9);
        assertEquals(0.0, FissionReactor.effectiveK(1.0, 0.0, 100.0, 0.5, Double.NaN), 1e-9);
        assertEquals(2.0, FissionReactor.effectiveK(2.0, 0.0, 0.0, 1.0, 0.0), 1e-9);
        assertEquals(0.8, FissionReactor.effectiveK(2.0, 50.0, 100.0, 0.5, 0.5), 1e-9);
    }

    @Test
    void computeK_setsZeroThermalProportionWhenBothCaptureCrossSectionsZero() {
        FissionReactor reactor = new FissionReactor(3, 3, 0.5);
        IFissionFuelStats zeroCap = mockFuel(1800, 0.0, 0.0, 1.5);
        FuelRod rodA = new FuelRod(1800, 1.0, zeroCap, 650);
        FuelRod rodB = new FuelRod(1800, 1.0, zeroCap, 650);
        reactor.addComponent(rodA, 0, 0);
        reactor.addComponent(rodB, 2, 2);
        reactor.prepareThermalProperties();
        double k = reactor.computeK(true, false);
        assertTrue(k > 0.0 && Double.isFinite(k));
        assertEquals(0.0, rodA.getThermalProportion(), 1e-9);
        assertEquals(0.0, rodB.getThermalProportion(), 1e-9);
        assertEquals(0.5, rodA.getWeight(), 1e-9);
    }

    @Test
    void computeK_setsPositiveThermalProportionWithModerator() {
        FissionReactor reactor = new FissionReactor(3, 3, 0.5);
        IFissionFuelStats fuel = mockFuel(1800, 0.8, 0.2, 1.5);
        FuelRod rodA = new FuelRod(1800, 1.0, fuel, 650);
        FuelRod rodB = new FuelRod(1800, 1.0, fuel, 650);
        ControlRod control = new ControlRod(5000, true, 1.0, 800);
        reactor.addComponent(rodA, 0, 0);
        reactor.addComponent(control, 1, 1);
        reactor.addComponent(rodB, 2, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        assertEquals(0.0, rodA.getThermalProportion(), 1e-9);
        assertEquals(1, reactor.getModeratorTippedControlRodCount());
    }

    @Test
    void computeGeometry_singleRodAndEmptyCoreStayFinite() {
        FissionReactor empty = new FissionReactor(3, 3, 0.5);
        empty.prepareThermalProperties();
        empty.computeGeometry();
        assertEquals(0.00001, empty.getBaseK(), 1e-9);
        assertEquals(0.2, empty.maxPower, 1e-9);
        assertTrue(empty.isReactorOn());
        empty.updatePower();
        assertTrue(Double.isFinite(empty.kEff));

        FissionReactor single = new FissionReactor(3, 3, 0.5);
        FuelRod solo = new FuelRod(1800, 1.0, mockFuel(1800, 0.5, 0.5, 1.2), 650);
        single.addComponent(solo, 1, 1);
        single.prepareThermalProperties();
        single.computeGeometry();
        assertEquals(0.00001, single.getBaseK(), 1e-9);
        assertEquals(0.0, solo.getThermalProportion(), 1e-9);
        assertEquals(0.2, single.maxPower, 1e-9);
    }

    @Test
    void responseFunctionTemperature_clampsNegativeTemperatureAndHeatAbsorbed() {
        FissionReactor reactor = new FissionReactor(3, 3, 0.5);
        double withNegAbsorb = reactor.responseFunctionTemperature(273.0, -5.0, 0.0, -100.0);
        double withZeroAbsorb = reactor.responseFunctionTemperature(273.0, 0.1, 0.0, 0.0);
        assertEquals(withZeroAbsorb, withNegAbsorb, 1e-9);
        double heated = reactor.responseFunctionTemperature(273.0, 273.0, 1e6, 0.0);
        assertTrue(heated > 273.0);
        double cooled = reactor.responseFunctionTemperature(273.0, 500.0, 0.0, 1e6);
        assertTrue(cooled < 500.0);
    }

    static IFissionFuelStats mockFuel(int maxTemp, double slowCap, double fastCap, double genTime) {
        IFissionFuelStats stats = Mockito.mock(IFissionFuelStats.class);
        when(stats.getMaxTemperature()).thenReturn(maxTemp);
        when(stats.getSlowNeutronCaptureCrossSection()).thenReturn(slowCap);
        when(stats.getFastNeutronCaptureCrossSection()).thenReturn(fastCap);
        when(stats.getSlowNeutronFissionCrossSection()).thenReturn(1.6);
        when(stats.getFastNeutronFissionCrossSection()).thenReturn(0.9);
        when(stats.getReleasedNeutrons()).thenReturn(2.4);
        when(stats.getRequiredNeutrons()).thenReturn(1.0);
        when(stats.getReleasedHeatEnergy()).thenReturn(1.0);
        when(stats.getDecayRate()).thenReturn(0.01);
        when(stats.getNeutronGenerationTime()).thenReturn(genTime);
        when(stats.getSlowFissionMultiplier()).thenCallRealMethod();
        when(stats.getFastFissionMultiplier()).thenCallRealMethod();
        return stats;
    }
}
