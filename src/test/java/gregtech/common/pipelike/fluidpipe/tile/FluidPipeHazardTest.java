package gregtech.common.pipelike.fluidpipe.tile;

import gregtech.api.fluids.FluidConstants;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.GTFluid;
import gregtech.api.fluids.attribute.FluidAttribute;
import gregtech.api.fluids.attribute.FluidAttributes;
import gregtech.api.unification.material.properties.FluidPipeProperties;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidPipeHazardTest {

    private static Fluid registered(Fluid candidate) {
        if (FluidRegistry.getFluid(candidate.getName()) == null) {
            FluidRegistry.registerFluid(candidate);
        }
        return FluidRegistry.getFluid(candidate.getName());
    }

    @Test
    void evaluatesTemperatureGasAndCryoBoundariesForPlainFluids() {
        FluidPipeProperties fragile = new FluidPipeProperties(500, 100, false, false, false, false);
        FluidPipeProperties resistant = new FluidPipeProperties(500, 100, true, false, true, false);
        Fluid boundaryHot = registered(new Fluid("gt_hz_hot_eq", null, null).setTemperature(500));
        Fluid overHot = registered(new Fluid("gt_hz_hot_over", null, null).setTemperature(501));
        Fluid gas = registered(new Fluid("gt_hz_gas", null, null).setGaseous(true).setTemperature(300));
        Fluid cryoEdge = registered(new Fluid("gt_hz_cryo_edge", null, null).setTemperature(FluidConstants.CRYOGENIC_FLUID_THRESHOLD));
        Fluid cryoCold = registered(new Fluid("gt_hz_cryo_cold", null, null).setTemperature(FluidConstants.CRYOGENIC_FLUID_THRESHOLD - 1));

        assertFalse(FluidPipeHazard.evaluate(fragile, new FluidStack(boundaryHot, 100)).hasHazard());
        FluidPipeHazard hot = FluidPipeHazard.evaluate(fragile, new FluidStack(overHot, 100));
        assertTrue(hot.burning && hot.hasHazard() && !hot.leaking && !hot.shattering && !hot.corroding && !hot.melting);

        FluidPipeHazard leak = FluidPipeHazard.evaluate(fragile, new FluidStack(gas, 100));
        assertTrue(leak.leaking && leak.hasHazard() && !leak.burning);
        assertFalse(FluidPipeHazard.evaluate(resistant, new FluidStack(gas, 100)).hasHazard());

        assertFalse(FluidPipeHazard.evaluate(fragile, new FluidStack(cryoEdge, 100)).hasHazard());
        FluidPipeHazard shatter = FluidPipeHazard.evaluate(fragile, new FluidStack(cryoCold, 100));
        assertTrue(shatter.shattering && shatter.hasHazard());
        assertFalse(FluidPipeHazard.evaluate(resistant, new FluidStack(cryoCold, 100)).hasHazard());
    }

    @Test
    void usesStackSpecificTemperatureForBothBurningAndShattering() {
        FluidPipeProperties pipe = new FluidPipeProperties(400, 100, false, false, false, false);
        Fluid dynamicFluid = registered(new Fluid("gt_hz_dynamic", null, null) {
            @Override
            public int getTemperature(FluidStack stack) {
                return stack.amount >= 500 ? 600 : 50;
            }
        }.setTemperature(300));

        FluidPipeHazard hotHazard = FluidPipeHazard.evaluate(pipe, new FluidStack(dynamicFluid, 500));
        FluidPipeHazard coldHazard = FluidPipeHazard.evaluate(pipe, new FluidStack(dynamicFluid, 100));

        assertTrue(hotHazard.burning);
        assertFalse(hotHazard.shattering);
        assertTrue(coldHazard.shattering);
        assertFalse(coldHazard.burning);
    }

    @Test
    void evaluatesAttributedGasPlasmaAndCorrosionHazards() {
        FluidPipeProperties plain = new FluidPipeProperties(1000, 100, false, false, true, false, false, 1);
        FluidPipeProperties plasmaOnly = new FluidPipeProperties(1000, 100, false, false, true, true, false, 1);
        FluidPipeProperties acidProof = new FluidPipeProperties(1000, 100, true, true, true, false, false, 1);

        Fluid gtGas = registered(new GTFluid("gt_hz_gtgas", null, null, FluidState.GAS).setTemperature(300));
        Fluid plasma = registered(new GTFluid("gt_hz_plasma", null, null, FluidState.PLASMA).setTemperature(15000));
        GTFluid acidDef = new GTFluid("gt_hz_acid", null, null, FluidState.LIQUID);
        acidDef.addAttribute(FluidAttributes.ACID);
        Fluid acid = registered(acidDef.setTemperature(300));

        FluidPipeHazard gasHazard = FluidPipeHazard.evaluate(plain, new FluidStack(gtGas, 100));
        assertTrue(gasHazard.leaking && !gasHazard.melting && gasHazard.hasHazard());

        FluidPipeHazard plasmaMelt = FluidPipeHazard.evaluate(plain, new FluidStack(plasma, 100));
        assertTrue(plasmaMelt.burning && plasmaMelt.melting && !plasmaMelt.leaking && plasmaMelt.hasHazard());

        FluidPipeHazard plasmaContained = FluidPipeHazard.evaluate(plasmaOnly, new FluidStack(plasma, 100));
        assertFalse(plasmaContained.burning || plasmaContained.leaking || plasmaContained.melting || plasmaContained.hasHazard());

        FluidPipeHazard acidHazard = FluidPipeHazard.evaluate(plain, new FluidStack(acid, 100));
        assertTrue(acidHazard.corroding && acidHazard.hasHazard());
        assertFalse(FluidPipeHazard.evaluate(acidProof, new FluidStack(acid, 100)).hasHazard());
    }

    @Test
    void stopsAttributeScanOnCustomUnsupportedAttributeAndHandlesRetainBoundaries() {
        FluidAttribute custom = new FluidAttribute(new ResourceLocation("gregtech", "test_rad"), l -> {}, l -> {});
        FluidPipeProperties pipe = new FluidPipeProperties(1000, 100, true, true, true, true, true, 1);
        GTFluid fluidDef = new GTFluid("gt_hz_custom", null, null, FluidState.LIQUID);
        fluidDef.addAttribute(FluidAttributes.ACID);
        fluidDef.addAttribute(custom);
        Fluid fluid = registered(fluidDef.setTemperature(300));

        FluidPipeHazard hazard = FluidPipeHazard.evaluate(pipe, new FluidStack(fluid, 100));
        assertTrue(hazard.corroding && hazard.hasHazard());

        pipe.setCanContain(custom, true);
        assertFalse(FluidPipeHazard.evaluate(pipe, new FluidStack(fluid, 100)).hasHazard());

        assertEquals(0, FluidPipeHazard.retainFraction(0, 9, 10));
        assertEquals(0, FluidPipeHazard.retainFraction(-50, 3, 4));
        assertEquals(900, FluidPipeHazard.retainFraction(1000, 9, 10));
        assertEquals(750, FluidPipeHazard.retainFraction(1000, 3, 4));
        assertEquals(250, FluidPipeHazard.retainFraction(1000, 1, 4));
        assertEquals((int) ((long) Integer.MAX_VALUE * 9L / 10L),
                FluidPipeHazard.retainFraction(Integer.MAX_VALUE, 9, 10));
    }

    @Property
    void retainFractionNeverOverflowsAndIsMonotoneInAmount(
            @ForAll @IntRange(min = 0, max = Integer.MAX_VALUE - 1) int amount,
            @ForAll @IntRange(min = 1, max = 9) int numerator,
            @ForAll @IntRange(min = 10, max = 100) int denominator) {
        int retained = FluidPipeHazard.retainFraction(amount, numerator, denominator);
        int retainedNext = FluidPipeHazard.retainFraction(amount + 1, numerator, denominator);
        int expected = (int) ((long) amount * numerator / denominator);

        assertEquals(expected, retained);
        assertTrue(retained >= 0);
        assertTrue(retained <= amount);
        assertTrue(retainedNext >= retained);
    }
}
