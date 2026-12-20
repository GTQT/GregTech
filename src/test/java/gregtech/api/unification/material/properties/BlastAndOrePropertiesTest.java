package gregtech.api.unification.material.properties;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidBuilder;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.alloyblast.AlloyBlastRecipeProducer;
import gregtech.api.recipes.alloyblast.CustomAlloyBlastRecipeProducer;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlastAndOrePropertiesTest {

    private static IModuleManager prevModules;
    private static IMaterialRegistryManager prevMaterials;
    private static IMaterialRegistryManager mockManager;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevMaterials = GregTechAPI.materialManager;
        mockManager = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry reg = Mockito.mock(MaterialRegistry.class);
        Mockito.when(mockManager.canModifyMaterials()).thenReturn(true);
        Mockito.when(mockManager.getRegistry(Mockito.anyString())).thenReturn(reg);
        GregTechAPI.materialManager = mockManager;
    }

    @AfterAll
    static void cleanup() {
        GregTechAPI.materialManager = prevMaterials;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void blastPropertyCoversConstructorsBuilderSettersAndGasTierValidation() {
        BlastProperty def = new BlastProperty();
        assertEquals(0, def.getBlastTemperature());
        assertThrows(IllegalArgumentException.class, () -> def.setBlastTemperature(0));
        def.setBlastTemperature(1800).setGasTier(BlastProperty.GasTier.HIGH)
                .setDurationOverride(200).setEutOverride(480)
                .setVacuumDurationOverride(100).setVacuumEutOverride(120);
        assertEquals(1800, def.getBlastTemperature());
        assertEquals(BlastProperty.GasTier.HIGH, def.getGasTier());
        assertEquals(200, def.getDurationOverride());
        assertEquals(480, def.getEUtOverride());
        assertEquals(100, def.getVacuumDurationOverride());
        assertEquals(120, def.getVacuumEUtOverride());
        BlastProperty built = new BlastProperty.Builder().temp(1200).temp(1400, BlastProperty.GasTier.MID)
                .blastStats(64).blastStats(120, 80).vacuumStats(30).vacuumStats(40, 50).build();
        assertEquals(1400, built.getBlastTemperature());
        assertEquals(40, built.getVacuumEUtOverride());
        assertNull(BlastProperty.validateGasTier(null));
        for (BlastProperty.GasTier tier : BlastProperty.GasTier.VALUES) {
            assertSame(tier, BlastProperty.validateGasTier(tier.name().toLowerCase()));
        }
        assertThrows(IllegalArgumentException.class, () -> BlastProperty.validateGasTier("INVALID"));
    }

    @Test
    void alloyBlastPropertySyncsTemperatureAndMoltenRules() {
        Material m = Material.builder(1, new ResourceLocation("test", "ab_mat"))
                .ingot().blast(2000).build();
        AlloyBlastProperty ab = new AlloyBlastProperty(100);
        m.getProperties().setProperty(PropertyKey.ALLOY_BLAST, ab);
        ab.verifyProperty(m.getProperties());
        assertEquals(2000, ab.getTemperature());
        assertTrue(m.hasProperty(PropertyKey.FLUID));
        assertThrows(IllegalArgumentException.class, () -> ab.setTemperature(0));
        ab.setTemperature(2200);
        assertEquals(2200, ab.getTemperature());
        ab.setRecipeProducer(AlloyBlastRecipeProducer.DEFAULT_PRODUCER);
        assertSame(AlloyBlastRecipeProducer.DEFAULT_PRODUCER, ab.getRecipeProducer());
        assertTrue(ab.shouldGenerateMolten(m));
        ab.setCanGenerateMolten(false);
        assertFalse(ab.shouldGenerateMolten(m));
        ab.setForceGenerateMolten(true);
        assertTrue(ab.shouldGenerateMolten(m));
        Material low = Material.builder(2, new ResourceLocation("test", "ab_low")).ingot().blast(1200).build();
        AlloyBlastProperty lowAb = new AlloyBlastProperty(1200);
        assertFalse(lowAb.shouldGenerateMolten(low));
    }

    @Test
    void alloyBlastPropertyAdditionFiltersIneligibleMaterialsAndSetsCustomProducers() {
        Material prevNb = Materials.NiobiumNitride;
        Material prevIn = Materials.IndiumTinBariumTitaniumCuprate;
        Material solid = Material.builder(1, new ResourceLocation("test", "ab_s")).ingot().build();
        Material fluid = Material.builder(2, new ResourceLocation("test", "ab_f")).liquid().build();
        Material ok = Material.builder(3, new ResourceLocation("test", "ab_ok")).ingot().liquid().blast(2000).components(solid, 1, fluid, 1).build();
        Material dis = Material.builder(4, new ResourceLocation("test", "ab_dis")).ingot().liquid().blast(2000).components(solid, 1, fluid, 1).flags(MaterialFlags.DISABLE_ALLOY_PROPERTY).build();
        Material f3 = Material.builder(5, new ResourceLocation("test", "ab_three_f")).ingot().liquid().blast(2000).components(fluid, 1, fluid, 1, fluid, 1).build();
        Material one = Material.builder(6, new ResourceLocation("test", "ab_one")).ingot().liquid().blast(2000).components(solid, 1).build();
        Material nb = Material.builder(7, new ResourceLocation("test", "ab_nb")).ingot().liquid().blast(2000).components(solid, 1, fluid, 1).build();
        Material in = Material.builder(8, new ResourceLocation("test", "ab_in")).ingot().liquid().blast(2000).components(solid, 1, fluid, 1).build();
        try {
            Materials.NiobiumNitride = nb;
            Materials.IndiumTinBariumTitaniumCuprate = in;
            Material noBlast = Material.builder(9, new ResourceLocation("test", "ab_nb_only")).ingot().liquid().components(solid, 1, fluid, 1).build();
            Material noFluid = Material.builder(10, new ResourceLocation("test", "ab_nf")).ingot().blast(2000).components(solid, 1, fluid, 1).build();
            Material twoSOneF = Material.builder(11, new ResourceLocation("test", "ab_ssf")).ingot().liquid().blast(2000).components(solid, 1, solid, 1, fluid, 1).build();
            Mockito.when(mockManager.getRegisteredMaterials()).thenReturn(Arrays.asList(solid, ok, dis, f3, one, nb, in, noBlast, noFluid, twoSOneF));
            AlloyBlastPropertyAddition.init();
            assertTrue(ok.hasProperty(PropertyKey.ALLOY_BLAST) && twoSOneF.hasProperty(PropertyKey.ALLOY_BLAST));
            assertFalse(dis.hasProperty(PropertyKey.ALLOY_BLAST) || f3.hasProperty(PropertyKey.ALLOY_BLAST) || one.hasProperty(PropertyKey.ALLOY_BLAST));
            assertFalse(noBlast.hasProperty(PropertyKey.ALLOY_BLAST) || noFluid.hasProperty(PropertyKey.ALLOY_BLAST));
            assertTrue(nb.getProperty(PropertyKey.ALLOY_BLAST).getRecipeProducer() instanceof CustomAlloyBlastRecipeProducer);
            assertTrue(in.getProperty(PropertyKey.ALLOY_BLAST).getRecipeProducer() instanceof CustomAlloyBlastRecipeProducer);
        } finally {
            Materials.NiobiumNitride = prevNb;
            Materials.IndiumTinBariumTitaniumCuprate = prevIn;
        }
    }

    @Test
    void mixPropertyCoversConstructorsBuilderSettersAndDustRequirement() {
        assertEquals(3, new MixProperty(3).getCircuit());
        assertEquals(16, new MixProperty(16, 40).getEUtOverride());
        MixProperty prop = new MixProperty.Builder().mixStats(2).mixStats(32, 60).mixStats(64, 80, 4).build();
        assertEquals(64, prop.getEUtOverride());
        assertEquals(80, prop.getDurationOverride());
        assertEquals(4, prop.getCircuit());
        prop.setEutOverride(10).setDurationOverride(20).setCircuit(5);
        assertEquals(10, prop.getEUtOverride());
        assertEquals(20, prop.getDurationOverride());
        assertEquals(5, prop.getCircuit());
        MaterialProperties mp = new MaterialProperties();
        prop.verifyProperty(mp);
        assertTrue(mp.hasProperty(PropertyKey.DUST));
    }

    @Test
    void orePropertyHandlesMultipliersByProductsClampingAndCrossVerification() {
        Material smelt = Material.builder(1, new ResourceLocation("test", "ore_sm")).build();
        Material direct = Material.builder(6, new ResourceLocation("test", "ore_dr")).build();
        Material wash = Material.builder(2, new ResourceLocation("test", "ore_wa")).fluid(FluidStorageKeys.LIQUID, new FluidBuilder()).build();
        Material sep = Material.builder(3, new ResourceLocation("test", "ore_se")).build();
        Material bp = Material.builder(4, new ResourceLocation("test", "ore_bp")).build();
        OreProperty ore = new OreProperty(2, 3, true);
        assertTrue(ore.isEmissive() && ore.getOreByProduct(0) == null && ore.getOreByProduct(0, smelt) == smelt);
        ore.addOreByProducts(smelt, wash).setOreMultiplier(4).setByProductMultiplier(5).setEmissive(false)
                .setDirectSmeltResult(direct).setWashedIn(wash, 250).setSeparatedInto(sep)
                .setOreByProducts(bp).addOreByProducts(smelt);
        assertTrue(ore.getOreMultiplier() == 4 && ore.getByProductMultiplier() == 5 && !ore.isEmissive());
        assertEquals(250, ore.getWashedIn().getRight());
        assertSame(direct, ore.getDirectSmeltResult());
        assertEquals(1, ore.getSeparatedInto().size());
        assertEquals(2, ore.getOreByProducts().size());
        assertTrue(ore.getOreByProduct(-1) == bp && ore.getOreByProduct(0, smelt) == bp && ore.getOreByProduct(99) == smelt);
        MaterialProperties mp = new MaterialProperties();
        ore.verifyProperty(mp);
        assertTrue(mp.hasProperty(PropertyKey.DUST) && direct.hasProperty(PropertyKey.DUST) && wash.hasProperty(PropertyKey.FLUID));
        assertTrue(smelt.hasProperty(PropertyKey.DUST) && sep.hasProperty(PropertyKey.DUST) && bp.hasProperty(PropertyKey.DUST));
        Material uninitWash = Material.builder(5, new ResourceLocation("test", "ore_uw")).build();
        assertThrows(IllegalStateException.class, () -> new OreProperty().setWashedIn(uninitWash).verifyProperty(new MaterialProperties()));
    }
}
