package gregtech.api.recipes.builders;

import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.api.recipes.properties.impl.FusionEUToStartProperty;
import gregtech.api.recipes.properties.impl.HeatProperty;
import gregtech.api.recipes.properties.impl.TemperatureProperty;
import gregtech.api.util.EnumValidationResult;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlastAndFusionAndHeatBuilderTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void blastRecipeBuilderValidatesTemperatureAppliesCTAndCopies() {
        boolean prevClean = ConfigHolder.machines.enableCleanroom;
        ConfigHolder.machines.enableCleanroom = true;
        try {
            RecipeMap<BlastRecipeBuilder> map = new RecipeMap<>(
                    "s3_bld_blast", new BlastRecipeBuilder(), r -> null, 2, 2, 2, 2);
            BlastRecipeBuilder b = map.recipeBuilder().duration(20).EUt(120).blastFurnaceTemp(1800);
            assertEquals(1800, b.getBlastFurnaceTemp());
            assertTrue(b.toString().contains("1800"));
            BlastRecipeBuilder ct = map.recipeBuilder().duration(20).EUt(120);
            assertTrue(ct.applyPropertyCT(TemperatureProperty.KEY, 2500L));
            assertTrue(ct.applyPropertyCT(CleanroomProperty.KEY, CleanroomType.CLEANROOM));
            assertFalse(ct.applyPropertyCT("unknown_key", 1));
            assertEquals(EnumValidationResult.VALID, ct.build().getType());
            assertEquals(2500, ct.copy().getBlastFurnaceTemp());
            assertEquals(2500, new BlastRecipeBuilder(ct.build().getResult(), map).getBlastFurnaceTemp());
            assertEquals(EnumValidationResult.VALID,
                    map.recipeBuilder().duration(20).EUt(120).blastFurnaceTemp(1).build().getType());
            assertEquals(EnumValidationResult.INVALID,
                    map.recipeBuilder().duration(20).EUt(120).blastFurnaceTemp(0).build().getType());
            assertEquals(EnumValidationResult.INVALID,
                    map.recipeBuilder().duration(20).EUt(120).blastFurnaceTemp(-10).build().getType());
        } finally {
            ConfigHolder.machines.enableCleanroom = prevClean;
        }
    }

    @Test
    void fusionRecipeBuilderValidatesEUToStartAppliesCTAndCopies() {
        boolean prevClean = ConfigHolder.machines.enableCleanroom;
        ConfigHolder.machines.enableCleanroom = true;
        try {
            RecipeMap<FusionRecipeBuilder> map = new RecipeMap<>(
                    "s3_bld_fusion", new FusionRecipeBuilder(), r -> null, 2, 2, 2, 2);
            FusionRecipeBuilder b = map.recipeBuilder().duration(20).EUt(32768).EUToStart(160_000_000L);
            assertEquals(160_000_000L, b.getEUToStart());
            assertTrue(b.toString().contains("160000000"));
            FusionRecipeBuilder ct = map.recipeBuilder().duration(20).EUt(32768);
            assertTrue(ct.applyPropertyCT(FusionEUToStartProperty.KEY, 320_000_000L));
            assertTrue(ct.applyPropertyCT(CleanroomProperty.KEY, CleanroomType.CLEANROOM));
            assertFalse(ct.applyPropertyCT("unknown_key", 1L));
            assertEquals(EnumValidationResult.VALID, ct.build().getType());
            assertEquals(320_000_000L, ct.copy().getEUToStart());
            assertEquals(320_000_000L, new FusionRecipeBuilder(ct.build().getResult(), map).getEUToStart());
            assertEquals(EnumValidationResult.VALID,
                    map.recipeBuilder().duration(20).EUt(32768).EUToStart(1L).build().getType());
            assertEquals(EnumValidationResult.INVALID,
                    map.recipeBuilder().duration(20).EUt(32768).EUToStart(0L).build().getType());
            assertEquals(EnumValidationResult.INVALID,
                    map.recipeBuilder().duration(20).EUt(32768).EUToStart(-5L).build().getType());
        } finally {
            ConfigHolder.machines.enableCleanroom = prevClean;
        }
    }

    @Test
    void heatRecipeBuilderClampsHeatAndTemperatureAndForcesEUtOne() {
        boolean prevClean = ConfigHolder.machines.enableCleanroom;
        ConfigHolder.machines.enableCleanroom = true;
        try {
            RecipeMap<HeatRecipeBuilder> map = new RecipeMap<>(
                    "s3_bld_heat", new HeatRecipeBuilder(), r -> null, 2, 2, 2, 2);
            Recipe clampedRecipe = map.recipeBuilder().duration(20).EUt(200).Heat(-50).Temperature(100).build().getResult();
            assertEquals(1L, clampedRecipe.getEUt());
            assertEquals(0, clampedRecipe.getProperty(HeatProperty.getInstance(), -1));
            assertEquals(473, clampedRecipe.getProperty(TemperatureProperty.getInstance(), -1));
            HeatRecipeBuilder ct = map.recipeBuilder().duration(20);
            assertTrue(ct.applyPropertyCT(HeatProperty.KEY, 750));
            assertTrue(ct.applyPropertyCT(TemperatureProperty.KEY, 900));
            assertTrue(ct.applyPropertyCT(CleanroomProperty.KEY, CleanroomType.CLEANROOM));
            assertFalse(ct.applyPropertyCT("unknown_key", 10));
            HeatRecipeBuilder copy = ct.copy();
            assertNotSame(ct, copy);
            Recipe fromCopy = copy.build().getResult();
            assertEquals(750, fromCopy.getProperty(HeatProperty.getInstance(), -1));
            assertEquals(900, fromCopy.getProperty(TemperatureProperty.getInstance(), -1));
            assertEquals(750, new HeatRecipeBuilder(fromCopy, map).build().getResult()
                    .getProperty(HeatProperty.getInstance(), -1));
        } finally {
            ConfigHolder.machines.enableCleanroom = prevClean;
        }
    }
}
