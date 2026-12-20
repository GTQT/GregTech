package gregtech.api.unification.material.properties;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.common.ConfigHolder;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialPropertiesVerificationTest {

    private IMaterialRegistryManager prevManager;
    private boolean prevDebug;

    @BeforeEach
    void setUp() {
        prevManager = GregTechAPI.materialManager;
        prevDebug = ConfigHolder.misc.debug;
        IMaterialRegistryManager mgr = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry reg = Mockito.mock(MaterialRegistry.class);
        Mockito.when(mgr.canModifyMaterials()).thenReturn(true);
        Mockito.when(mgr.getRegistry(Mockito.anyString())).thenReturn(reg);
        GregTechAPI.materialManager = mgr;
    }

    @AfterEach
    void tearDown() {
        GregTechAPI.materialManager = prevManager;
        ConfigHolder.misc.debug = prevDebug;
    }

    @Test
    void emptyPropertiesBecomeEmptyPlaceholderWithAndWithoutDebug() {
        ConfigHolder.misc.debug = false;
        MaterialProperties p1 = new MaterialProperties();
        p1.verify();
        assertTrue(p1.hasProperty(PropertyKey.EMPTY));

        ConfigHolder.misc.debug = true;
        MaterialProperties p2 = new MaterialProperties();
        p2.verify();
        assertTrue(p2.hasProperty(PropertyKey.EMPTY));
        assertTrue(p2.toString().contains("empty"));
    }

    @Test
    void setPropertyIgnoresNullAndDuplicateAndEvictsEmptyPlaceholder() {
        MaterialProperties props = new MaterialProperties();
        props.setProperty(PropertyKey.DUST, null);
        assertTrue(props.isEmpty());
        props.ensureSet(PropertyKey.EMPTY);
        DustProperty first = new DustProperty(2, 100);
        DustProperty second = new DustProperty(4, 200);
        props.setProperty(PropertyKey.DUST, first);
        props.setProperty(PropertyKey.DUST, second);
        assertFalse(props.hasProperty(PropertyKey.EMPTY));
        assertSame(first, props.getProperty(PropertyKey.DUST));
        props.removeProperty(PropertyKey.DUST);
        props.removeProperty(PropertyKey.DUST);
        assertNull(props.getProperty(PropertyKey.DUST));
    }

    @Test
    void addAndRemoveCustomBaseTypeControlsVerification() {
        PropertyKey<ToxicProperty> customKey = new PropertyKey<>("ut_base_tox", ToxicProperty.class);
        MaterialProperties props = new MaterialProperties();
        props.setProperty(customKey, new ToxicProperty(1.0f));
        assertThrows(IllegalArgumentException.class, props::verify);
        MaterialProperties.addBaseType(customKey);
        try {
            props.verify();
            assertTrue(props.hasProperty(customKey));
        } finally {
            MaterialProperties.removeBaseType(customKey);
        }
        assertThrows(IllegalArgumentException.class, props::verify);
    }

    @Test
    void verifiesTransitiveDependenciesAndRejectsAllPropertyConflicts() {
        Material m1 = Material.builder(1, new ResourceLocation("test", "mp_conflict")).build();
        m1.getProperties().setProperty(PropertyKey.FLUID_PIPE, new FluidPipeProperties());
        m1.getProperties().setProperty(PropertyKey.ITEM_PIPE, new ItemPipeProperties());
        assertThrows(IllegalStateException.class, m1::verifyMaterial);

        Material m2 = Material.builder(2, new ResourceLocation("test", "mp_poly_gem")).build();
        m2.getProperties().setProperty(PropertyKey.POLYMER, new PolymerProperty());
        m2.getProperties().setProperty(PropertyKey.GEM, new GemProperty());
        assertThrows(IllegalStateException.class, m2::verifyMaterial);

        Material m3 = Material.builder(3, new ResourceLocation("test", "mp_wire")).build();
        m3.getProperties().setProperty(PropertyKey.WIRE, new WireProperties());
        m3.getProperties().verify();
        assertTrue(m3.hasProperty(PropertyKey.DUST));
    }

    @Test
    void allTwentyFiveBuiltInPropertyKeysAreUniqueAndSupportCastAndEquality() {
        Set<PropertyKey<?>> keys = new HashSet<>(Arrays.asList(
                PropertyKey.BLAST, PropertyKey.MIX, PropertyKey.FISSION_FUEL, PropertyKey.DUST,
                PropertyKey.FLUID_PIPE, PropertyKey.FLUID, PropertyKey.GEM, PropertyKey.INGOT,
                PropertyKey.POLYMER, PropertyKey.ITEM_PIPE, PropertyKey.ORE, PropertyKey.TOOL,
                PropertyKey.EXTRATOOL, PropertyKey.ROTOR, PropertyKey.WIRE, PropertyKey.HEAT_CONDUCTOR,
                PropertyKey.OPTICAL_CABLE, PropertyKey.WOOD, PropertyKey.ALLOY_BLAST, PropertyKey.COOLANT,
                PropertyKey.MODERATOR, PropertyKey.TOXIC, PropertyKey.RADIOACTIVE, PropertyKey.COLD,
                PropertyKey.EMPTY));
        assertEquals(25, keys.size());
        PropertyKey<DustProperty> dup = new PropertyKey<>("dust", DustProperty.class);
        assertEquals(PropertyKey.DUST, dup);
        assertEquals(PropertyKey.DUST.hashCode(), dup.hashCode());
        assertNotEquals(PropertyKey.DUST, "dust");
        assertEquals("dust", PropertyKey.DUST.toString());
        assertSame(DustProperty.class, PropertyKey.DUST.cast(new DustProperty()).getClass());
    }
}
