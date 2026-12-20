package gregtech.api.fluids;

import net.minecraft.util.ResourceLocation;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;

import static gregtech.api.fluids.FluidConstants.BASE_PLASMA_TEMPERATURE;
import static gregtech.api.fluids.FluidConstants.DEFAULT_GAS_DENSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_GAS_VISCOSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_LIQUID_DENSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_LIQUID_VISCOSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_PLASMA_DENSITY;
import static gregtech.api.fluids.FluidConstants.DEFAULT_PLASMA_VISCOSITY;
import static gregtech.api.fluids.FluidConstants.GAS_TEMPERATURE_OFFSET;
import static gregtech.api.fluids.FluidConstants.ROOM_TEMPERATURE;
import static gregtech.api.fluids.FluidConstants.SOLID_LIQUID_TEMPERATURE;
import static gregtech.api.fluids.FluidConstants.STICKY_LIQUID_VISCOSITY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidPropertyHelperTest {

    @Test
    void densityAndViscosityRejectInvalidInputsAndConvertValidOnes() {
        assertEquals(2000, FluidPropertyHelper.convertToMCDensity(2.0));
        assertEquals(0, FluidPropertyHelper.convertToMCDensity(0.001225));
        assertEquals(-100, FluidPropertyHelper.convertToMCDensity(0.001));
        assertThrows(IllegalArgumentException.class, () -> FluidPropertyHelper.convertToMCDensity(0.0));
        assertThrows(IllegalArgumentException.class, () -> FluidPropertyHelper.convertToMCDensity(-1.0));
        assertThrows(IllegalArgumentException.class, () -> FluidPropertyHelper.convertToMCDensity(Double.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> FluidPropertyHelper.convertToMCDensity(Double.POSITIVE_INFINITY));
        assertEquals(15000, FluidPropertyHelper.convertViscosity(1.5));
        assertEquals(0, FluidPropertyHelper.convertViscosity(0.0));
        assertThrows(IllegalArgumentException.class, () -> FluidPropertyHelper.convertViscosity(-0.1));
        assertThrows(IllegalArgumentException.class, () -> FluidPropertyHelper.convertViscosity(Double.NaN));
    }

    @Test
    void resolveStateAndTexturesFollowCustomAndDefaultRules() {
        assertEquals(FluidState.GAS, FluidPropertyHelper.resolveState(FluidState.GAS, FluidState.PLASMA));
        assertEquals(FluidState.PLASMA, FluidPropertyHelper.resolveState(null, FluidState.PLASMA));
        assertEquals(FluidState.LIQUID, FluidPropertyHelper.resolveState(null, null));
        ResourceLocation icon = new ResourceLocation("gt", "blocks/icon");
        assertEquals(icon, FluidPropertyHelper.resolveStillTexture("gt", "water", false, icon));
        assertEquals(new ResourceLocation("gt", "blocks/fluids/fluid.water"),
                FluidPropertyHelper.resolveStillTexture("gt", "water", true, icon));
        assertEquals(new ResourceLocation("gt", "blocks/fluids/fluid.water"),
                FluidPropertyHelper.resolveStillTexture("gt", "water", false, null));
        assertEquals(icon, FluidPropertyHelper.resolveFlowingTexture("gt", "water", icon, false));
        assertEquals(new ResourceLocation("gt", "blocks/fluids/fluid.water_flow"),
                FluidPropertyHelper.resolveFlowingTexture("gt", "water", icon, true));
    }

    @Test
    void inferTemperatureColorDensityLuminosityAndViscosityCoverAllBranches() {
        assertEquals(500, FluidPropertyHelper.inferTemperature(500, -1, FluidState.LIQUID, false, false, false, 0, false, 0));
        assertEquals(ROOM_TEMPERATURE, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.LIQUID, false, false, false, 0, false, 0));
        assertEquals(SOLID_LIQUID_TEMPERATURE, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.LIQUID, true, true, false, 0, false, 0));
        assertEquals(ROOM_TEMPERATURE, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.LIQUID, true, false, false, 0, false, 0));
        assertEquals(ROOM_TEMPERATURE, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.GAS, true, false, false, 0, false, 0));
        assertEquals(BASE_PLASMA_TEMPERATURE + 400, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.PLASMA, true, false, false, 0, true, 400));
        assertEquals(BASE_PLASMA_TEMPERATURE, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.PLASMA, true, false, false, 0, false, 0));
        assertEquals(1000, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.LIQUID, true, false, true, 1000, false, 0));
        assertEquals(1000 + GAS_TEMPERATURE_OFFSET, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.GAS, true, false, true, 1000, false, 0));
        assertEquals(1000 + BASE_PLASMA_TEMPERATURE, FluidPropertyHelper.inferTemperature(-1, -1, FluidState.PLASMA, true, false, true, 1000, false, 0));
        assertEquals(0xFF112233, FluidPropertyHelper.inferColor(-1, -1, true, true, 0x112233));
        assertEquals(-1, FluidPropertyHelper.inferColor(-1, -1, false, true, 0x112233));
        assertEquals(5, FluidPropertyHelper.inferColor(5, -1, true, true, 0x112233));
        assertEquals(DEFAULT_LIQUID_DENSITY, FluidPropertyHelper.inferDensity(-1, -1, FluidState.LIQUID));
        assertEquals(DEFAULT_GAS_DENSITY, FluidPropertyHelper.inferDensity(-1, -1, FluidState.GAS));
        assertEquals(DEFAULT_PLASMA_DENSITY, FluidPropertyHelper.inferDensity(-1, -1, FluidState.PLASMA));
        assertEquals(7, FluidPropertyHelper.inferDensity(7, -1, FluidState.LIQUID));
    }

    @Test
    void inferLuminosityDefaultsToZeroAndViscosityAndTranslationWork() {
        assertEquals(5, FluidPropertyHelper.inferLuminosity(5, -1, FluidState.LIQUID, false, false, false));
        assertEquals(15, FluidPropertyHelper.inferLuminosity(-1, -1, FluidState.PLASMA, false, false, false));
        assertEquals(15, FluidPropertyHelper.inferLuminosity(-1, -1, FluidState.LIQUID, true, true, false));
        assertEquals(10, FluidPropertyHelper.inferLuminosity(-1, -1, FluidState.LIQUID, true, false, true));
        assertEquals(0, FluidPropertyHelper.inferLuminosity(-1, -1, FluidState.LIQUID, true, false, false));
        assertEquals(0, FluidPropertyHelper.inferLuminosity(-1, -1, FluidState.GAS, false, false, false));
        assertEquals(STICKY_LIQUID_VISCOSITY, FluidPropertyHelper.inferViscosity(-1, -1, FluidState.LIQUID, true));
        assertEquals(DEFAULT_LIQUID_VISCOSITY, FluidPropertyHelper.inferViscosity(-1, -1, FluidState.LIQUID, false));
        assertEquals(DEFAULT_GAS_VISCOSITY, FluidPropertyHelper.inferViscosity(-1, -1, FluidState.GAS, false));
        assertEquals(DEFAULT_PLASMA_VISCOSITY, FluidPropertyHelper.inferViscosity(-1, -1, FluidState.PLASMA, false));
        assertEquals(9, FluidPropertyHelper.inferViscosity(9, -1, FluidState.LIQUID, false));
        assertEquals("fluid.material.iron", FluidPropertyHelper.resolveMaterialFluidTranslationKey("material.iron", true));
        assertEquals("material.iron", FluidPropertyHelper.resolveMaterialFluidTranslationKey("material.iron", false));
    }

    @Property
    void priorityComparatorIsOverflowSafeAndAntisymmetric(@ForAll int p1, @ForAll int p2) {
        int c12 = FluidPropertyHelper.compareRegistrationPriorityDescending(p1, p2);
        int c21 = FluidPropertyHelper.compareRegistrationPriorityDescending(p2, p1);
        assertEquals(0, Integer.signum(c12) + Integer.signum(c21));
        assertTrue(FluidPropertyHelper.compareRegistrationPriorityDescending(Integer.MAX_VALUE, Integer.MIN_VALUE) < 0);
    }
}
