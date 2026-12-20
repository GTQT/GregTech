package gregtech.api.unification.material;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.Elements;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.info.MaterialIconSet;
import gregtech.api.unification.material.properties.BlastProperty;
import gregtech.api.unification.material.properties.FluidProperty;
import gregtech.api.unification.material.properties.GemProperty;
import gregtech.api.unification.material.properties.IngotProperty;
import gregtech.api.unification.material.properties.MaterialToolProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialCoreTest {

    private static IModuleManager prevModules;
    private IMaterialRegistryManager prevManager;
    private IMaterialRegistryManager mockManager;
    private MaterialRegistry mockRegistry;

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
        mockManager = Mockito.mock(IMaterialRegistryManager.class);
        mockRegistry = Mockito.mock(MaterialRegistry.class);
        Mockito.when(mockManager.canModifyMaterials()).thenReturn(true);
        Mockito.when(mockManager.getRegistry(Mockito.anyString())).thenReturn(mockRegistry);
        GregTechAPI.materialManager = mockManager;
    }

    @AfterEach
    void tearDown() {
        GregTechAPI.materialManager = prevManager;
    }

    @Test
    void identityNamingRgbIconSetFormulaAndTooltipsWork() {
        Material m = Material.builder(12, new ResourceLocation("test", "iron_alloy")).ingot().build();
        assertEquals("iron_alloy", m.getName());
        assertEquals("test", m.getModid());
        assertEquals("IronAlloy", m.toCamelCaseString());
        assertEquals("test.material.iron_alloy", m.getUnlocalizedName());
        assertEquals("test:iron_alloy", m.getRegistryName());
        assertEquals("iron_alloy", m.toString());
        assertEquals(12, m.getId());
        assertSame(mockRegistry, m.getRegistry());
        m.setMaterialRGB(0x123456);
        assertEquals(0x123456, m.getMaterialRGB());
        m.setMaterialIconSet(MaterialIconSet.SHINY);
        assertSame(MaterialIconSet.SHINY, m.getMaterialIconSet());
        m.setFormula("Fe2O3", true);
        assertEquals("Fe₂O₃", m.getChemicalFormula());
        m.setTooltips("tip");
        assertEquals("tip", m.getTooltips());
        assertEquals(new MaterialStack(m, 3), m.multiply(3));
    }

    @Test
    void flagsAndPropertiesMutateWhenOpenAndFailFastWhenFrozen() {
        Material m = Material.builder(1, new ResourceLocation("test", "mutable_mat")).dust().build();
        m.addFlags("flammable");
        assertTrue(m.hasFlag(MaterialFlags.FLAMMABLE));
        assertTrue(m.hasFlags(MaterialFlags.FLAMMABLE));
        assertTrue(m.hasAnyOfFlags(MaterialFlags.FLAMMABLE, MaterialFlags.EXPLOSIVE));
        assertTrue(m.hasFlags(Collections.singletonList(MaterialFlags.FLAMMABLE)));
        assertTrue(m.hasAnyOfFlags(Arrays.asList(MaterialFlags.FLAMMABLE, MaterialFlags.EXPLOSIVE)));
        m.removeFlags(MaterialFlags.FLAMMABLE);
        assertFalse(m.hasFlag(MaterialFlags.FLAMMABLE));
        m.setProperty(PropertyKey.INGOT, new IngotProperty());
        assertTrue(m.isSolid());
        m.removeProperty(PropertyKey.INGOT);
        assertFalse(m.isSolid());

        Mockito.when(mockManager.canModifyMaterials()).thenReturn(false);
        assertThrows(IllegalStateException.class, () -> m.addFlags(MaterialFlags.FLAMMABLE));
        assertThrows(IllegalStateException.class, () -> m.removeFlags(MaterialFlags.FLAMMABLE));
        assertThrows(IllegalStateException.class, () -> m.setProperty(PropertyKey.GEM, new GemProperty()));
        assertThrows(IllegalStateException.class, () -> m.removeProperty(PropertyKey.DUST));
    }

    @Test
    void elementMetricsRadioactivityAndDecayWeightCompoundAmounts() {
        Material u = Material.builder(1, new ResourceLocation("test", "u_elem")).dust().element(Elements.U235).build();
        Material c = Material.builder(2, new ResourceLocation("test", "c_elem")).dust().element(Elements.C).build();
        Material mix = Material.builder(3, new ResourceLocation("test", "u_mix"))
                .dust().components(u, 2, c, 1).build();
        Material stableMix = Material.builder(4, new ResourceLocation("test", "c_mix")).dust().components(c, 2).build();
        assertTrue(u.isElement());
        assertSame(Elements.U235, u.getElement());
        assertTrue(u.isRadioactive());
        assertTrue(mix.isRadioactive());
        assertFalse(stableMix.isRadioactive());
        assertFalse(c.isRadioactive());
        assertEquals(0.0D, c.getDecaysPerSecond());
        assertTrue(u.getDecaysPerSecond() > 0.0D);
        assertEquals(u.getDecaysPerSecond() * 2.0D, mix.getDecaysPerSecond(), 1e-6);
        assertEquals(Elements.U235.getProtons(), u.getProtons());
        assertEquals(Elements.U235.getNeutrons(), u.getNeutrons());
        assertEquals(Elements.U235.getMass(), u.getMass());
        assertTrue(mix.getMass() > 0 && mix.getProtons() > 0 && mix.getNeutrons() > 0);
    }

    @Test
    void harvestLevelsBlastTempWorkingTierAndComparisonWork() {
        Material noProps = Material.builder(1, new ResourceLocation("test", "alpha")).build();
        assertThrows(IllegalArgumentException.class, noProps::getBlockHarvestLevel);
        assertThrows(IllegalArgumentException.class, noProps::getToolHarvestLevel);
        assertEquals(0, noProps.getBlastTemperature());

        Material full = Material.builder(2, new ResourceLocation("test", "beta"))
                .dust(3).toolStats(MaterialToolProperty.Builder.of(4f, 2f, 100, 3).build())
                .blast(1800, BlastProperty.GasTier.LOW).workingTier(5).build();
        assertEquals(2, full.getBlockHarvestLevel());
        assertEquals(3, full.getToolHarvestLevel());
        assertEquals(1800, full.getBlastTemperature());
        assertEquals(5, full.getWorkingTier());
        full.setWorkingTier(0);
        assertEquals(0, full.getWorkingTier());
        assertThrows(IllegalArgumentException.class, () -> full.setWorkingTier(-1));
        assertTrue(noProps.compareTo(full) < 0);
    }

    @Test
    void fluidAccessAndPlasmaRespectPrimaryLiquidGasFallback() {
        Material noFluid = Material.builder(1, new ResourceLocation("test", "dry")).dust().build();
        assertFalse(noFluid.hasFluid());
        assertThrows(IllegalArgumentException.class, noFluid::getFluid);
        assertThrows(IllegalArgumentException.class, () -> noFluid.getFluid(FluidStorageKeys.LIQUID));

        Fluid gas = RecipeUnitTestFixtures.testFluid("ut_mat_gas");
        Fluid plasma = RecipeUnitTestFixtures.testFluid("ut_mat_plasma");
        Material wet = Material.builder(2, new ResourceLocation("test", "wet"))
                .fluid(gas, FluidStorageKeys.GAS, FluidState.GAS)
                .fluid(plasma, FluidStorageKeys.PLASMA, FluidState.PLASMA).build();
        assertTrue(wet.hasFluid());
        assertSame(gas, wet.getFluid());
        assertEquals(250, wet.getFluid(250).amount);
        assertSame(plasma, wet.getPlasma(500).getFluid());
        FluidProperty prop = wet.getProperty(PropertyKey.FLUID);
        prop.setPrimaryKey(FluidStorageKeys.LIQUID);
        assertSame(gas, wet.getFluid());
    }

    @Test
    void decompositionFlagInferenceAndSetComponentsUpdateFormula() {
        Material metalA = Material.builder(1, new ResourceLocation("test", "ma")).ingot().build().setFormula("A");
        Material metalB = Material.builder(2, new ResourceLocation("test", "mb")).ingot().build().setFormula("B");
        Material dustC = Material.builder(3, new ResourceLocation("test", "dc")).dust().build().setFormula("C");
        Material alloy = Material.builder(4, new ResourceLocation("test", "alloy"))
                .ingot().components(metalA, 1, metalB, 2).build();
        Material compound = Material.builder(5, new ResourceLocation("test", "compound"))
                .dust().components(metalA, 1, dustC, 1).build();
        assertTrue(alloy.hasFlag(MaterialFlags.DECOMPOSITION_BY_CENTRIFUGING));
        assertTrue(compound.hasFlag(MaterialFlags.DECOMPOSITION_BY_ELECTROLYZING));
        alloy.setComponents(new MaterialStack(dustC, 3));
        assertEquals("C₃", alloy.getChemicalFormula());
    }
}
