package gregtech.api.metatileentity.multiblock.nuclear.fission;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.capability.impl.LockableFluidTank;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.CoolantChannel;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.Moderator;
import gregtech.common.ConfigHolder;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class FissionReactorCoolantFlowTest {

    private static final ResourceLocation TEX = new ResourceLocation("gregtech", "test_coolant_tex");
    private double prevDivisor;
    private double prevPowerMult;

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @BeforeEach
    void saveConfig() {
        prevDivisor = ConfigHolder.nuclear.fissionCoolantDivisor;
        prevPowerMult = ConfigHolder.nuclear.fissionPowerMultiplier;
        ConfigHolder.nuclear.fissionCoolantDivisor = 1.0;
        ConfigHolder.nuclear.fissionPowerMultiplier = 1.0;
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.nuclear.fissionCoolantDivisor = prevDivisor;
        ConfigHolder.nuclear.fissionPowerMultiplier = prevPowerMult;
    }

    @Test
    void unregisteredCoolantIsSkippedInFlowAndCalculateMaxPower() {
        ICoolantStats unregistered = mockCoolant(registerTestFluid("unreg_hot_test", 400),
                100.0, 500.0, false);
        ICoolantHandler in = mockHandler(new LockableFluidTank(10_000, null, false));
        ICoolantHandler out = mockHandler(new LockableFluidTank(10_000, null, true));
        in.getFluidTank().fill(new FluidStack(registerTestFluid("unreg_cold_test", 300), 1000), true);
        FissionReactor reactor = new FissionReactor(3, 3, 0.5);
        reactor.addComponent(new CoolantChannel(2000, 1.0, unregistered, 500, in, out), 0, 0);
        reactor.prepareThermalProperties();
        reactor.prepareInitialConditions();
        reactor.temperature = 800.0;
        assertEquals(0.0, reactor.makeCoolantFlow(), 1e-9);
        assertTrue(Double.isFinite(reactor.calculateMaxPower()));
    }

    @Test
    void registeredCoolantTransfersHeatAndUpdatesHydrogenAboveBoiling() {
        Fluid cold = registerTestFluid("fission_test_cold_h2", 300);
        Fluid hot = registerTestFluid("fission_test_hot_h2", 400);
        ICoolantStats stats = mockCoolant(hot, 500.0, 450.0, true);
        CoolantRegistry.registerCoolant(cold, stats);
        LockableFluidTank inTank = new LockableFluidTank(100_000, null, false);
        inTank.fill(new FluidStack(cold, 50_000), true);
        LockableFluidTank outTank = new LockableFluidTank(100_000, null, true);
        FissionReactor reactor = reactorWithCoolantAndFuel(stats, inTank, outTank);
        reactor.temperature = 1700.0;
        double removed = reactor.makeCoolantFlow();
        assertTrue(removed > 0.0);
        assertTrue(outTank.getFluidAmount() > 0);
        assertTrue(reactor.accumulatedHydrogen > 0.0);
    }

    @Test
    void starvedCoolantFlowBelowBoilingAccumulatesHydrogenAndDecays() {
        Fluid cold = registerTestFluid("fission_test_cold_starved", 300);
        Fluid hot = registerTestFluid("fission_test_hot_starved", 400);
        Fluid blocker = registerTestFluid("fission_test_blocker", 300);
        ICoolantStats stats = mockCoolant(hot, 500.0, 2000.0, true);
        CoolantRegistry.registerCoolant(cold, stats);
        LockableFluidTank inTank = new LockableFluidTank(100_000, null, false);
        inTank.fill(new FluidStack(cold, 50_000), true);
        LockableFluidTank outTank = new LockableFluidTank(100, null, true);
        outTank.fill(new FluidStack(blocker, 10), true);
        FissionReactor reactor = reactorWithCoolantAndFuel(stats, inTank, outTank);
        reactor.temperature = 1600.0;
        assertEquals(0.0, reactor.makeCoolantFlow(), 1e-9);
        double expected = ((1600.0 - 1500.0) / 1500.0) * 0.98;
        assertEquals(expected, reactor.accumulatedHydrogen, 1e-9);
    }

    @Test
    void coolantFlowSkipsTooColdOrInvalidTemperatureRangeAndEmptyTank() {
        Fluid cold = registerTestFluid("fission_test_cold_skip", 500);
        Fluid hot = registerTestFluid("fission_test_hot_skip", 400);
        ICoolantStats badRange = mockCoolant(hot, 500.0, 0.0, false);
        CoolantRegistry.registerCoolant(cold, badRange);
        LockableFluidTank inTank = new LockableFluidTank(1000, null, false);
        LockableFluidTank outTank = new LockableFluidTank(1000, null, true);
        FissionReactor reactor = reactorWithCoolantAndFuel(badRange, inTank, outTank);
        reactor.temperature = 800.0;
        assertEquals(0.0, reactor.makeCoolantFlow(), 1e-9);
        inTank.fill(new FluidStack(cold, 500), true);
        assertEquals(0.0, reactor.makeCoolantFlow(), 1e-9);
        assertEquals(FissionReactor.airBoilingPoint, reactor.coolantBoilingPoint(badRange), 1e-9);
        assertEquals(500.0, reactor.coolantBoilingPoint(mockCoolant(hot, 100.0, 500.0, false)), 1e-9);
    }

    @Test
    void calculateMaxPowerIncludesValidModeratedCoolantAndThermalProportion() {
        Fluid cold = registerTestFluid("fission_test_cold_mp", 300);
        Fluid hot = registerTestFluid("fission_test_hot_mp", 400);
        ICoolantStats stats = mockCoolant(hot, 500.0, 600.0, false);
        CoolantRegistry.registerCoolant(cold, stats);
        FissionReactor reactor = reactorWithCoolantAndFuel(stats,
                new LockableFluidTank(1000, null, false), new LockableFluidTank(1000, null, true));
        reactor.addComponent(new Moderator(ModeratorStats.builder()
                .maxTemperature(2000).moderationFactor(1.5).absorptionFactor(0.1).build(), 1.0, 400), 1, 1);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        assertTrue(reactor.maxPower > 0.0);
        assertEquals(600.0, reactor.coolantBoilingPoint(), 1e-9);
        reactor.temperature = 350.0;
        assertEquals(0.0, reactor.makeCoolantFlow(), 1e-9);
    }

    private static FissionReactor reactorWithCoolantAndFuel(ICoolantStats stats, LockableFluidTank in,
                                                            LockableFluidTank out) {
        FissionReactor reactor = new FissionReactor(3, 3, 0.5);
        FuelRod rodA = new FuelRod(2000, 1.0, FissionReactorCoreMathTest.mockFuel(2000, 0.8, 0.2, 1.5), 650);
        FuelRod rodB = new FuelRod(2000, 1.0, FissionReactorCoreMathTest.mockFuel(2000, 0.8, 0.2, 1.5), 650);
        CoolantChannel channel = new CoolantChannel(2000, 1.0, stats, 500, mockHandler(in), mockHandler(out));
        reactor.addComponent(rodA, 0, 0);
        reactor.addComponent(channel, 0, 1);
        reactor.addComponent(rodB, 2, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        return reactor;
    }

    private static ICoolantHandler mockHandler(LockableFluidTank tank) {
        ICoolantHandler handler = Mockito.mock(ICoolantHandler.class);
        when(handler.getFluidTank()).thenReturn(tank);
        return handler;
    }

    private static ICoolantStats mockCoolant(Fluid hot, double capacity, double boiling, boolean hydrogen) {
        ICoolantStats stats = Mockito.mock(ICoolantStats.class);
        when(stats.getHotCoolant()).thenReturn(hot);
        when(stats.getSpecificHeatCapacity()).thenReturn(capacity);
        when(stats.getCoolingFactor()).thenReturn(1000.0);
        when(stats.getBoilingPoint()).thenReturn(boiling);
        when(stats.getHeatOfVaporization()).thenReturn(200.0);
        when(stats.getModeratorFactor()).thenReturn(0.4);
        when(stats.getSlowAbsorptionFactor()).thenReturn(0.1);
        when(stats.getFastAbsorptionFactor()).thenReturn(0.05);
        when(stats.accumulatesHydrogen()).thenReturn(hydrogen);
        when(stats.getMass()).thenReturn(1000.0);
        return stats;
    }

    private static Fluid registerTestFluid(String name, int temperature) {
        Fluid fluid = FluidRegistry.getFluid(name);
        if (fluid == null) {
            fluid = new Fluid(name, TEX, TEX);
            FluidRegistry.registerFluid(fluid);
        }
        fluid.setTemperature(temperature);
        return fluid;
    }
}
