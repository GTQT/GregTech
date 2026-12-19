package gregtech.api.recipes.builders;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeBuilder;
import gregtech.api.recipes.RecipeMap;
import gregtech.common.items.MetaItems;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UniversalDistillationEdgeTest {

    private static IModuleManager prevModules;
    private static MetaItem<?>.MetaValueItem prevCircuit;
    private static Fluid fIn;
    private static Fluid fOut1;
    private static Fluid fOut2;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevCircuit = MetaItems.INTEGRATED_CIRCUIT;
        MetaItems.INTEGRATED_CIRCUIT = new StandardMetaItem().addItem(1, "s1_ud_edge_circuit");
        fIn = RecipeUnitTestFixtures.testFluid("s1_ud_edge_in");
        fOut1 = RecipeUnitTestFixtures.testFluid("s1_ud_edge_out1");
        fOut2 = RecipeUnitTestFixtures.testFluid("s1_ud_edge_out2");
    }

    @AfterAll
    static void restore() {
        MetaItems.INTEGRATED_CIRCUIT = prevCircuit;
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void dividedBranchHandlesEmptyOutputsAndZeroDividedChance() {
        RecipeMap<UniversalDistillationRecipeBuilder> dtMap = new RecipeMap<>(
                "s1_ud_edge_dt", new UniversalDistillationRecipeBuilder(), r -> null, 2, 2, 2, 4);
        RecipeMap<SimpleRecipeBuilder> distPlain = new RecipeMap<>(
                "s1_ud_edge_dist1", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        dtMap.recipeBuilder()
                .fluidInputs(new FluidStack(fIn, 1000)).fluidOutputs(new FluidStack(fOut1, 500))
                .duration(100).EUt(80).buildAndRegister(distPlain);
        assertEquals(1, distPlain.getRecipeList().size());

        RecipeMap<SimpleRecipeBuilder> distZeroChance = new RecipeMap<>(
                "s1_ud_edge_dist2", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        dtMap.recipeBuilder()
                .fluidInputs(new FluidStack(fIn, 1000))
                .fluidOutputs(new FluidStack(fOut1, 500), new FluidStack(fOut2, 500))
                .chancedOutput(new ItemStack(Items.COAL), 1, 0)
                .duration(100).EUt(80).buildAndRegister(distZeroChance);
        assertEquals(2, distZeroChance.getRecipeList().size());
        for (Recipe r : distZeroChance.getRecipeList()) {
            assertTrue(r.getChancedOutputs().getChancedEntries().isEmpty());
        }
    }

    @Test
    void nonSubclassCopyConstructorLeavesDefaultDistilleryFlag() {
        RecipeMap<UniversalDistillationRecipeBuilder> dtMap = new RecipeMap<>(
                "s1_ud_edge_dt_copy", new UniversalDistillationRecipeBuilder(), r -> null, 2, 2, 2, 4);
        RecipeMap<SimpleRecipeBuilder> distMap = new RecipeMap<>(
                "s1_ud_edge_dist_copy", new SimpleRecipeBuilder(), r -> null, 2, 2, 2, 2);
        RecipeBuilder<UniversalDistillationRecipeBuilder> plain =
                new RecipeBuilder<UniversalDistillationRecipeBuilder>() {};
        plain.setRecipeMap(dtMap);
        plain.category(dtMap.getPrimaryRecipeCategory());
        plain.fluidInputs(new FluidStack(fIn, 100));
        plain.fluidOutputs(new FluidStack(fOut1, 50));
        plain.duration(20);
        plain.EUt(16);
        new UniversalDistillationRecipeBuilder(plain).buildAndRegister(distMap);
        assertEquals(1, distMap.getRecipeList().size());
    }
}
