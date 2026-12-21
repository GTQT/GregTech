package gregtech.integration.tconstruct.api;

import gregtech.api.GregTechAPI;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.integration.tconstruct.TiCSmeltery;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TiCApiRegistriesTest {

    private static IModuleManager prevModules;
    private IMaterialRegistryManager prevManager;

    @BeforeAll
    static void boot() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void shutdown() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @BeforeEach
    void setUp() {
        prevManager = GregTechAPI.materialManager;
        IMaterialRegistryManager mockManager = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry mockRegistry = Mockito.mock(MaterialRegistry.class);
        Mockito.when(mockManager.canModifyMaterials()).thenReturn(true);
        Mockito.when(mockManager.getRegistry(Mockito.anyString())).thenReturn(mockRegistry);
        GregTechAPI.materialManager = mockManager;
    }

    @AfterEach
    void tearDown() {
        GregTechAPI.materialManager = prevManager;
    }

    private static Material mat(int id, String name) {
        return new Material.Builder(id, new ResourceLocation("gregtech", name)).build();
    }

    @Test
    void harvestLevelsEnforcesValidationOnRegisterAndRegisterIfAbsent() {
        try {
            HarvestLevels.register(55, "Titanium");
            assertEquals("Titanium", HarvestLevels.getNames().get(55));
            HarvestLevels.registerIfAbsent(55, "Ignored");
            assertEquals("Titanium", HarvestLevels.getNames().get(55));
            HarvestLevels.registerIfAbsent(56, "Neutronium");
            assertEquals("Neutronium", HarvestLevels.getNames().get(56));
        } finally {
            HarvestLevels.unregister(55);
            HarvestLevels.unregister(56);
        }

        assertThrows(IllegalArgumentException.class, () -> HarvestLevels.register(4, "Cobalt"));
        assertThrows(IllegalArgumentException.class, () -> HarvestLevels.register(5, "  "));
        assertThrows(IllegalArgumentException.class, () -> HarvestLevels.registerIfAbsent(4, "Invalid"));
        assertThrows(IllegalArgumentException.class, () -> HarvestLevels.registerIfAbsent(7, null));
        assertThrows(UnsupportedOperationException.class, () -> HarvestLevels.getNames().put(99, "X"));
    }

    @Test
    void elasticMaterialsSeedsDefaultsAndPreservesOverrides() {
        Material[] prev = { Materials.Rubber, Materials.SiliconeRubber,
                Materials.StyreneButadieneRubber, Materials.Polyethylene };
        Material[] fresh = { mat(31100, "tic_rubber"), mat(31101, "tic_silicone"),
                mat(31102, "tic_sbr"), mat(31103, "tic_pe"), mat(31104, "tic_kevlar") };
        try {
            Materials.Rubber = fresh[0];
            Materials.SiliconeRubber = fresh[1];
            Materials.StyreneButadieneRubber = fresh[2];
            Materials.Polyethylene = fresh[3];
            ElasticMaterials.register(fresh[4], 1.3f, 0.95f, 1.2f);
            ElasticMaterials.registerIfAbsent(fresh[4], 2.0f, 1.0f, 2.0f);
            ElasticMaterials.Entry e = ElasticMaterials.getEntries().get(fresh[4]);
            assertEquals(1.3f, e.getStringModifier(), 1e-6f);
            assertEquals(0.95f, e.getFletchingAccuracy(), 1e-6f);
            assertEquals(1.2f, e.getFletchingModifier(), 1e-6f);
            assertEquals(1.0f, ElasticMaterials.getEntries().get(fresh[0]).getStringModifier(), 1e-6f);
            assertEquals(1.05f, ElasticMaterials.getEntries().get(fresh[1]).getStringModifier(), 1e-6f);
            assertEquals(1.1f, ElasticMaterials.getEntries().get(fresh[2]).getStringModifier(), 1e-6f);
            assertEquals(0.8f, ElasticMaterials.getEntries().get(fresh[3]).getStringModifier(), 1e-6f);
        } finally {
            for (Material m : fresh) ElasticMaterials.unregister(m);
            Materials.Rubber = prev[0];
            Materials.SiliconeRubber = prev[1];
            Materials.StyreneButadieneRubber = prev[2];
            Materials.Polyethylene = prev[3];
        }
    }

    @Test
    void elasticMaterialsGetEntriesSkipsUnregisteredDefaultMaterials() {
        Material[] prev = { Materials.Rubber, Materials.SiliconeRubber,
                Materials.StyreneButadieneRubber, Materials.Polyethylene };
        try {
            Materials.Rubber = null;
            Materials.SiliconeRubber = null;
            Materials.StyreneButadieneRubber = null;
            Materials.Polyethylene = null;
            ElasticMaterials.getEntries();
        } finally {
            Materials.Rubber = prev[0];
            Materials.SiliconeRubber = prev[1];
            Materials.StyreneButadieneRubber = prev[2];
            Materials.Polyethylene = prev[3];
        }
    }

    @Test
    void elasticMaterialsRejectsInvalidFloatAndNullArguments() {
        Material custom = mat(31105, "tic_bad_polymer");
        assertThrows(IllegalArgumentException.class, () -> ElasticMaterials.register(null, 1f, 1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> ElasticMaterials.register(custom, 0f, 1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> ElasticMaterials.register(custom, Float.NaN, 1f, 1f));
        assertThrows(IllegalArgumentException.class,
                () -> ElasticMaterials.register(custom, Float.POSITIVE_INFINITY, 1f, 1f));
        assertThrows(IllegalArgumentException.class, () -> ElasticMaterials.register(custom, 1f, 0f, 1f));
        assertThrows(IllegalArgumentException.class, () -> ElasticMaterials.register(custom, 1f, 1.01f, 1f));
        assertThrows(IllegalArgumentException.class, () -> ElasticMaterials.register(custom, 1f, Float.NaN, 1f));
        assertThrows(IllegalArgumentException.class, () -> ElasticMaterials.register(custom, 1f, 1f, 0f));
        assertThrows(IllegalArgumentException.class, () -> ElasticMaterials.register(custom, 1f, 1f, Float.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> ElasticMaterials.register(custom, 1f, 1f, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class,
                () -> ElasticMaterials.registerIfAbsent(custom, 1f, 1.01f, 1f));
    }

    @Test
    void smelteryHelperDelegatesDefaultTemperatureToTiCSmeltery() {
        Material low = mat(31106, "tic_low_temp");
        Material high = new Material.Builder(31107, new ResourceLocation("gregtech", "tic_high_temp"))
                .ingot().blast(3000).build();

        assertEquals(300, SmelteryHelper.getDefaultTemperature(low));
        assertEquals(900, SmelteryHelper.getDefaultTemperature(high));
        assertEquals(900, TiCSmeltery.getMeltingTemperature(high));
    }
}
