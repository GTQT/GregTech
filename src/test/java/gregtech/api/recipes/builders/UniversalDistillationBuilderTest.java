package gregtech.api.recipes.builders;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.metatileentity.multiblock.CleanroomType;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.properties.impl.CleanroomProperty;
import gregtech.common.ConfigHolder;
import gregtech.common.items.MetaItems;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UniversalDistillationBuilderTest {

    private static IModuleManager prevModules;
    private static MetaItem<?>.MetaValueItem prevCircuit;
    private static boolean prevCleanroom;
    private static Fluid fIn;
    private static Fluid fOut1;
    private static Fluid fOut2;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevCircuit = MetaItems.INTEGRATED_CIRCUIT;
        StandardMetaItem meta = new StandardMetaItem();
        MetaItems.INTEGRATED_CIRCUIT = meta.addItem(1, "s3_ud_circuit");
        prevCleanroom = ConfigHolder.machines.enableCleanroom;
        fIn = RecipeUnitTestFixtures.testFluid("s3_ud_in");
        fOut1 = RecipeUnitTestFixtures.testFluid("s3_ud_out1");
        fOut2 = RecipeUnitTestFixtures.testFluid("s3_ud_out2");
    }

    @AfterEach
    void restoreConfig() {
        ConfigHolder.machines.enableCleanroom = prevCleanroom;
    }

    @AfterAll
    static void restore() {
        MetaItems.INTEGRATED_CIRCUIT = prevCircuit;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void ratioAndDivisibilityHelpersMatchBoundaries() {
        assertTrue(UniversalDistillationRecipeBuilder.isFluidStackDivisibleForDistillery(new FluidStack(fIn, 50), 2));
        assertFalse(UniversalDistillationRecipeBuilder.isFluidStackDivisibleForDistillery(new FluidStack(fIn, 49), 2));
        assertFalse(UniversalDistillationRecipeBuilder.isFluidStackDivisibleForDistillery(new FluidStack(fIn, 48), 2));

        assertEquals(50, UniversalDistillationRecipeBuilder.getRatioForDistillery(
                new FluidStack(fIn, 2000), new FluidStack(fOut1, 1500), new ItemStack(Items.COAL, 50)));
        assertEquals(25, UniversalDistillationRecipeBuilder.getRatioForDistillery(
                new FluidStack(fIn, 1000), new FluidStack(fOut1, 625), null));
        assertEquals(10, UniversalDistillationRecipeBuilder.getRatioForDistillery(
                new FluidStack(fIn, 500), new FluidStack(fOut1, 250), null));
        assertEquals(5, UniversalDistillationRecipeBuilder.getRatioForDistillery(
                new FluidStack(fIn, 250), new FluidStack(fOut1, 125), null));
        assertEquals(2, UniversalDistillationRecipeBuilder.getRatioForDistillery(
                new FluidStack(fIn, 100), new FluidStack(fOut1, 50), new ItemStack(Items.COAL, 2)));
        assertEquals(1, UniversalDistillationRecipeBuilder.getRatioForDistillery(
                new FluidStack(fIn, 100), new FluidStack(fOut1, 50), new ItemStack(Items.COAL, 3)));
    }

    @Test
    void disableDistilleryCopyAndEmptyFluidOrItemInputSkipDistillery() {
        RecipeMap<UniversalDistillationRecipeBuilder> dtMap = new RecipeMap<>(
                "s3_ud_dt_skip", new UniversalDistillationRecipeBuilder(), r -> null, 2, 2, 2, 4);
        RecipeMap<SimpleRecipeBuilder> distMap = new RecipeMap<>(
                "s3_ud_dist_skip", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);

        UniversalDistillationRecipeBuilder disabled = dtMap.recipeBuilder()
                .fluidInputs(new FluidStack(fIn, 1000)).fluidOutputs(new FluidStack(fOut1, 500))
                .duration(100).EUt(64).disableDistilleryRecipes().copy();
        disabled.buildAndRegister(distMap);
        assertTrue(distMap.getRecipeList().isEmpty());
        assertEquals(1, dtMap.getRecipeList().size());

        dtMap.recipeBuilder().fluidOutputs(new FluidStack(fOut1, 500)).duration(100).EUt(64).buildAndRegister(distMap);
        assertTrue(distMap.getRecipeList().isEmpty());

        dtMap.recipeBuilder().inputs(new ItemStack(Items.STICK)).fluidInputs(new FluidStack(fIn, 1000))
                .fluidOutputs(new FluidStack(fOut1, 500)).duration(100).EUt(64).buildAndRegister(distMap);
        assertTrue(distMap.getRecipeList().isEmpty());
    }

    @Test
    void dividedBranchPropagatesCleanroomAndScalesOutputs() {
        ConfigHolder.machines.enableCleanroom = true;
        RecipeMap<UniversalDistillationRecipeBuilder> dtMap = new RecipeMap<>(
                "s3_ud_dt_div", new UniversalDistillationRecipeBuilder(), r -> null, 2, 2, 2, 4);
        RecipeMap<SimpleRecipeBuilder> distMap = new RecipeMap<>(
                "s3_ud_dist_div", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);

        dtMap.recipeBuilder()
                .fluidInputs(new FluidStack(fIn, 1000))
                .fluidOutputs(new FluidStack(fOut1, 500))
                .outputs(new ItemStack(Items.COAL, 10))
                .cleanroom(CleanroomType.CLEANROOM)
                .duration(100).EUt(80)
                .buildAndRegister(distMap);

        assertEquals(1, distMap.getRecipeList().size());
        Recipe d = distMap.getRecipeList().iterator().next();
        assertEquals(CleanroomType.CLEANROOM, d.getProperty(CleanroomProperty.getInstance(), null));
        assertEquals(100, d.getFluidInputs().get(0).getAmount());
        assertEquals(50, d.getFluidOutputs().get(0).amount);
        assertEquals(1, d.getOutputs().get(0).getCount());
        assertEquals(20L, d.getEUt());
    }

    @Test
    void undividedBranchSkipsZeroDividedChanceAndKeepsCleanroom() {
        ConfigHolder.machines.enableCleanroom = true;
        RecipeMap<UniversalDistillationRecipeBuilder> dtMap = new RecipeMap<>(
                "s3_ud_dt_undiv", new UniversalDistillationRecipeBuilder(), r -> null, 2, 2, 2, 4);
        RecipeMap<SimpleRecipeBuilder> distMap = new RecipeMap<>(
                "s3_ud_dist_undiv", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);

        dtMap.recipeBuilder()
                .fluidInputs(new FluidStack(fIn, 40))
                .fluidOutputs(new FluidStack(fOut1, 20), new FluidStack(fOut2, 20))
                .chancedOutput(new ItemStack(Items.COAL), 1, 0)
                .cleanroom(CleanroomType.STERILE_CLEANROOM)
                .duration(80).EUt(40)
                .buildAndRegister(distMap);

        assertEquals(2, distMap.getRecipeList().size());
        for (Recipe r : distMap.getRecipeList()) {
            assertEquals(CleanroomType.STERILE_CLEANROOM, r.getProperty(CleanroomProperty.getInstance(), null));
            assertTrue(r.getChancedOutputs().getChancedEntries().isEmpty());
        }
        assertEquals(1, new UniversalDistillationRecipeBuilder(
                dtMap.getRecipeList().iterator().next(), dtMap).getFluidInputs().size());
    }

    @Test
    void dividedAndUndividedChancedOutputsRespectZeroThreshold() {
        RecipeMap<UniversalDistillationRecipeBuilder> dtMap = new RecipeMap<>(
                "s3_ud_dt_chance", new UniversalDistillationRecipeBuilder(), r -> null, 2, 2, 2, 4);
        RecipeMap<SimpleRecipeBuilder> distMap = new RecipeMap<>(
                "s3_ud_dist_chance", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);

        dtMap.recipeBuilder()
                .fluidInputs(new FluidStack(fIn, 1000))
                .fluidOutputs(new FluidStack(fOut1, 500), new FluidStack(fOut2, 500))
                .chancedOutput(new ItemStack(Items.COAL), 4000, 100)
                .duration(100).EUt(1).buildAndRegister(distMap);
        assertEquals(2, distMap.getRecipeList().size());
        for (Recipe r : distMap.getRecipeList()) {
            assertEquals(2000, r.getChancedOutputs().getChancedEntries().get(0).getChance());
            assertEquals(1L, r.getEUt());
        }

        RecipeMap<SimpleRecipeBuilder> distUndiv = new RecipeMap<>(
                "s3_ud_dist_chance2", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        dtMap.recipeBuilder()
                .fluidInputs(new FluidStack(fIn, 40)).fluidOutputs(new FluidStack(fOut1, 20))
                .chancedOutput(new ItemStack(Items.APPLE), 500, 50)
                .duration(80).EUt(40).buildAndRegister(distUndiv);
        assertEquals(500, distUndiv.getRecipeList().iterator().next()
                .getChancedOutputs().getChancedEntries().get(0).getChance());
    }
}
