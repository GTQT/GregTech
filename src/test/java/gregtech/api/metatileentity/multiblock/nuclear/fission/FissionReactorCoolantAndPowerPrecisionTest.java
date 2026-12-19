package gregtech.api.metatileentity.multiblock.nuclear.fission;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.capability.impl.LockableFluidTank;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ControlRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.CoolantChannel;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;
import gregtech.common.ConfigHolder;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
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
import static org.mockito.Mockito.when;

class FissionReactorCoolantAndPowerPrecisionTest {

    private static final ResourceLocation TEX = new ResourceLocation("gregtech", "test_prec_cp_tex");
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
        ConfigHolder.nuclear.fissionCoolantDivisor = 2.0;
        ConfigHolder.nuclear.fissionPowerMultiplier = 3.0;
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.nuclear.fissionCoolantDivisor = prevDivisor;
        ConfigHolder.nuclear.fissionPowerMultiplier = prevPowerMult;
    }

    @Test
    void coolantFlowAndMaxPower_matchExactHeatFluxAndHydrogenEquations() {
        Fluid cold = regFluid("fission_prec_cold", 300);
        Fluid hot = regFluid("fission_prec_hot", 400);
        ICoolantStats stats = mockCoolant(hot, 500.0, 900.0, 450.0, true, 1000.0);
        CoolantRegistry.registerCoolant(cold, stats);
        LockableFluidTank in = new LockableFluidTank(100_000, null, false);
        in.fill(new FluidStack(cold, 100_000), true);
        LockableFluidTank out = new LockableFluidTank(100_000, null, true);
        FissionReactor reactor = coolantReactor(stats, in, out);
        double kT = 1.0 / (1.0 / 900.0 + FissionReactor.coolantWallThickness / FissionReactor.thermalConductivity);
        double heatPerL = 25000.0;
        double rawFlow = (kT * 4.0 * 200.0) / heatPerL * 3.0;
        int f1 = (int) rawFlow;
        reactor.temperature = 600.0;
        assertEquals((f1 / 3.0) * heatPerL, reactor.makeCoolantFlow(), 1e-6);
        assertEquals(f1, out.getFluidAmount());
        assertEquals(100_000 - f1, in.getFluidAmount());
        double tc = FissionReactor.specificHeatCapacity * (1.0 / FissionReactor.convectiveHeatTransferCoefficient +
                FissionReactor.wallThickness / FissionReactor.thermalConductivity) / (42.0 * Math.PI);
        double expectedMax = ((1500.0 - 273.0) * (tc * (f1 / 3.0 + reactor.getStructuralMass())) +
                kT * 4.0 * 1100.0) / 1e6;
        assertEquals(expectedMax, reactor.calculateMaxPower(), 1e-6);
        assertEquals((((int) (rawFlow + (rawFlow - f1))) / 3.0) * heatPerL, reactor.makeCoolantFlow(), 1e-6);
    }

    @Test
    void coolantFlow_hydrogenAboveBoilingMatchesExactFormula() {
        Fluid cold = regFluid("fission_prec_h2_c", 300);
        Fluid hot = regFluid("fission_prec_h2_h", 400);
        ICoolantStats stats = mockCoolant(hot, 500.0, 900.0, 450.0, true, 1000.0);
        CoolantRegistry.registerCoolant(cold, stats);
        LockableFluidTank in = new LockableFluidTank(100_000, null, false);
        in.fill(new FluidStack(cold, 100_000), true);
        FissionReactor reactor = coolantReactor(stats, in, new LockableFluidTank(100_000, null, true));
        reactor.temperature = 1800.0;
        reactor.makeCoolantFlow();
        assertEquals(((1800.0 - 450.0) / 450.0) * 0.98, reactor.accumulatedHydrogen, 1e-9);
    }

    @Test
    void updatePowerPoisonAndSerialize_matchExactEquations() {
        FissionReactor reactor = new FissionReactor(3, 4, 0.5);
        reactor.addComponent(new FuelRod(2000, 1.0,
                FissionReactorPhysicsPrecisionTest.fuel(2.0, 0.5, 0.9, 0.1, 2.0, 1.0, 3.0, 0.02, 1.0), 650), 0, 0);
        reactor.addComponent(new FuelRod(2000, 1.0,
                FissionReactorPhysicsPrecisionTest.fuel(1.0, 1.5, 0.4, 0.6, 3.0, 1.5, 5.0, 0.04, 3.0), 650), 0, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        NBTTagCompound tag = reactor.serializeNBT();
        tag.setDouble("NeutronFlux", 1000.0);
        tag.setDouble("NeutronPoisonAmount", 2.0);
        tag.setDouble("DecayProductsAmount", 5.0);
        tag.setDouble("Power", 10.0);
        tag.setDouble("FuelDepletion", 50.0);
        tag.setDouble("PrevTemperature", 300.0);
        reactor.deserializeNBT(tag);
        assertEquals(0.66, reactor.getTotalDecayNeutrons(), 1e-9);
        assertEquals(300.0, reactor.serializeNBT().getDouble("PrevTemperature"), 1e-9);
        assertEquals(1000.0, reactor.serializeNBT().getDouble("NeutronFlux"), 1e-9);
        assertEquals(2.0, reactor.serializeNBT().getDouble("NeutronPoisonAmount"), 1e-9);
        assertEquals(5.0, reactor.serializeNBT().getDouble("DecayProductsAmount"), 1e-9);
        reactor.updateNeutronPoisoning();
        double surface = 2.0 * Math.PI * 9.0 + 2.0 * Math.PI * 3.0 * 4.0;
        double decay = 5.0 * FissionReactor.decayProductRate;
        double poison = (2.0 + decay * (1.0 - FissionReactor.decayProductRate) * FissionReactor.poisonFraction) *
                FissionReactor.decayProductRate * Math.exp(-FissionReactor.crossSectionRatio * 10.0 / surface);
        assertEquals(poison * 0.05 + decay * 0.1 + 0.06, reactor.getTotalDecayNeutrons(), 1e-9);
    }

    @Test
    void regulateControlRods_exactThresholdBoundariesDoNotOverTrigger() {
        FissionReactor r = new FissionReactor(3, 3, 0.5);
        r.addComponent(new FuelRod(2000, 1.0,
                FissionReactorPhysicsPrecisionTest.fuel(2.0, 0.5, 0.9, 0.1, 2.0, 1.0, 3.0, 0.01, 1.5), 650), 0, 0);
        r.addComponent(new ControlRod(5000, false, 1.0, 800), 0, 1);
        r.addComponent(new FuelRod(2000, 1.0,
                FissionReactorPhysicsPrecisionTest.fuel(2.0, 0.5, 0.9, 0.1, 2.0, 1.0, 3.0, 0.01, 1.5), 650), 0, 2);
        r.prepareThermalProperties();
        r.computeGeometry();
        NBTTagCompound tag = r.serializeNBT();
        tag.setDouble("Temperature", 30.0);
        tag.setDouble("PrevTemperature", 0.0);
        r.deserializeNBT(tag);
        r.pressure = r.maxPressure * 0.8;
        r.kEff = 1.007;
        r.regulateControlRods();
        assertEquals(0.5, r.controlRodInsertion, 1e-9);
        r.kEff = 1.01;
        r.regulateControlRods();
        assertEquals(0.5, r.controlRodInsertion, 1e-9);
        r.kEff = 1.005;
        r.regulateControlRods();
        assertEquals(0.5, r.controlRodInsertion, 1e-9);
    }

    private static FissionReactor coolantReactor(ICoolantStats stats, LockableFluidTank in, LockableFluidTank out) {
        FissionReactor r = new FissionReactor(3, 4, 0.5);
        r.addComponent(new FuelRod(2000, 1.0,
                FissionReactorPhysicsPrecisionTest.fuel(2.0, 0.5, 0.9, 0.1, 2.0, 1.0, 3.0, 0.01, 1.5), 650), 0, 0);
        ICoolantHandler hIn = Mockito.mock(ICoolantHandler.class);
        ICoolantHandler hOut = Mockito.mock(ICoolantHandler.class);
        when(hIn.getFluidTank()).thenReturn(in);
        when(hOut.getFluidTank()).thenReturn(out);
        r.addComponent(new CoolantChannel(2000, 1.0, stats, 500, hIn, hOut), 0, 1);
        r.addComponent(new FuelRod(2000, 1.0,
                FissionReactorPhysicsPrecisionTest.fuel(2.0, 0.5, 0.9, 0.1, 2.0, 1.0, 3.0, 0.01, 1.5), 650), 0, 2);
        r.prepareThermalProperties();
        r.computeGeometry();
        return r;
    }

    private static Fluid regFluid(String name, int temp) {
        Fluid f = FluidRegistry.getFluid(name);
        if (f == null) {
            f = new Fluid(name, TEX, TEX);
            FluidRegistry.registerFluid(f);
        }
        f.setTemperature(temp);
        return f;
    }

    private static ICoolantStats mockCoolant(Fluid hot, double shc, double cf, double bp, boolean h2, double mass) {
        ICoolantStats s = Mockito.mock(ICoolantStats.class);
        when(s.getHotCoolant()).thenReturn(hot);
        when(s.getSpecificHeatCapacity()).thenReturn(shc);
        when(s.getCoolingFactor()).thenReturn(cf);
        when(s.getBoilingPoint()).thenReturn(bp);
        when(s.getHeatOfVaporization()).thenReturn(100.0);
        when(s.accumulatesHydrogen()).thenReturn(h2);
        when(s.getMass()).thenReturn(mass);
        return s;
    }
}
