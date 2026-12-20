package gregtech.api.fluids.store;

import gregtech.api.fluids.FluidState;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialIconType;
import gregtech.api.unification.material.properties.FluidProperty;
import gregtech.api.unification.material.properties.PropertyKey;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidStorageKeyAndKeysTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Test
    void fluidStorageKeyEnforcesUniquenessAndExposesMetadata() {
        ResourceLocation rl = new ResourceLocation("gregtech", "test_key_" + SEQ.incrementAndGet());
        FluidStorageKey key = new FluidStorageKey(rl, MaterialIconType.liquid,
                m -> "r." + m.getName(), m -> "t." + m.getName(), FluidState.LIQUID, 5);
        assertSame(key, FluidStorageKey.getByName(rl));
        assertEquals(rl, key.getResourceLocation());
        assertEquals(MaterialIconType.liquid, key.getIconType());
        assertEquals(FluidState.LIQUID, key.getDefaultFluidState());
        assertEquals(5, key.getRegistrationPriority());
        assertEquals(rl.hashCode(), key.hashCode());
        assertEquals(key, key);
        assertNotEquals(key, null);
        assertNotEquals(key, "other");
        assertTrue(key.toString().contains(rl.toString()));
        Material m = mock(Material.class);
        when(m.getName()).thenReturn("iron");
        assertEquals("r.iron", key.getRegistryNameFor(m));
        assertEquals("t.iron", key.getTranslationKeyFor(m));
        assertThrows(IllegalArgumentException.class,
                () -> new FluidStorageKey(rl, MaterialIconType.gas, mat -> "x", mat -> "y"));
        FluidStorageKey simple = new FluidStorageKey(
                new ResourceLocation("gregtech", "simple_" + SEQ.incrementAndGet()),
                MaterialIconType.gas, mat -> "a", mat -> "b");
        assertEquals(0, simple.getRegistrationPriority());
        assertNotEquals(key, simple);
    }

    @Test
    void builtInStorageKeysFormatRegistryNames() {
        Material m = mock(Material.class);
        FluidProperty prop = mock(FluidProperty.class);
        when(m.getName()).thenReturn("argon");
        when(m.getProperty(PropertyKey.FLUID)).thenReturn(prop);
        when(prop.getPrimaryKey()).thenReturn(FluidStorageKeys.GAS);
        assertEquals("liquid.argon", FluidStorageKeys.LIQUID.getRegistryNameFor(m));
        assertEquals("argon", FluidStorageKeys.GAS.getRegistryNameFor(m));
        assertEquals("plasma.argon", FluidStorageKeys.PLASMA.getRegistryNameFor(m));
        assertEquals("molten.argon", FluidStorageKeys.MOLTEN.getRegistryNameFor(m));
        when(prop.getPrimaryKey()).thenReturn(FluidStorageKeys.LIQUID);
        assertEquals("gas.argon", FluidStorageKeys.GAS.getRegistryNameFor(m));
        when(m.getProperty(PropertyKey.FLUID)).thenReturn(null);
        assertEquals("argon", FluidStorageKeys.prefixedRegistryName("gas.", FluidStorageKeys.GAS, m));
        assertTrue(FluidStorageKeys.MOLTEN.toString().contains("molten"));
    }

    @Test
    void builtInStorageKeysFormatTranslationsAcrossProperties() {
        Material m = mock(Material.class);
        FluidProperty prop = mock(FluidProperty.class);
        when(m.getProperty(PropertyKey.FLUID)).thenReturn(prop);
        when(prop.getPrimaryKey()).thenReturn(FluidStorageKeys.GAS);
        assertEquals("gregtech.fluid.generic", FluidStorageKeys.LIQUID.getTranslationKeyFor(m));
        assertEquals("gregtech.fluid.generic", FluidStorageKeys.GAS.getTranslationKeyFor(m));
        assertEquals("gregtech.fluid.plasma", FluidStorageKeys.PLASMA.getTranslationKeyFor(m));
        assertEquals("gregtech.fluid.generic", FluidStorageKeys.MOLTEN.getTranslationKeyFor(m));
        when(m.isElement()).thenReturn(true);
        assertEquals("gregtech.fluid.gas_generic", FluidStorageKeys.GAS.getTranslationKeyFor(m));
        when(m.hasProperty(PropertyKey.DUST)).thenReturn(true);
        assertEquals("gregtech.fluid.liquid_generic", FluidStorageKeys.LIQUID.getTranslationKeyFor(m));
        assertEquals("gregtech.fluid.gas_vapor", FluidStorageKeys.GAS.getTranslationKeyFor(m));
        when(m.hasProperty(PropertyKey.ALLOY_BLAST)).thenReturn(true);
        assertEquals("gregtech.fluid.molten", FluidStorageKeys.MOLTEN.getTranslationKeyFor(m));
        when(m.isElement()).thenReturn(false);
        when(m.hasProperty(PropertyKey.DUST)).thenReturn(false);
        when(m.getProperty(PropertyKey.FLUID)).thenReturn(null);
        assertEquals("gregtech.fluid.gas_generic", FluidStorageKeys.GAS.getTranslationKeyFor(m));
        when(m.getProperty(PropertyKey.FLUID)).thenReturn(prop);
        when(prop.getPrimaryKey()).thenReturn(FluidStorageKeys.LIQUID);
        assertEquals("gregtech.fluid.gas_generic", FluidStorageKeys.GAS.getTranslationKeyFor(m));
    }
}
