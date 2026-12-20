package gregtech.api.unification.ore;

import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.DustProperty;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.util.Hazard;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static gregtech.api.GTValues.M;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrePrefixLogicAndContractTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static Material mat(String name) {
        return new Material(new ResourceLocation("test", name)) {};
    }

    @Test
    void orePrefixLogicEvaluatesFlagsDamageAmountAndGeneration() {
        assertTrue(OrePrefixLogic.isUnificationEnabled(OrePrefixLogic.ENABLE_UNIFICATION));
        assertFalse(OrePrefixLogic.isUnificationEnabled(OrePrefixLogic.SELF_REFERENCING));
        assertTrue(OrePrefixLogic.isSelfReferencing(OrePrefixLogic.SELF_REFERENCING));
        assertEquals(2.0f, OrePrefixLogic.computeHotIngotDamage(false, 3000, 2.0f));
        assertEquals(2.0f, OrePrefixLogic.computeHotIngotDamage(true, 1750, 2.0f));
        assertEquals(3.0f, OrePrefixLogic.computeHotIngotDamage(true, 2750, 2.0f));
        assertEquals(0.0f, OrePrefixLogic.clampHazardDamage(null));
        assertEquals(0.0f, OrePrefixLogic.clampHazardDamage(Float.NaN));
        assertEquals(0.0f, OrePrefixLogic.clampHazardDamage(Float.POSITIVE_INFINITY));
        assertEquals(0.0f, OrePrefixLogic.clampHazardDamage(-1.5f));
        assertEquals(3.5f, OrePrefixLogic.clampHazardDamage(3.5f));
        assertEquals(M, OrePrefixLogic.computeMaterialAmount(M, false, 2f, M));
        assertEquals(M / 2, OrePrefixLogic.computeMaterialAmount(M, true, 0.5f, M));
        Material m = mat("logic_gen");
        assertTrue(OrePrefixLogic.shouldGenerateItem(false, false, null, m));
        assertFalse(OrePrefixLogic.shouldGenerateItem(true, false, null, m));
        assertFalse(OrePrefixLogic.shouldGenerateItem(false, true, null, m));
        assertFalse(OrePrefixLogic.shouldGenerateItem(false, false, x -> false, m));
    }

    @Test
    void prefixBuilderValidatesDuplicatesAndSelfReferencingNullMaterial() {
        assertThrows(IllegalArgumentException.class, () -> OrePrefix.Builder.of("dust", M).build());
        assertThrows(NullPointerException.class,
                () -> OrePrefix.Builder.of("utBadSelf", -1).flags(OrePrefix.Flags.SELF_REFERENCING).build());
        OrePrefix custom = OrePrefix.Builder.of("utCustomPrefix", M)
                .flags(OrePrefix.Flags.ENABLE_UNIFICATION)
                .condition(OrePrefix.Conditions.hasIngotProperty)
                .hazardDamage(Hazard.HEAT, m -> Float.NaN)
                .build();
        try {
            assertSame(custom, OrePrefix.getPrefix("utCustomPrefix"));
            assertEquals("utCustomPrefix", custom.name());
            assertEquals(custom, custom);
            assertNotEquals(custom, OrePrefix.dust);
            assertEquals(custom.name.hashCode(), custom.hashCode());
            assertTrue(custom.toString().startsWith("utCustomPrefix/"));
            assertEquals(0f, custom.getHazardDamage(Hazard.HEAT, mat("h_mat")));
            custom.setHazardDamage(Hazard.HEAT, null);
            assertEquals(0f, custom.getHazardDamage(Hazard.HEAT, mat("h_mat")));
        } finally {
            OrePrefix.unregisterPrefix("utCustomPrefix");
        }
        assertNull(OrePrefix.getPrefix("utCustomPrefix"));
    }

    @Test
    void prefixSupportsIgnoreAmountModificationSecondaryAndMarkerFlags() {
        OrePrefix p = OrePrefix.Builder.of("utModPrefix", M).build();
        Material m = mat("mod_mat");
        try {
            p.setIgnored(m);
            assertTrue(p.isIgnored(m));
            assertFalse(p.doGenerateItem(m));
            p.removeIgnored(m);
            assertFalse(p.isIgnored(m));
            p.modifyMaterialAmount(m, 0.25f);
            assertTrue(p.isAmountModified(m));
            assertEquals(M / 4, p.getMaterialAmount(m));
            assertEquals(M, p.getMaterialAmount(null));
            p.addSecondaryMaterial(new MaterialStack(m, M));
            assertEquals(1, p.secondaryMaterials.size());
            p.setAlternativeOreName("altUt");
            assertEquals("altUt", p.getAlternativeOreName());
            p.setMarkerPrefix(true);
            assertTrue(p.isMarkerPrefix());
        } finally {
            OrePrefix.unregisterPrefix("utModPrefix");
        }
    }

    @Test
    void processingHandlersSkipNoUnificationAndCleanThreadLocalsOnThrow() {
        OrePrefix p = OrePrefix.Builder.of("utHandlerPrefix", M).build();
        Material allowed = mat("handler_ok");
        allowed.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
        Material blocked = mat("handler_blocked");
        blocked.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
        blocked.getProperties().setProperty(PropertyKey.DUST, new DustProperty());
        blocked.getProperties().setProperty(PropertyKey.BLAST, new BlastProperty(2000));
        List<Material> seen = new ArrayList<>();
        try {
            p.addProcessingHandler(PropertyKey.INGOT, (prefix, material, prop) -> seen.add(material));
            p.addProcessingHandler((prefix, material) -> {
                assertSame(p, OrePrefix.getCurrentProcessingPrefix());
                assertSame(material, OrePrefix.getCurrentMaterial());
                throw new IllegalStateException("handler boom");
            });
            p.processOreRegistration(allowed);
            assertThrows(IllegalStateException.class, OrePrefix::runMaterialHandlers);
            assertNull(OrePrefix.getCurrentProcessingPrefix());
            assertNull(OrePrefix.getCurrentMaterial());
            assertEquals(1, seen.size());
        } finally {
            OrePrefix.unregisterPrefix("utHandlerPrefix");
        }
    }

    @Test
    void conditionsReflectMaterialPropertiesAndNoUnificationWorks() {
        OrePrefix p = OrePrefix.Builder.of("utNoUnif", M).build();
        try {
            Material m = mat("cond_mat");
            m.getProperties().setProperty(PropertyKey.DUST, new DustProperty());
            m.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
            assertTrue(OrePrefix.Conditions.hasDustProperty.test(m));
            assertTrue(OrePrefix.Conditions.hasIngotProperty.test(m));
            assertFalse(OrePrefix.Conditions.hasGemProperty.test(m));
            assertFalse(m.hasFlag(MaterialFlags.NO_UNIFICATION));
            assertEquals("utNoUnif", p.name());
        } finally {
            OrePrefix.unregisterPrefix("utNoUnif");
        }
    }
}
