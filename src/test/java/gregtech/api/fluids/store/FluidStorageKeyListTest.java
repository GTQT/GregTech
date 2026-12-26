package gregtech.api.fluids.store;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidPressure;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.FluidTemperature;
import gregtech.api.unification.Elements;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialIconType;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidStorageKeyListTest {

    private static final AtomicInteger SEQ = new AtomicInteger();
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
    void temperatureAndPressureEnumsMapToExpectedStorageKeysAndPredicates() {
        assertSame(FluidStorageKeys.HIGH_TEMPERATURE, FluidTemperature.HIGH.getStorageKey());
        assertSame(FluidStorageKeys.LOW_TEMPERATURE, FluidTemperature.LOW.getStorageKey());
        assertSame(FluidStorageKeys.STANDARD_TEMPERATURE, FluidTemperature.STANDARD.getStorageKey());
        assertSame(FluidStorageKeys.HIGH_PRESSURE, FluidPressure.HIGH.getStorageKey());
        assertSame(FluidStorageKeys.LOW_PRESSURE, FluidPressure.LOW.getStorageKey());
        assertSame(FluidStorageKeys.STANDARD_PRESSURE, FluidPressure.STANDARD.getStorageKey());

        assertTrue(FluidTemperature.isTemperatureKey(FluidStorageKeys.HIGH_TEMPERATURE));
        assertTrue(FluidTemperature.isTemperatureKey(FluidStorageKeys.LOW_TEMPERATURE));
        assertTrue(FluidTemperature.isTemperatureKey(FluidStorageKeys.STANDARD_TEMPERATURE));
        assertFalse(FluidTemperature.isTemperatureKey(null));
        assertFalse(FluidTemperature.isTemperatureKey(FluidStorageKeys.GAS));
        assertFalse(FluidTemperature.isTemperatureKey(FluidStorageKeys.HIGH_PRESSURE));

        assertTrue(FluidPressure.isPressureKey(FluidStorageKeys.HIGH_PRESSURE));
        assertTrue(FluidPressure.isPressureKey(FluidStorageKeys.LOW_PRESSURE));
        assertTrue(FluidPressure.isPressureKey(FluidStorageKeys.STANDARD_PRESSURE));
        assertFalse(FluidPressure.isPressureKey(null));
        assertFalse(FluidPressure.isPressureKey(FluidStorageKeys.LIQUID));
        assertFalse(FluidPressure.isPressureKey(FluidStorageKeys.LOW_TEMPERATURE));
    }

    @Test
    void keysAndNormalizeKeysSortDeterministicallyDeduplicateAndRejectInvalid() {
        List<FluidStorageKey> expected = Arrays.asList(
                FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE);
        List<FluidStorageKey> reordered = FluidStorageKey.keys(
                FluidStorageKeys.GAS, FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.HIGH_TEMPERATURE);
        List<FluidStorageKey> reversed = FluidStorageKey.normalizeKeys(Arrays.asList(
                FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.GAS));
        assertEquals(expected, reordered);
        assertEquals(expected, reversed);
        assertThrows(UnsupportedOperationException.class, () -> reordered.add(FluidStorageKeys.LIQUID));

        assertEquals(Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE),
                FluidStorageKey.keys(FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.GAS));
        assertEquals(Collections.singletonList(FluidStorageKeys.GAS),
                FluidStorageKey.keys(FluidStorageKeys.GAS, FluidStorageKeys.GAS));
        assertEquals(0, FluidStorageKeys.GAS.getKeyOrder());
        assertEquals(10, FluidStorageKeys.HIGH_TEMPERATURE.getKeyOrder());
        assertEquals(20, FluidStorageKeys.HIGH_PRESSURE.getKeyOrder());

        assertThrows(IllegalArgumentException.class, () -> FluidStorageKey.keys((FluidStorageKey[]) null));
        assertThrows(IllegalArgumentException.class, () -> FluidStorageKey.keys());
        assertThrows(IllegalArgumentException.class, () -> FluidStorageKey.normalizeKeys(null));
        assertThrows(IllegalArgumentException.class, () -> FluidStorageKey.normalizeKeys(Collections.emptyList()));
        assertThrows(IllegalArgumentException.class,
                () -> FluidStorageKey.normalizeKeys(Collections.singletonList(null)));
        assertThrows(IllegalArgumentException.class,
                () -> FluidStorageKey.keys(FluidStorageKeys.GAS, null));
    }

    @Test
    void registryNameForListPreservesSingleKeyAndPrefixesMultiKeyVariants() {
        Material oxygen = Material.builder(1, new ResourceLocation("test", "fskl_oxygen"))
                .gas().liquid().build();
        assertEquals("fskl_oxygen", FluidStorageKey.getRegistryNameFor(
                Collections.singletonList(FluidStorageKeys.GAS), oxygen));
        assertEquals("liquid.fskl_oxygen", FluidStorageKey.getRegistryNameFor(
                Collections.singletonList(FluidStorageKeys.LIQUID), oxygen));
        assertEquals("high_temperature.high_pressure.fskl_oxygen", FluidStorageKey.getRegistryNameFor(
                Arrays.asList(FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE),
                oxygen));
        assertEquals("high_temperature.high_pressure.liquid.fskl_oxygen", FluidStorageKey.getRegistryNameFor(
                Arrays.asList(FluidStorageKeys.LIQUID, FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE),
                oxygen));

        ResourceLocation suffixRl = new ResourceLocation("test", "ut_suffix_" + SEQ.incrementAndGet());
        FluidStorageKey suffixKey = new FluidStorageKey(suffixRl, MaterialIconType.liquid,
                m -> "supercritical." + m.getName(), m -> "test.fluid.supercritical", null, 0, 30);
        FluidStorageKey bareKey = new FluidStorageKey(
                new ResourceLocation("test", "ut_bare_" + SEQ.incrementAndGet()), MaterialIconType.liquid,
                m -> "exotic", m -> "test.fluid.exotic", null, 0, 30);
        assertEquals(suffixRl.hashCode(), suffixKey.hashCode());
        assertEquals(Arrays.asList(bareKey, suffixKey), FluidStorageKey.keys(suffixKey, bareKey));
        assertEquals("high_temperature.high_pressure.supercritical.fskl_oxygen", FluidStorageKey.getRegistryNameFor(
                Arrays.asList(suffixKey, FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS,
                        FluidStorageKeys.HIGH_TEMPERATURE), oxygen));
        assertEquals("high_temperature.exotic.fskl_oxygen", FluidStorageKey.getRegistryNameFor(
                Arrays.asList(bareKey, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE), oxygen));
        assertThrows(IllegalArgumentException.class,
                () -> FluidStorageKey.getRegistryNameFor(Collections.singletonList(FluidStorageKeys.GAS), null));
    }

    @Test
    void registryNameForListFallsBackToKeyPathWhenSecondaryKeyReturnsBareName() {
        Material liquidPrimary = Material.builder(3, new ResourceLocation("test", "fskl_liq_primary"))
                .liquid().gas().build();
        assertEquals("gas.fskl_liq_primary", FluidStorageKey.getRegistryNameFor(
                Collections.singletonList(FluidStorageKeys.GAS), liquidPrimary));
        assertEquals("liquid.gas.fskl_liq_primary", FluidStorageKey.getRegistryNameFor(
                Arrays.asList(FluidStorageKeys.GAS, FluidStorageKeys.LIQUID), liquidPrimary));

        FluidStorageKey bareMirror = new FluidStorageKey(
                new ResourceLocation("test", "ut_mirror_" + SEQ.incrementAndGet()), MaterialIconType.liquid,
                Material::getName, m -> "test.fluid.mirror", null, 0, 30);
        String name = FluidStorageKey.getRegistryNameFor(
                Arrays.asList(FluidStorageKeys.LIQUID, bareMirror), liquidPrimary);
        assertEquals(bareMirror.getResourceLocation().getPath() + ".fskl_liq_primary", name);
    }

    @Test
    void translationKeysDefaultStateAndRegistrationPriorityFollowCanonicalOrder() {
        Material argon = Material.builder(2, new ResourceLocation("test", "fskl_argon"))
                .element(Elements.Ar).gas().build();
        List<String> single = FluidStorageKey.getTranslationKeysFor(
                Collections.singletonList(FluidStorageKeys.GAS), argon);
        List<String> multi = FluidStorageKey.getTranslationKeysFor(
                Arrays.asList(FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.GAS, FluidStorageKeys.HIGH_TEMPERATURE),
                argon);
        assertEquals(Collections.singletonList("gregtech.fluid.gas_generic"), single);
        assertEquals(Arrays.asList(
                "gregtech.fluid.gas_generic", "gregtech.fluid.high_temperature", "gregtech.fluid.high_pressure"),
                multi);
        assertThrows(UnsupportedOperationException.class, () -> multi.add("extra"));
        assertThrows(IllegalArgumentException.class,
                () -> FluidStorageKey.getTranslationKeysFor(Collections.singletonList(FluidStorageKeys.GAS), null));

        assertEquals(FluidState.GAS, FluidStorageKey.getDefaultFluidState(
                Arrays.asList(FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.GAS)));
        assertEquals(FluidState.LIQUID, FluidStorageKey.getDefaultFluidState(
                Arrays.asList(FluidStorageKeys.HIGH_PRESSURE, FluidStorageKeys.LIQUID)));
        assertNull(FluidStorageKey.getDefaultFluidState(
                Arrays.asList(FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.HIGH_PRESSURE)));

        assertEquals(-1, FluidStorageKey.getRegistrationPriority(
                Arrays.asList(FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.PLASMA)));
        assertEquals(0, FluidStorageKey.getRegistrationPriority(
                Arrays.asList(FluidStorageKeys.HIGH_TEMPERATURE, FluidStorageKeys.GAS)));
    }
}
