package gregtech.api.metatileentity.multiblock.nuclear.fission;

import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FissionReactorDynamicsTest {

    @Test
    void updatePower_advancesWhenOnAndDecaysByHalfWhenOff() {
        FissionReactor reactor = buildTwoRodReactor();
        reactor.turnOn();
        reactor.power = 1.0;
        reactor.updatePower();
        assertTrue(reactor.kEff > 0.0);
        assertTrue(reactor.fuelDepletion > -1.0);
        assertTrue(reactor.power > 0.0);

        double powerWhileOn = reactor.power;
        reactor.turnOff();
        assertFalse(reactor.isReactorOn());
        assertEquals(0.0, reactor.getBaseK(), 1e-9);
        assertEquals(0.0, reactor.kEff, 1e-9);
        assertEquals(0.0, reactor.maxPower, 1e-9);
        reactor.updatePower();
        assertEquals(powerWhileOn * 0.5, reactor.power, 1e-9);
    }

    @Test
    void updateTemperaturePressureAndSafetyFlagsTrackThresholds() {
        FissionReactor reactor = buildTwoRodReactor();
        reactor.power = 5.0;
        reactor.updateTemperature();
        assertTrue(reactor.temperature >= FissionReactor.roomTemperature);
        reactor.turnOff();
        reactor.temperature = 100.0;
        reactor.updatePressure();
        assertEquals(FissionReactor.standardPressure, reactor.pressure, 1e-6);

        reactor.temperature = 500.0;
        reactor.turnOn();
        reactor.updatePressure();
        assertTrue(reactor.pressure > FissionReactor.standardPressure);

        reactor.temperature = reactor.maxTemperature;
        assertFalse(reactor.checkForMeltdown());
        reactor.temperature = reactor.maxTemperature + 1.0;
        assertTrue(reactor.checkForMeltdown());
        reactor.pressure = reactor.maxPressure;
        assertFalse(reactor.checkForExplosion());
        reactor.pressure = reactor.maxPressure + 1.0;
        assertTrue(reactor.checkForExplosion());
    }

    @Test
    void updateNeutronPoisoning_updatesPoisonAndTotalDecayNeutrons() {
        FissionReactor reactor = buildTwoRodReactor();
        reactor.power = 10.0;
        reactor.updatePower();
        double before = reactor.getTotalDecayNeutrons();
        reactor.updateNeutronPoisoning();
        double after = reactor.getTotalDecayNeutrons();
        assertTrue(Double.isFinite(before));
        assertTrue(Double.isFinite(after));
        assertTrue(after >= 0.0);
    }

    @Test
    void serializeAndDeserializeNBT_roundTripAllReactorState() {
        FissionReactor source = buildTwoRodReactor();
        source.temperature = 910.5;
        source.pressure = 250000.0;
        source.power = 4.25;
        source.fuelDepletion = 120.0;
        source.accumulatedHydrogen = 3.5;
        source.controlRodRegulationOn = false;
        source.updateControlRodInsertion(0.42);
        source.turnOn();

        NBTTagCompound tag = source.serializeNBT();
        FissionReactor restored = buildTwoRodReactor();
        restored.deserializeNBT(tag);
        assertEquals(910.5, restored.temperature, 1e-9);
        assertEquals(250000.0, restored.pressure, 1e-9);
        assertEquals(4.25, restored.power, 1e-9);
        assertEquals(120.0, restored.fuelDepletion, 1e-9);
        assertEquals(3.5, restored.accumulatedHydrogen, 1e-9);
        assertEquals(0.42, restored.controlRodInsertion, 1e-9);
        assertFalse(restored.controlRodRegulationOn);
        assertTrue(restored.isReactorOn());
        restored.resetFuelDepletion();
        assertEquals(0.0, restored.fuelDepletion, 1e-9);
    }

    @Test
    void updatePower_matchesExactCriticalityFluxDepletionAndPower() {
        FissionReactor reactor = new FissionReactor(3, 4, 0.5);
        reactor.addComponent(new FuelRod(2000, 1.0,
                FissionReactorPhysicsPrecisionTest.fuel(2.0, 0.5, 0.9, 0.1, 2.0, 1.0, 3.0, 0.02, 1.0), 650), 0, 0);
        reactor.addComponent(new FuelRod(2000, 1.0,
                FissionReactorPhysicsPrecisionTest.fuel(1.0, 1.5, 0.4, 0.6, 3.0, 1.5, 5.0, 0.04, 3.0), 650), 0, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        NBTTagCompound tag = reactor.serializeNBT();
        tag.setDouble("NeutronFlux", 1000.0);
        tag.setDouble("Power", 10.0);
        tag.setDouble("FuelDepletion", 50.0);
        tag.setDouble("DecayProductsAmount", 5.0);
        tag.setDouble("NeutronPoisonAmount", 2.0);
        reactor.deserializeNBT(tag);
        double surface = 2.0 * Math.PI * 9.0 + 2.0 * Math.PI * 3.0 * 4.0;
        double expectedK = FissionReactor.effectiveK(reactor.getBaseK(), 10.0, reactor.maxPower,
                FissionReactor.powerDefectCoefficient, 2.0 * FissionReactor.crossSectionRatio / surface);
        double expectedFlux = (1000.0 + 0.66) * Math.exp((expectedK - 1.0) / 2.0);
        double expectedConv = (3.0 / 1.0 + 5.0 / 1.5) / 2.0;
        reactor.updatePower();
        assertEquals(expectedK, reactor.kEff, 1e-9);
        assertEquals(50.0 + expectedFlux * 4.0, reactor.fuelDepletion, 1e-6);
        assertEquals(expectedFlux * expectedConv, reactor.power, 1e-6);
        assertEquals(5.0 + expectedFlux / 250000.0, reactor.serializeNBT().getDouble("DecayProductsAmount"), 1e-9);
    }

    private static FissionReactor buildTwoRodReactor() {
        FissionReactor reactor = new FissionReactor(3, 3, 0.5);
        reactor.addComponent(new FuelRod(2000, 1.0,
                FissionReactorCoreMathTest.mockFuel(2000, 0.8, 0.2, 1.5), 650), 0, 0);
        reactor.addComponent(new FuelRod(2000, 1.0,
                FissionReactorCoreMathTest.mockFuel(2000, 0.8, 0.2, 1.5), 650), 2, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        return reactor;
    }
}
