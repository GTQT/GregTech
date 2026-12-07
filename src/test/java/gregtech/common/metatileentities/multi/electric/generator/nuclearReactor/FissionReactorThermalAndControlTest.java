package gregtech.common.metatileentities.multi.electric.generator.nuclearReactor;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.metatileentity.multiblock.nuclear.fission.FissionReactor;
import gregtech.api.metatileentity.multiblock.nuclear.fission.ICoolantStats;
import gregtech.api.metatileentity.multiblock.nuclear.fission.IModeratorStats;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ControlRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.CoolantChannel;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.Moderator;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ReactorComponent;
import gregtech.api.unification.material.properties.IFissionFuelStats;

import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class FissionReactorThermalAndControlTest {

    @Test
    void clampControlRodInsertion_clampsBoundsAndRejectsNaN() {
        assertEquals(0.001, FissionReactor.clampControlRodInsertion(Double.NaN), 1e-9);
        assertEquals(0.001, FissionReactor.clampControlRodInsertion(Double.NEGATIVE_INFINITY), 1e-9);
        assertEquals(0.001, FissionReactor.clampControlRodInsertion(-0.5), 1e-9);
        assertEquals(0.001, FissionReactor.clampControlRodInsertion(0.0), 1e-9);
        assertEquals(0.45, FissionReactor.clampControlRodInsertion(0.45), 1e-9);
        assertEquals(1.0, FissionReactor.clampControlRodInsertion(1.0), 1e-9);
        assertEquals(1.0, FissionReactor.clampControlRodInsertion(2.5), 1e-9);
        assertEquals(1.0, FissionReactor.clampControlRodInsertion(Double.POSITIVE_INFINITY), 1e-9);

        FissionReactor lowReactor = new FissionReactor(3, 3, -1.0);
        FissionReactor highReactor = new FissionReactor(3, 3, 5.0);
        assertEquals(0.001, lowReactor.controlRodInsertion, 1e-9);
        assertEquals(1.0, highReactor.controlRodInsertion, 1e-9);
    }

    @Test
    void prepareThermalProperties_populatesAllComponentTypesAndSkipsNullOrInvalid() {
        FissionReactor reactor = new FissionReactor(3, 3, 0.5);
        double emptyStructuralMass = reactor.getStructuralMass();
        FuelRod fuelRod = new FuelRod(1600, 1.0, mockFuel(1600), 650);
        ControlRod controlRod = new ControlRod(100000, false, 1.0, 800);
        ICoolantStats coolantStats = Mockito.mock(ICoolantStats.class);
        when(coolantStats.getModeratorFactor()).thenReturn(0.5);
        ICoolantHandler coolantHandler = Mockito.mock(ICoolantHandler.class);
        CoolantChannel coolantChannel = new CoolantChannel(100050, 0, coolantStats, 1000,
                coolantHandler, coolantHandler);
        coolantChannel.setWeight(9.0);
        IModeratorStats moderatorStats = Mockito.mock(IModeratorStats.class);
        when(moderatorStats.getMaxTemperature()).thenReturn(1900);
        when(moderatorStats.getModerationFactor()).thenReturn(1.2);
        Moderator moderator = new Moderator(moderatorStats, 0.5, 500);
        ReactorComponent invalid = new ReactorComponent(0, 400, 1.0, 9999, false);

        reactor.addComponent(fuelRod, 0, 0);
        reactor.addComponent(controlRod, 0, 1);
        reactor.addComponent(coolantChannel, 1, 0);
        reactor.addComponent(moderator, 1, 1);
        reactor.addComponent(invalid, 2, 2);
        reactor.prepareThermalProperties();

        assertEquals(1, reactor.getFuelRodCount());
        assertEquals(1, reactor.getControlRodCount());
        assertEquals(1, reactor.getCoolantChannelCount());
        assertEquals(0, fuelRod.getIndex());
        assertEquals(0, controlRod.getIndex());
        assertEquals(0, coolantChannel.getIndex());
        assertEquals(0.0, coolantChannel.getWeight(), 1e-9);
        assertEquals(1600.0, reactor.maxTemperature, 1e-9);
        assertEquals(emptyStructuralMass + 650 + 800 + 1000 + 500, reactor.getStructuralMass(), 1e-6);
    }

    @Property(tries = 250)
    void clampControlRodInsertion_alwaysLandsInRangeAndIsMonotonic(
            @ForAll("arbitraryInsertionInputs") double a,
            @ForAll("arbitraryInsertionInputs") double b) {
        double clampedA = FissionReactor.clampControlRodInsertion(a);
        double clampedB = FissionReactor.clampControlRodInsertion(b);

        assertTrue(Double.isFinite(clampedA));
        assertTrue(clampedA >= FissionReactor.MIN_CONTROL_ROD_INSERTION &&
                clampedA <= FissionReactor.MAX_CONTROL_ROD_INSERTION);
        if (Double.isNaN(a) || a <= FissionReactor.MIN_CONTROL_ROD_INSERTION) {
            assertEquals(FissionReactor.MIN_CONTROL_ROD_INSERTION, clampedA, 1e-12);
        } else if (a >= FissionReactor.MAX_CONTROL_ROD_INSERTION) {
            assertEquals(FissionReactor.MAX_CONTROL_ROD_INSERTION, clampedA, 1e-12);
        } else {
            assertEquals(a, clampedA, 1e-12);
        }
        if (!Double.isNaN(a) && !Double.isNaN(b) && a <= b) {
            assertTrue(clampedA <= clampedB);
        }
    }

    @Provide
    Arbitrary<Double> arbitraryInsertionInputs() {
        return Arbitraries.oneOf(
                Arbitraries.doubles().between(-1e9, 1e9),
                Arbitraries.of(Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                        -0.0, 0.0, 0.000999, 0.001, 0.5, 1.0, 1.000001));
    }

    @Test
    void prepareThermalProperties_isIdempotentAcrossRepeatedCallsAndAssignsSequentialIndices() {
        FissionReactor reactor = new FissionReactor(3, 3, 0.5);
        IFissionFuelStats fuel = mockFuel(1800);
        ICoolantStats coolantStats = Mockito.mock(ICoolantStats.class);
        ICoolantHandler coolantHandler = Mockito.mock(ICoolantHandler.class);
        FuelRod secondFuel = new FuelRod(1800, 1.0, fuel, 650);
        ControlRod secondControl = new ControlRod(100000, false, 1.0, 800);
        CoolantChannel secondCoolant = new CoolantChannel(100050, 0, coolantStats, 1000,
                coolantHandler, coolantHandler);

        reactor.addComponent(new FuelRod(1800, 1.0, fuel, 650), 0, 0);
        reactor.addComponent(secondFuel, 0, 1);
        reactor.addComponent(new ControlRod(100000, false, 1.0, 800), 1, 0);
        reactor.addComponent(secondControl, 1, 1);
        reactor.addComponent(new CoolantChannel(100050, 0, coolantStats, 1000, coolantHandler, coolantHandler), 2, 0);
        reactor.addComponent(secondCoolant, 2, 1);
        reactor.prepareThermalProperties();
        double firstMass = reactor.getStructuralMass();

        reactor.prepareThermalProperties();
        assertEquals(2, reactor.getFuelRodCount());
        assertEquals(2, reactor.getControlRodCount());
        assertEquals(2, reactor.getCoolantChannelCount());
        assertEquals(1, secondFuel.getIndex());
        assertEquals(1, secondControl.getIndex());
        assertEquals(1, secondCoolant.getIndex());
        assertEquals(firstMass, reactor.getStructuralMass(), 1e-6);
        assertEquals(1800.0, reactor.maxTemperature, 1e-9);

        reactor.turnOff();
        reactor.addComponent(new FuelRod(1950, 1.0, mockFuel(1950), 650), 0, 0);
        reactor.prepareThermalProperties();
        assertEquals(1, reactor.getFuelRodCount());
        assertEquals(0, reactor.getControlRodCount());
        assertEquals(0, reactor.getCoolantChannelCount());
        assertEquals(1950.0, reactor.maxTemperature, 1e-9);
    }

    @Test
    void deserializeNBT_recalculatesControlRodFactorAndClampsOutOfRangeInsertion() {
        FissionReactor reactor = new FissionReactor(3, 3, 0.9);
        IFissionFuelStats fuel = mockFuel(1800);
        reactor.addComponent(new FuelRod(1800, 1.0, fuel, 650), 0, 0);
        reactor.addComponent(new ControlRod(100000, false, 1.0, 800), 1, 1);
        reactor.addComponent(new FuelRod(1800, 1.0, fuel, 650), 2, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();

        double factorAt09 = reactor.getControlRodFactor();
        assertTrue(factorAt09 > 0.0);
        assertEquals(1, reactor.getEffectiveControlRodCount());

        NBTTagCompound saved = new NBTTagCompound();
        saved.setDouble("Temperature", 1250.0);
        saved.setDouble("ControlRodInsertion", 0.2);
        saved.setBoolean("IsOn", true);
        reactor.deserializeNBT(saved);

        assertEquals(0.2, reactor.controlRodInsertion, 1e-9);
        assertNotEquals(factorAt09, reactor.getControlRodFactor());
        assertEquals(factorAt09 * (0.2 / 0.9), reactor.getControlRodFactor(), 1e-9);

        NBTTagCompound unclamped = new NBTTagCompound();
        unclamped.setDouble("ControlRodInsertion", 0.0);
        reactor.deserializeNBT(unclamped);
        assertEquals(0.001, reactor.controlRodInsertion, 1e-9);
        assertEquals(factorAt09 * (0.001 / 0.9), reactor.getControlRodFactor(), 1e-9);
    }

    private static IFissionFuelStats mockFuel(int maxTemp) {
        IFissionFuelStats stats = Mockito.mock(IFissionFuelStats.class);
        when(stats.getMaxTemperature()).thenReturn(maxTemp);
        when(stats.getSlowNeutronCaptureCrossSection()).thenReturn(0.8);
        when(stats.getFastNeutronCaptureCrossSection()).thenReturn(0.4);
        when(stats.getSlowNeutronFissionCrossSection()).thenReturn(1.6);
        when(stats.getFastNeutronFissionCrossSection()).thenReturn(0.9);
        when(stats.getReleasedNeutrons()).thenReturn(2.4);
        when(stats.getRequiredNeutrons()).thenReturn(1.0);
        when(stats.getReleasedHeatEnergy()).thenReturn(1.0);
        when(stats.getDecayRate()).thenReturn(0.01);
        when(stats.getNeutronGenerationTime()).thenReturn(1.5);
        when(stats.getSlowFissionMultiplier()).thenCallRealMethod();
        when(stats.getFastFissionMultiplier()).thenCallRealMethod();
        return stats;
    }
}
