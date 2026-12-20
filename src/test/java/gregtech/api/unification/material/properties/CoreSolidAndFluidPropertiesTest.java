package gregtech.api.unification.material.properties;

import gregtech.api.GregTechAPI;
import gregtech.api.fluids.FluidBuilder;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.registry.IMaterialRegistryManager;
import gregtech.api.unification.material.registry.MaterialRegistry;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoreSolidAndFluidPropertiesTest {

    private static IModuleManager prevModules;
    private static IMaterialRegistryManager prevMaterials;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevMaterials = GregTechAPI.materialManager;
        IMaterialRegistryManager mgr = Mockito.mock(IMaterialRegistryManager.class);
        MaterialRegistry reg = Mockito.mock(MaterialRegistry.class);
        Mockito.when(mgr.canModifyMaterials()).thenReturn(true);
        Mockito.when(mgr.getRegistry(Mockito.anyString())).thenReturn(reg);
        GregTechAPI.materialManager = mgr;
    }

    @AfterAll
    static void cleanup() {
        GregTechAPI.materialManager = prevMaterials;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void dustPropertyAllowsZeroHarvestLevelAndRejectsNegatives() {
        DustProperty dust = new DustProperty();
        assertEquals(2, dust.getHarvestLevel());
        assertEquals(0, dust.getBurnTime());
        dust.setHarvestLevel(0).setBurnTime(0);
        assertEquals(0, dust.getHarvestLevel());
        assertEquals(0, dust.getBurnTime());
        dust.setHarvestLevel(3).setBurnTime(1600);
        assertEquals(3, dust.getHarvestLevel());
        assertEquals(1600, dust.getBurnTime());
        assertThrows(IllegalArgumentException.class, () -> dust.setHarvestLevel(-1));
        assertThrows(IllegalArgumentException.class, () -> dust.setBurnTime(-1));
        dust.verifyProperty(new MaterialProperties());
    }

    @Test
    void ingotPropertyDefaultsToSelfAndEnsuresExternalTargetsAreIngots() {
        Material self = Material.builder(1, new ResourceLocation("test", "ing_self")).build();
        Material eSmelt = Material.builder(2, new ResourceLocation("test", "ing_es")).build();
        Material eArc = Material.builder(3, new ResourceLocation("test", "ing_ea")).build();
        Material eMac = Material.builder(4, new ResourceLocation("test", "ing_em")).build();
        Material eMag = Material.builder(5, new ResourceLocation("test", "ing_eg")).build();
        IngotProperty prop = new IngotProperty();
        self.getProperties().setProperty(PropertyKey.INGOT, prop);
        self.getProperties().verify();
        assertTrue(prop.getSmeltingInto() == self && prop.getArcSmeltInto() == self && prop.getMacerateInto() == self);
        assertNull(prop.getMagneticMaterial());
        prop.setSmeltingInto(eSmelt).setArcSmeltingInto(eArc).setMacerateInto(eMac).setMagneticMaterial(eMag);
        prop.verifyProperty(self.getProperties());
        assertTrue(eSmelt.hasProperty(PropertyKey.INGOT) && eArc.hasProperty(PropertyKey.INGOT)
                && eMac.hasProperty(PropertyKey.INGOT) && eMag.hasProperty(PropertyKey.INGOT));
        assertSame(eMag, prop.getMagneticMaterial());
        Material conflict = Material.builder(6, new ResourceLocation("test", "ing_gem")).build();
        conflict.getProperties().setProperty(PropertyKey.GEM, new GemProperty());
        assertThrows(IllegalStateException.class, () -> new IngotProperty().verifyProperty(conflict.getProperties()));
    }

    @Test
    void polymerPropertyAddsDustIngotAndExpectedFlags() {
        Material poly = Material.builder(1, new ResourceLocation("test", "poly_mat")).polymer().build();
        assertTrue(poly.hasProperty(PropertyKey.DUST));
        assertTrue(poly.hasProperty(PropertyKey.INGOT));
        assertTrue(poly.hasFlag(MaterialFlags.FLAMMABLE));
        assertTrue(poly.hasFlag(MaterialFlags.NO_SMASHING));
        assertTrue(poly.hasFlag(MaterialFlags.DISABLE_DECOMPOSITION));
        Material conflict = Material.builder(2, new ResourceLocation("test", "gem_ing_c")).build();
        conflict.getProperties().setProperty(PropertyKey.INGOT, new IngotProperty());
        assertThrows(IllegalStateException.class, () -> new GemProperty().verifyProperty(conflict.getProperties()));
    }

    @Test
    void woodPropertyAddsFlammableAndIgnoresUnsupportedFluidPipePrefixes() {
        Material plainWood = Material.builder(1, new ResourceLocation("test", "wood_plain")).wood().build();
        assertTrue(plainWood.hasFlag(MaterialFlags.FLAMMABLE));
        assertFalse(OrePrefix.pipeTinyFluid.isIgnored(plainWood));

        Material pipeWood = Material.builder(2, new ResourceLocation("test", "wood_pipe"))
                .wood().fluidPipeProperties(300, 10, false).build();
        try {
            assertTrue(OrePrefix.pipeTinyFluid.isIgnored(pipeWood));
            assertTrue(OrePrefix.pipeHugeFluid.isIgnored(pipeWood));
            assertTrue(OrePrefix.pipeQuadrupleFluid.isIgnored(pipeWood));
            assertTrue(OrePrefix.pipeNonupleFluid.isIgnored(pipeWood));
        } finally {
            OrePrefix.pipeTinyFluid.removeIgnored(pipeWood);
            OrePrefix.pipeHugeFluid.removeIgnored(pipeWood);
            OrePrefix.pipeQuadrupleFluid.removeIgnored(pipeWood);
            OrePrefix.pipeNonupleFluid.removeIgnored(pipeWood);
        }
    }

    @Test
    void fluidPropertyTracksPrimaryKeyQueuedBuilderAndSolidification() {
        FluidProperty empty = new FluidProperty();
        assertThrows(IllegalStateException.class, () -> empty.verifyProperty(new MaterialProperties()));

        FluidBuilder fb = new FluidBuilder();
        FluidProperty prop = new FluidProperty(FluidStorageKeys.GAS, fb);
        Fluid liq = RecipeUnitTestFixtures.testFluid("ut_fp_liq");
        Fluid custom = RecipeUnitTestFixtures.testFluid("ut_fp_custom");
        assertSame(FluidStorageKeys.GAS, prop.getPrimaryKey());
        assertSame(fb, prop.getQueuedBuilder(FluidStorageKeys.GAS));
        prop.store(FluidStorageKeys.LIQUID, liq);
        assertSame(FluidStorageKeys.GAS, prop.getPrimaryKey());
        assertSame(liq, prop.solidifiesFrom());
        assertSame(liq, prop.solidifiesFrom(144).getFluid());
        prop.setSolidifyingFluid(custom).setPrimaryKey(FluidStorageKeys.LIQUID);
        assertSame(custom, prop.solidifiesFrom());
        assertSame(FluidStorageKeys.LIQUID, prop.getPrimaryKey());
        prop.verifyProperty(new MaterialProperties());
        FluidProperty storedOnly = new FluidProperty();
        storedOnly.store(FluidStorageKeys.LIQUID, liq);
        Material fpMat = Material.builder(7, new ResourceLocation("test", "fp_stored")).build();
        storedOnly.registerFluids(fpMat);
        assertThrows(IllegalStateException.class, () -> storedOnly.registerFluids(fpMat));
    }
}
