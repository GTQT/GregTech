package gregtech.api.metatileentity.multiblock.nuclear.fission;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.capability.impl.LockableFluidTank;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ControlRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.CoolantChannel;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.Moderator;
import gregtech.api.unification.material.properties.IFissionFuelStats;
import gregtech.common.ConfigHolder;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.when;

class FissionReactorPhysicsPrecisionTest {

    private static final ResourceLocation TEX = new ResourceLocation("gregtech", "test_prec_phys_tex");
    private double prevResolution;
    private int prevIterations;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @BeforeEach
    void saveConfig() {
        prevResolution = ConfigHolder.nuclear.fissionReactorResolution;
        prevIterations = ConfigHolder.nuclear.fissionReactorPowerIterations;
        ConfigHolder.nuclear.fissionReactorResolution = 2;
        ConfigHolder.nuclear.fissionReactorPowerIterations = 4;
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.nuclear.fissionReactorResolution = prevResolution;
        ConfigHolder.nuclear.fissionReactorPowerIterations = prevIterations;
    }

    @Test
    void constructorAndResponseTemperature_matchExactSurfaceAreaAndMass() {
        FissionReactor reactor = new FissionReactor(3, 4, 0.5);
        double surfaceArea = 2.0 * Math.PI * 9.0 + 2.0 * Math.PI * 3.0 * 4.0;
        double structuralMass = 4.0 * 9.0 * Math.PI * 300.0;
        assertEquals(structuralMass, reactor.getStructuralMass(), 1e-6);

        double timeConstant = FissionReactor.specificHeatCapacity *
                (1.0 / FissionReactor.convectiveHeatTransferCoefficient +
                        FissionReactor.wallThickness / FissionReactor.thermalConductivity) / surfaceArea;
        double expDecay = Math.exp(-timeConstant);
        double effectiveEnv = 273.0 + (1e6 - 2e5) / (timeConstant * structuralMass);
        double expected = 500.0 * expDecay + effectiveEnv * (1.0 - expDecay);
        assertEquals(expected, reactor.responseFunctionTemperature(273.0, 500.0, 1e6, 2e5), 1e-9);
    }

    @Test
    void computeK_matchesExactAsymmetricTwoRodMatrixAndThermalProportion() {
        FissionReactor reactor = new FissionReactor(3, 4, 0.5);
        FuelRod rodA = new FuelRod(2000, 1.0, fuel(2.0, 0.5, 0.9, 0.1, 2.0, 1.0, 3.0, 0.02, 1.0), 650);
        FuelRod rodB = new FuelRod(2000, 1.0, fuel(1.0, 1.5, 0.4, 0.6, 3.0, 1.5, 5.0, 0.04, 3.0), 650);
        reactor.addComponent(rodA, 0, 0);
        reactor.addComponent(new Moderator(ModeratorStats.builder()
                .maxTemperature(2000).moderationFactor(1.2).absorptionFactor(0.3).build(), 1.0, 400), 0, 1);
        reactor.addComponent(rodB, 0, 2);
        reactor.prepareThermalProperties();

        double fast0 = Math.exp(-1.2) / 2.0;
        double unabs = Math.exp(-0.3) / 2.0;
        double slow = (0.5 - fast0) * unabs;
        double fast = fast0 * unabs;
        double m01 = slow * 2.0 + fast * 3.0;
        double m10 = slow * 4.0 + fast * 1.0;
        double[] v = { 1.0, 1.0 };
        for (int i = 0; i < 4; i++) {
            double mag = Math.hypot(v[0], v[1]);
            v = new double[] { m01 * (v[1] / mag), m10 * (v[0] / mag) };
        }
        assertEquals(Math.hypot(v[0], v[1]) * 0.8, reactor.computeK(true, false), 1e-9);
        assertEquals((slow * 0.4) / (slow * 0.4 + fast * 0.6), rodA.getThermalProportion(), 1e-9);
        assertEquals((slow * 0.9) / (slow * 0.9 + fast * 0.1), rodB.getThermalProportion(), 1e-9);
    }

    @Test
    void computeGeometryAndTurnOff_normalizeControlWorthAndClearLists() {
        FissionReactor reactor = new FissionReactor(3, 4, 0.5);
        reactor.addComponent(new FuelRod(2000, 1.0, fuel(2.0, 0.5, 0.9, 0.1, 2.0, 1.0, 3.0, 0.02, 1.0), 650), 0, 0);
        reactor.addComponent(new ControlRod(5000, false, 1.0, 800), 0, 1);
        reactor.addComponent(new FuelRod(2000, 1.0, fuel(1.0, 1.5, 0.4, 0.6, 3.0, 1.5, 5.0, 0.04, 3.0), 650), 0, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        double kOpen = reactor.computeK(false, false);
        double kClosed = reactor.computeK(false, true);
        double expectedWorth = ((kOpen - 1.0) / kOpen) - ((kClosed - 1.0) / kClosed);
        assertEquals(expectedWorth * 0.5, reactor.getControlRodFactor(), 1e-9);
        assertEquals(1, reactor.getEffectiveControlRodCount());
        reactor.computeGeometry();
        assertEquals(1, reactor.getEffectiveControlRodCount());

        reactor.turnOff();
        assertFalse(reactor.isReactorOn());
        assertEquals(0, reactor.getFuelRodCount() + reactor.getControlRodCount());
        assertEquals(0, reactor.getCoolantChannelCount() + reactor.getEffectiveControlRodCount());
    }

    @Test
    void prepareInitialConditions_averagesTwoCoolantsAndFuelGenerationTime() {
        FissionReactor reactor = new FissionReactor(3, 4, 0.5);
        CoolantChannel c1 = channel("fission_prec_c1", 300, 400, 420.0);
        CoolantChannel c2 = channel("fission_prec_c2", 340, 500, 480.0);
        reactor.addComponent(new FuelRod(2000, 1.0, fuel(2.0, 0.5, 0.5, 0.5, 2.0, 1.0, 3.0, 0.01, 1.0), 650), 0, 0);
        reactor.addComponent(new FuelRod(2000, 1.0, fuel(2.0, 0.5, 0.5, 0.5, 2.0, 1.0, 3.0, 0.01, 3.0), 650), 0, 2);
        reactor.addComponent(c1, 1, 0);
        reactor.addComponent(c2, 1, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        reactor.updateTemperature();
        assertEquals(320.0, reactor.temperature, 1e-9);
        reactor.temperature = 460.0;
        reactor.updatePressure();
        double expectedPressure = FissionReactor.standardPressure * Math.exp(-0.2) +
                (1000.0 * FissionReactor.R * 460.0) * (1.0 - Math.exp(-0.2));
        assertEquals(expectedPressure, reactor.pressure, 1e-6);
    }

    private static CoolantChannel channel(String name, int coldTemp, int hotTemp, double boiling) {
        Fluid cold = new Fluid(name + "_c", TEX, TEX).setTemperature(coldTemp);
        Fluid hot = new Fluid(name + "_h", TEX, TEX).setTemperature(hotTemp);
        ICoolantStats stats = Mockito.mock(ICoolantStats.class);
        when(stats.getHotCoolant()).thenReturn(hot);
        when(stats.getBoilingPoint()).thenReturn(boiling);
        when(stats.getHeatOfVaporization()).thenReturn(100.0);
        CoolantRegistry.registerCoolant(cold, stats);
        ICoolantHandler h = Mockito.mock(ICoolantHandler.class);
        when(h.getFluidTank()).thenReturn(new LockableFluidTank(1000, null, false));
        return new CoolantChannel(2000, 1.0, stats, 500, h, h);
    }

    static IFissionFuelStats fuel(double slowFis, double fastFis, double slowCap, double fastCap,
                                  double released, double required, double heat, double decay, double genTime) {
        IFissionFuelStats s = Mockito.mock(IFissionFuelStats.class);
        when(s.getMaxTemperature()).thenReturn(2000);
        when(s.getSlowNeutronFissionCrossSection()).thenReturn(slowFis);
        when(s.getFastNeutronFissionCrossSection()).thenReturn(fastFis);
        when(s.getSlowNeutronCaptureCrossSection()).thenReturn(slowCap);
        when(s.getFastNeutronCaptureCrossSection()).thenReturn(fastCap);
        when(s.getReleasedNeutrons()).thenReturn(released);
        when(s.getRequiredNeutrons()).thenReturn(required);
        when(s.getReleasedHeatEnergy()).thenReturn(heat);
        when(s.getDecayRate()).thenReturn(decay);
        when(s.getNeutronGenerationTime()).thenReturn(genTime);
        when(s.getSlowFissionMultiplier()).thenCallRealMethod();
        when(s.getFastFissionMultiplier()).thenCallRealMethod();
        return s;
    }
}
