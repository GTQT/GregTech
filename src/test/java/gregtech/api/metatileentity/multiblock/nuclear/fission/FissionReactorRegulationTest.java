package gregtech.api.metatileentity.multiblock.nuclear.fission;

import gregtech.api.capability.ICoolantHandler;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.ControlRod;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.CoolantChannel;
import gregtech.api.metatileentity.multiblock.nuclear.fission.components.FuelRod;

import net.minecraft.init.Bootstrap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class FissionReactorRegulationTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void regulateControlRods_returnsEarlyWhenOffOrDisabled() {
        FissionReactor reactor = reactorWithRod(false, 0.5);
        reactor.kEff = 1.5;
        reactor.turnOff();
        reactor.regulateControlRods();
        assertEquals(0.5, reactor.controlRodInsertion, 1e-9);

        reactor.turnOn();
        reactor.controlRodRegulationOn = false;
        reactor.regulateControlRods();
        assertEquals(0.5, reactor.controlRodInsertion, 1e-9);
    }

    @Test
    void regulateControlRods_emergencyBandInsertsStandardRodAndWithdrawsAtTip() {
        FissionReactor standard = reactorWithRod(false, 0.5);
        setTemps(standard, 273.0, 273.0);
        standard.pressure = standard.maxPressure * 0.9;
        standard.kEff = 1.02;
        standard.regulateControlRods();
        assertEquals(0.504, standard.controlRodInsertion, 1e-9);
        standard.kEff = 0.95;
        standard.regulateControlRods();
        assertEquals(0.504, standard.controlRodInsertion, 1e-9);

        FissionReactor tipped = reactorWithRod(true, 0.2);
        setTemps(tipped, 400.0, 300.0);
        tipped.kEff = 1.02;
        tipped.regulateControlRods();
        assertEquals(0.196, tipped.controlRodInsertion, 1e-9);
    }

    @Test
    void regulateControlRods_highBandAdjustsBothDirectionsAndDeadband() {
        FissionReactor high = reactorWithRod(false, 0.5);
        setTemps(high, 100.0, 100.0);
        high.kEff = 1.02;
        high.regulateControlRods();
        assertEquals(0.508, high.controlRodInsertion, 1e-9);
        high.kEff = 1.001;
        high.regulateControlRods();
        assertEquals(0.507, high.controlRodInsertion, 1e-9);
        high.kEff = 1.007;
        high.regulateControlRods();
        assertEquals(0.507, high.controlRodInsertion, 1e-9);

        FissionReactor lowTip = reactorWithRod(true, 0.15);
        setTemps(lowTip, 100.0, 100.0);
        lowTip.kEff = 1.001;
        lowTip.regulateControlRods();
        assertEquals(0.151, lowTip.controlRodInsertion, 1e-9);
    }

    @Test
    void regulateControlRods_midAndLowBandsFollowConfiguredSteps() {
        FissionReactor mid = reactorWithCoolantAndRod(false, 0.5);
        setTemps(mid, 340.0, 340.0);
        mid.kEff = 1.03;
        mid.regulateControlRods();
        assertEquals(0.512, mid.controlRodInsertion, 1e-9);
        mid.kEff = 1.01;
        mid.regulateControlRods();
        assertEquals(0.508, mid.controlRodInsertion, 1e-9);
        mid.kEff = 1.02;
        mid.regulateControlRods();
        assertEquals(0.508, mid.controlRodInsertion, 1e-9);

        FissionReactor low = reactorWithCoolantAndRod(false, 0.5);
        setTemps(low, 300.0, 300.0);
        low.kEff = 1.15;
        low.regulateControlRods();
        assertEquals(0.52, low.controlRodInsertion, 1e-9);
        low.kEff = 1.02;
        low.regulateControlRods();
        assertEquals(0.514, low.controlRodInsertion, 1e-9);
        low.kEff = 1.07;
        low.regulateControlRods();
        assertEquals(0.514, low.controlRodInsertion, 1e-9);
    }

    @Test
    void regulateControlRods_doesNotMovePastBoundsAndUpdatesFactor() {
        FissionReactor atTop = reactorWithRod(false, 1.0);
        setTemps(atTop, 273.0, 273.0);
        atTop.pressure = atTop.maxPressure * 0.9;
        atTop.kEff = 1.2;
        atTop.regulateControlRods();
        assertEquals(1.0, atTop.controlRodInsertion, 1e-9);
        assertTrue(atTop.getControlRodFactor() >= 0.0);

        FissionReactor atMin = reactorWithRod(false, 0.001);
        setTemps(atMin, 0.0, 0.0);
        atMin.kEff = 0.8;
        atMin.regulateControlRods();
        assertEquals(0.0, atMin.controlRodInsertion, 1e-9);
    }

    private static void setTemps(FissionReactor reactor, double temp, double prevTemp) {
        NBTTagCompound tag = reactor.serializeNBT();
        tag.setDouble("Temperature", temp);
        tag.setDouble("PrevTemperature", prevTemp);
        reactor.deserializeNBT(tag);
    }

    private static FissionReactor reactorWithCoolantAndRod(boolean moderatorTip, double insertion) {
        FissionReactor reactor = reactorWithRod(moderatorTip, insertion);
        ResourceLocation tex = new ResourceLocation("gregtech", "test_reg_tex");
        Fluid cold = new Fluid("fission_reg_cold", tex, tex).setTemperature(300);
        Fluid hot = new Fluid("fission_reg_hot", tex, tex).setTemperature(500);
        ICoolantStats stats = Mockito.mock(ICoolantStats.class);
        when(stats.getHotCoolant()).thenReturn(hot);
        when(stats.getBoilingPoint()).thenReturn(450.0);
        CoolantRegistry.registerCoolant(cold, stats);
        ICoolantHandler h = Mockito.mock(ICoolantHandler.class);
        reactor.addComponent(new CoolantChannel(2000, 1.0, stats, 500, h, h), 0, 1);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        return reactor;
    }

    private static FissionReactor reactorWithRod(boolean moderatorTip, double insertion) {
        FissionReactor reactor = new FissionReactor(3, 3, insertion);
        reactor.addComponent(new FuelRod(2000, 1.0,
                FissionReactorCoreMathTest.mockFuel(2000, 0.8, 0.2, 1.5), 650), 0, 0);
        reactor.addComponent(new ControlRod(5000, moderatorTip, 1.0, 800), 1, 1);
        reactor.addComponent(new FuelRod(2000, 1.0,
                FissionReactorCoreMathTest.mockFuel(2000, 0.8, 0.2, 1.5), 650), 2, 2);
        reactor.prepareThermalProperties();
        reactor.computeGeometry();
        return reactor;
    }
}
