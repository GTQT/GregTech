package gregtech.api.unification.material;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidBuilder;
import gregtech.api.fluids.FluidPressure;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.FluidTemperature;
import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.unification.material.properties.FluidProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MaterialBuilderFluidModifiersTest {

    private IMaterialRegistryManager prevManager;

    @BeforeEach
    void setUp() {
        prevManager = GregTechAPI.materialManager;
        IMaterialRegistryManager manager = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry registry = Mockito.mock(MaterialRegistry.class);
        Mockito.when(manager.canModifyMaterials()).thenReturn(true);
        Mockito.when(manager.getRegistry(Mockito.anyString())).thenReturn(registry);
        GregTechAPI.materialManager = manager;
    }

    @AfterEach
    void tearDown() {
        GregTechAPI.materialManager = prevManager;
    }

    @Test
    void chainedTemperatureAndPressureAreOrderIndependent() {
        Material tempThenPress = Material.builder(1, new ResourceLocation("test", "mbfm_tp"))
                .gas().temperature(FluidTemperature.HIGH).pressure(FluidPressure.HIGH).build();
        Material pressThenTemp = Material.builder(2, new ResourceLocation("test", "mbfm_pt"))
                .gas().pressure(FluidPressure.HIGH).temperature(FluidTemperature.HIGH).build();

        List<FluidStorageKey> canonical = Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE);
        List<FluidStorageKey> reversed = Arrays.asList(
                FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.GAS);

        FluidProperty p1 = tempThenPress.getProperty(PropertyKey.FLUID);
        FluidProperty p2 = pressThenTemp.getProperty(PropertyKey.FLUID);
        assertEquals(canonical, p1.getPrimaryKeys());
        assertEquals(canonical, p2.getPrimaryKeys());
        assertNotNull(p1.getQueuedBuilder(reversed));
        assertNotNull(p2.getQueuedBuilder(canonical));
        assertNull(p1.getQueuedBuilder(FluidStorageKeys.GAS));
    }

    @Test
    void multipleFluidsWithModifiersEnqueueOnSingleBuilderWithoutColliding() {
        Material mat = Material.builder(3, new ResourceLocation("test", "mbfm_multi"))
                .gas()
                .gas().temperature(FluidTemperature.HIGH).pressure(FluidPressure.HIGH)
                .gas().temperature(FluidTemperature.LOW).pressure(FluidPressure.LOW)
                .liquid().temperature(FluidTemperature.STANDARD).pressure(FluidPressure.HIGH)
                .build();

        FluidProperty prop = mat.getProperty(PropertyKey.FLUID);
        FluidBuilder plainGas = prop.getQueuedBuilder(FluidStorageKeys.GAS);
        FluidBuilder hotHpGas = prop.getQueuedBuilder(Arrays.asList(
                FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE));
        FluidBuilder coldLpGas = prop.getQueuedBuilder(Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.LOW_TEMPERATURE, FluidStorageKeys.LOW_PRESSURE));
        FluidBuilder stdHpLiquid = prop.getQueuedBuilder(Arrays.asList(
                FluidStorageKeys.LIQUID, FluidStorageKeys.STANDARD_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE));

        assertEquals(Collections.singletonList(FluidStorageKeys.GAS), prop.getPrimaryKeys());
        assertNotNull(plainGas);
        assertNotNull(hotHpGas);
        assertNotNull(coldLpGas);
        assertNotNull(stdHpLiquid);
        assertNotSame(plainGas, hotHpGas);
        assertNotSame(hotHpGas, coldLpGas);
        assertNotSame(coldLpGas, stdHpLiquid);
    }

    @Test
    void uncalledModifiersAddNoKeysWhileExplicitStandardAddsStandardKeys() {
        Material plain = Material.builder(4, new ResourceLocation("test", "mbfm_plain"))
                .gas().build();
        Material standard = Material.builder(5, new ResourceLocation("test", "mbfm_standard"))
                .gas().temperature(FluidTemperature.STANDARD).pressure(FluidPressure.STANDARD).build();

        FluidProperty plainProp = plain.getProperty(PropertyKey.FLUID);
        FluidProperty stdProp = standard.getProperty(PropertyKey.FLUID);

        assertEquals(Collections.singletonList(FluidStorageKeys.GAS), plainProp.getPrimaryKeys());
        assertNotNull(plainProp.getQueuedBuilder(FluidStorageKeys.GAS));
        assertNull(plainProp.getQueuedBuilder(
                Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.STANDARD_TEMPERATURE)));

        List<FluidStorageKey> stdKeys = Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.STANDARD_TEMPERATURE, FluidStorageKeys.STANDARD_PRESSURE);
        assertEquals(stdKeys, stdProp.getPrimaryKeys());
        assertNull(stdProp.getQueuedBuilder(FluidStorageKeys.GAS));
        assertNotNull(stdProp.getQueuedBuilder(stdKeys));
    }

    @Test
    void repeatedTemperatureOrPressureReplacesPreviousModifierOnPendingFluid() {
        Material mat = Material.builder(6, new ResourceLocation("test", "mbfm_replace"))
                .gas().temperature(FluidTemperature.HIGH).temperature(FluidTemperature.LOW)
                .liquid().pressure(FluidPressure.LOW).pressure(FluidPressure.HIGH)
                .build();

        FluidProperty prop = mat.getProperty(PropertyKey.FLUID);
        assertEquals(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.LOW_TEMPERATURE), prop.getPrimaryKeys());
        assertNotNull(prop.getQueuedBuilder(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.LOW_TEMPERATURE)));
        assertNull(prop.getQueuedBuilder(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE)));
        assertNotNull(prop.getQueuedBuilder(Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.HIGH_PRESSURE)));
        assertNull(prop.getQueuedBuilder(Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_PRESSURE)));
    }

    @Test
    void temperatureAndPressureFailFastBeforeFluidAndOnNullArguments() {
        Material.Builder noFluid = Material.builder(7, new ResourceLocation("test", "mbfm_no_fluid"));
        assertThrows(IllegalStateException.class, () -> noFluid.temperature(FluidTemperature.HIGH));
        assertThrows(IllegalStateException.class, () -> noFluid.pressure(FluidPressure.LOW));

        Material.Builder dustOnly = Material.builder(11, new ResourceLocation("test", "mbfm_dust_only")).dust();
        assertThrows(IllegalStateException.class, () -> dustOnly.temperature(FluidTemperature.STANDARD));
        assertThrows(IllegalStateException.class, () -> dustOnly.pressure(FluidPressure.STANDARD));

        Material.Builder withGas = Material.builder(8, new ResourceLocation("test", "mbfm_null_arg")).gas();
        assertThrows(IllegalArgumentException.class, () -> withGas.temperature(null));
        assertThrows(IllegalArgumentException.class, () -> withGas.pressure(null));
    }

    @Test
    void fluidListOverloadsAcceptBuilderAndFluidStateWithOptionalChaining() {
        FluidBuilder custom = new FluidBuilder().temperature(500);
        Material mat = Material.builder(9, new ResourceLocation("test", "mbfm_list_overloads"))
                .fluid(Arrays.asList(FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS), custom)
                .fluid(Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_TEMPERATURE), FluidState.LIQUID)
                .pressure(FluidPressure.LOW)
                .build();

        FluidProperty prop = mat.getProperty(PropertyKey.FLUID);
        assertEquals(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_PRESSURE), prop.getPrimaryKeys());
        assertSame(custom, prop.getQueuedBuilder(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_PRESSURE)));
        assertNotNull(prop.getQueuedBuilder(
                Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.LOW_TEMPERATURE, FluidStorageKeys.LOW_PRESSURE)));
        assertThrows(IllegalArgumentException.class, () -> Material.builder(10, new ResourceLocation("test", "mbfm_bad"))
                .fluid(Collections.singletonList(FluidStorageKeys.GAS), (FluidBuilder) null));
    }
}
