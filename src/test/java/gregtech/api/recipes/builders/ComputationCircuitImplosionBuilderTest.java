package gregtech.api.recipes.builders;

import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.api.recipes.properties.impl.ComputationProperty;
import gregtech.api.recipes.properties.impl.ImplosionExplosiveProperty;
import gregtech.api.recipes.properties.impl.TotalComputationProperty;
import gregtech.api.util.EnumValidationResult;
import gregtech.common.ConfigHolder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComputationCircuitImplosionBuilderTest {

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
    void computationRecipeBuilderHandlesValidNegativeAndCTProperties() {
        boolean prevClean = ConfigHolder.machines.enableCleanroom;
        ConfigHolder.machines.enableCleanroom = true;
        try {
            RecipeMap<ComputationRecipeBuilder> map = new RecipeMap<>(
                    "s3_bld_comp", new ComputationRecipeBuilder(), r -> null, 2, 2, 2, 2);
            ComputationRecipeBuilder b = map.recipeBuilder().EUt(480);
            assertTrue(b.applyPropertyCT(ComputationProperty.KEY, 16));
            assertTrue(b.applyPropertyCT(TotalComputationProperty.KEY, 640));
            assertTrue(b.applyPropertyCT(CleanroomProperty.KEY, CleanroomType.CLEANROOM));
            assertFalse(b.applyPropertyCT("unknown_key", 1));
            assertEquals(640, b.getDuration());
            Recipe built = b.copy().build().getResult();
            assertEquals(16, built.getProperty(ComputationProperty.getInstance(), -1));
            assertEquals(640, built.getProperty(TotalComputationProperty.getInstance(), -1));
            assertEquals(16, new ComputationRecipeBuilder(built, map).build().getResult()
                    .getProperty(ComputationProperty.getInstance(), -1));
            assertEquals(EnumValidationResult.VALID, map.recipeBuilder().duration(10).EUt(480).CWUt(0).build().getType());
            assertEquals(EnumValidationResult.VALID, map.recipeBuilder().EUt(480).totalCWU(0).build().getType());
            assertEquals(EnumValidationResult.INVALID, map.recipeBuilder().duration(10).EUt(480).CWUt(-1).build().getType());
            assertEquals(EnumValidationResult.INVALID, map.recipeBuilder().EUt(480).totalCWU(-1).build().getType());
        } finally {
            ConfigHolder.machines.enableCleanroom = prevClean;
        }
    }

    @Test
    void circuitAssemblerBuilderPreservesSolderMultiplierAndPreventsIntOverflow() {
        RecipeMap<CircuitAssemblerRecipeBuilder> map = new RecipeMap<>(
                "s3_bld_circ", new CircuitAssemblerRecipeBuilder(), r -> null, 2, 2, 2, 2);
        CircuitAssemblerRecipeBuilder b = map.recipeBuilder().duration(10).EUt(30).solderMultiplier(2);
        CircuitAssemblerRecipeBuilder copy = b.copy();
        assertNotSame(b, copy);
        assertEquals(2, copy.getSolderMultiplier());
        assertEquals(EnumValidationResult.VALID,
                map.recipeBuilder().duration(10).EUt(30).solderMultiplier(1).build().getType());
        assertEquals(EnumValidationResult.VALID,
                map.recipeBuilder().duration(10).EUt(30).solderMultiplier(444).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                map.recipeBuilder().duration(10).EUt(30).solderMultiplier(0).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                map.recipeBuilder().duration(10).EUt(30).solderMultiplier(445).build().getType());
        assertEquals(EnumValidationResult.INVALID,
                map.recipeBuilder().duration(10).EUt(30).solderMultiplier(29_826_162).build().getType());
        assertEquals(1, new CircuitAssemblerRecipeBuilder(b.build().getResult(), map).getSolderMultiplier());
        RecipeBuilder<CircuitAssemblerRecipeBuilder> plain = new RecipeBuilder<CircuitAssemblerRecipeBuilder>() {};
        assertEquals(1, new CircuitAssemblerRecipeBuilder(plain).getSolderMultiplier());
    }

    @Test
    void implosionRecipeBuilderValidatesExplosivesAndWrapsNumberPropertyAsTnt() {
        boolean prevClean = ConfigHolder.machines.enableCleanroom;
        ConfigHolder.machines.enableCleanroom = true;
        try {
            RecipeMap<ImplosionRecipeBuilder> map = new RecipeMap<>(
                    "s3_bld_impl", new ImplosionRecipeBuilder(), r -> null, 2, 2, 2, 2);
            ImplosionRecipeBuilder valid = map.recipeBuilder().duration(20).EUt(30).explosives(4);
            assertEquals(4, valid.getExplosives().getCount());
            assertTrue(valid.toString().contains("explosives"));
            assertEquals(4, valid.copy().getExplosives().getCount());
            assertEquals(4, new ImplosionRecipeBuilder(valid.build().getResult(), map).getExplosives().getCount());
            ImplosionRecipeBuilder ctNum = map.recipeBuilder().duration(20).EUt(30);
            assertTrue(ctNum.applyPropertyCT(ImplosionExplosiveProperty.KEY, 3));
            assertTrue(ctNum.applyPropertyCT(CleanroomProperty.KEY, CleanroomType.CLEANROOM));
            assertEquals(Blocks.TNT, Block.getBlockFromItem(ctNum.getExplosives().getItem()));
            assertEquals(3, ctNum.getExplosives().getCount());
            assertFalse(ctNum.applyPropertyCT(ImplosionExplosiveProperty.KEY, "invalid"));
            assertFalse(ctNum.applyPropertyCT("other", 1));
            assertEquals(EnumValidationResult.VALID, map.recipeBuilder().duration(20).EUt(30).explosives(1).build().getType());
            assertEquals(EnumValidationResult.VALID, map.recipeBuilder().duration(20).EUt(30).explosives(64).build().getType());
            assertEquals(EnumValidationResult.INVALID, map.recipeBuilder().duration(20).EUt(30).explosives(ItemStack.EMPTY).build().getType());
            assertEquals(EnumValidationResult.INVALID, map.recipeBuilder().duration(20).EUt(30).explosives(65).build().getType());
        } finally {
            ConfigHolder.machines.enableCleanroom = prevClean;
        }
    }

    @Test
    void implosionRecipeBuilderAcceptsItemStackAndRejectsDuplicatePropertyCT() {
        RecipeMap<ImplosionRecipeBuilder> map = new RecipeMap<>(
                "s3_bld_impl_dup", new ImplosionRecipeBuilder(), r -> null, 2, 2, 2, 2);
        ImplosionRecipeBuilder ctStack = map.recipeBuilder().duration(20).EUt(30);
        assertTrue(ctStack.applyPropertyCT(ImplosionExplosiveProperty.KEY, new ItemStack(Blocks.TNT, 2)));
        assertEquals(2, ctStack.getExplosives().getCount());
        assertFalse(ctStack.applyPropertyCT(ImplosionExplosiveProperty.KEY, new ItemStack(Blocks.TNT, 3)));
        assertFalse(ctStack.applyPropertyCT(ImplosionExplosiveProperty.KEY, 3));
        assertTrue(Items.AIR != ctStack.getExplosives().getItem());
    }
}
