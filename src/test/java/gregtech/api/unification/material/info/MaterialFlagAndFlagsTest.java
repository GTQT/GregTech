package gregtech.api.unification.material.info;

import gregtech.api.GregTechAPI;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialFlagAndFlagsTest {

    private static Material mat(String name) {
        return new Material(new ResourceLocation("test", name)) {};
    }

    @Test
    void builderRegistersFlagWithCaseInsensitiveLookupAndValueEquality() {
        MaterialFlag custom = new MaterialFlag.Builder("ut_custom_flag").build();
        try {
            assertEquals("ut_custom_flag", custom.toString());
            assertSame(custom, MaterialFlag.getByName("UT_CUSTOM_FLAG"));
            assertNull(MaterialFlag.getByName("ut_missing_flag"));
            ArrayList<String> names = new ArrayList<>(Arrays.asList("ut_custom_flag", "missing"));
            assertEquals(Arrays.asList(custom, null), MaterialFlag.getFlagListByName(names));
            MaterialFlag copy = new MaterialFlag.Builder("ut_custom_flag").build();
            assertEquals(custom, copy);
            assertEquals(custom.hashCode(), copy.hashCode());
            assertNotEquals(custom, MaterialFlags.NO_UNIFICATION);
            assertNotEquals(custom, null);
        } finally {
            MaterialFlag.unregisterFlag(custom);
        }
    }

    @Test
    void verifyFlagExpandsTransitiveDependenciesAndWarnsOnMissingProperties() {
        MaterialFlag base = new MaterialFlag.Builder("ut_base").requireProps(PropertyKey.DUST).build();
        MaterialFlag mid = new MaterialFlag.Builder("ut_mid").requireFlags(base).build();
        MaterialFlag top = new MaterialFlag.Builder("ut_top").requireFlags(mid).requireProps(PropertyKey.INGOT).build();
        try {
            Material m = mat("flag_verify");
            m.getProperties().setProperty(PropertyKey.DUST, new DustProperty());
            Set<MaterialFlag> resolved = top.verifyFlag(m);
            assertTrue(resolved.contains(mid));
            assertTrue(resolved.contains(base));
            m.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
            assertTrue(top.verifyFlag(m).contains(base));
        } finally {
            MaterialFlag.unregisterFlag(base);
            MaterialFlag.unregisterFlag(mid);
            MaterialFlag.unregisterFlag(top);
        }
    }

    @Test
    void verifyFlagTerminatesOnDependencyCycles() {
        MaterialFlag.Builder aBuilder = new MaterialFlag.Builder("ut_cycle_a");
        MaterialFlag.Builder bBuilder = new MaterialFlag.Builder("ut_cycle_b");
        MaterialFlag a = aBuilder.build();
        MaterialFlag b = bBuilder.build();
        try {
            aBuilder.requireFlags(b);
            bBuilder.requireFlags(a);
            Set<MaterialFlag> deps = a.verifyFlag(mat("flag_cycle"));
            assertTrue(deps.contains(a));
            assertTrue(deps.contains(b));
        } finally {
            MaterialFlag.unregisterFlag(a);
            MaterialFlag.unregisterFlag(b);
        }
    }

    @Test
    void checkMaterialHasFlagEvaluatesWhitelistAndBlacklistMatrix() {
        Material m = mat("flag_matrix");
        MaterialFlag allow = new MaterialFlag.Builder("ut_allow").build();
        MaterialFlag deny = new MaterialFlag.Builder("ut_deny").build();
        try {
            m.getProperties().setProperty(PropertyKey.DUST, new DustProperty());
            assertTrue(MaterialFlag.checkMaterialHasFlag(m, null, null));
            assertTrue(MaterialFlag.checkMaterialHasFlag(m, Collections.emptyList(), Collections.emptyList()));
            assertFalse(MaterialFlag.checkMaterialHasFlag(m, Collections.singletonList(allow), null));
            assertTrue(MaterialFlag.checkMaterialHasFlag(m, null, Collections.singletonList(deny)));
            m.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
            IMaterialRegistryManager prev = GregTechAPI.materialManager;
            IMaterialRegistryManager mgr = Mockito.mock(IMaterialRegistryManager.class);
            Mockito.when(mgr.canModifyMaterials()).thenReturn(true);
            Mockito.when(mgr.getRegistry(Mockito.anyString())).thenReturn(Mockito.mock(MaterialRegistry.class));
            GregTechAPI.materialManager = mgr;
            try {
                Material real = Material.builder(1, new ResourceLocation("test", "flag_real")).dust().flags(allow).build();
                assertTrue(MaterialFlag.checkMaterialHasFlag(real, Collections.singletonList(allow), null));
                assertFalse(MaterialFlag.checkMaterialHasFlag(real, null, Collections.singletonList(allow)));
                assertNotEquals(allow, "not_a_flag");
            } finally {
                GregTechAPI.materialManager = prev;
            }
        } finally {
            MaterialFlag.unregisterFlag(allow);
            MaterialFlag.unregisterFlag(deny);
        }
    }

    @Test
    void materialFlagsManagesBuiltInChainsAndStringFormatting() {
        Material m = mat("flags_chain");
        m.getProperties().setProperty(PropertyKey.DUST, new DustProperty());
        m.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
        MaterialFlags flags = new MaterialFlags();
        flags.addFlags(MaterialFlags.GENERATE_ROTOR, MaterialFlags.DISABLE_ALLOY_PROPERTY);
        flags.verify(m);
        assertTrue(flags.hasFlag(MaterialFlags.GENERATE_BOLT_SCREW));
        assertTrue(flags.hasFlag(MaterialFlags.GENERATE_ROD));
        assertTrue(flags.hasFlag(MaterialFlags.GENERATE_RING));
        assertTrue(flags.hasFlag(MaterialFlags.GENERATE_PLATE));
        assertTrue(flags.hasFlag(MaterialFlags.NO_ALLOY_BLAST_RECIPES));
        assertTrue(flags.toString().contains("generate_rotor"));
        flags.removeFlags(MaterialFlags.GENERATE_ROTOR);
        assertFalse(flags.hasFlag(MaterialFlags.GENERATE_ROTOR));
    }
}
