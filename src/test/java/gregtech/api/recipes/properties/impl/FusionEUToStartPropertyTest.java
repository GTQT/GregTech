package gregtech.api.recipes.properties.impl;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FusionEUToStartPropertyTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void fusionEuToStartPropertySerializationAndTierLookupRestoresStaticState() {
        FusionEUToStartProperty prop = FusionEUToStartProperty.getInstance();
        assertSame(prop, GregTechAPI.RECIPE_PROPERTIES.get(FusionEUToStartProperty.KEY));
        assertEquals(160_000_000L, prop.deserialize(prop.serialize(160_000_000L)));

        FusionEUToStartProperty.registerFusionTier(10, "MK5");
        FusionEUToStartProperty.registerFusionTier(11, "MK6");
        try {
            assertEquals(10, FusionEUToStartProperty.getFusionTier(2_560_000_000L));
            assertEquals(11, FusionEUToStartProperty.getFusionTier(2_560_000_001L));
            assertEquals(11, FusionEUToStartProperty.getFusionTier(5_120_000_000L));
            assertEquals(0, FusionEUToStartProperty.getFusionTier(Long.MAX_VALUE));
            assertThrows(NullPointerException.class, () -> FusionEUToStartProperty.registerFusionTier(12, null));
        } finally {
            FusionEUToStartProperty.unregisterFusionTier(10);
            FusionEUToStartProperty.unregisterFusionTier(11);
        }
    }
}
