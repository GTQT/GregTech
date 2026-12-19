package gregtech.api.recipes.map;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.dynamic.DynamicRecipe;
import gregtech.api.recipes.dynamic.DynamicRecipeMap;
import gregtech.api.recipes.dynamic.DynamicRecipeMap.Selection;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapNbtAndPseudoGapTest {

    private static IModuleManager prevModules;
    private static Fluid fA;
    private static Fluid fB;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fA = RecipeUnitTestFixtures.testFluid("s1_mnbt_fa");
        fB = RecipeUnitTestFixtures.testFluid("s1_mnbt_fb");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void fluidNbtMapIngredientCoversNullMatcherCrossClassAndMismatch() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("t", 1);
        GTRecipeInput noMatcherFluid = new GTRecipeFluidInput(fA, 100);
        MapFluidNBTIngredient fNo = new MapFluidNBTIngredient(noMatcherFluid);
        MapFluidNBTIngredient fRule = new MapFluidNBTIngredient(new GTRecipeFluidInput(fA, 100)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1)));
        MapFluidNBTIngredient fLook = new MapFluidNBTIngredient(new FluidStack(fA, 100, tag));
        assertNotEquals(fNo, fRule);
        assertEquals(fRule, fRule);
        assertFalse(fRule.equals("x"));
        assertFalse(fRule.matchesLookup(new MapFluidNBTIngredient(new FluidStack(fB, 100, tag))));
        assertFalse(fLook.matchesLookup(fRule));
        assertNotEquals(fNo.hashCode(), fLook.hashCode());
    }

    @Test
    void itemAndOreDictNbtMapIngredientsCoverNullMatcherAndMismatch() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("t", 1);
        MapItemStackNBTIngredient iLook1 = new MapItemStackNBTIngredient(new ItemStack(Items.STICK), 0, tag);
        MapItemStackNBTIngredient iLook2 = new MapItemStackNBTIngredient(new ItemStack(Items.STICK), 0, null);
        GTRecipeInput itemIn = new GTRecipeItemInput(new ItemStack(Items.STICK))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        MapItemStackNBTIngredient iRule = new MapItemStackNBTIngredient(new ItemStack(Items.STICK), itemIn);
        assertEquals(iRule, iRule);
        assertEquals(iLook1, new MapItemStackNBTIngredient(new ItemStack(Items.STICK), 0, tag));
        assertNotEquals(iLook1, iLook2);
        assertNotEquals(iLook1, new MapItemStackNBTIngredient(new ItemStack(Items.COAL), 0, tag));
        assertFalse(iRule.sameSpecialBucket(new MapItemStackNBTIngredient(new ItemStack(Items.COAL), itemIn)));
        assertFalse(iRule.equals("x"));
        assertFalse(iLook1.matchesLookup(iRule));
        assertNotEquals(iLook1.hashCode(), iLook2.hashCode());

        MapOreDictNBTIngredient oLookNull = new MapOreDictNBTIngredient(5, null);
        MapOreDictNBTIngredient oRuleNull = new MapOreDictNBTIngredient(5, null, null);
        assertEquals(oRuleNull, oRuleNull);
        assertNotEquals(oRuleNull, new MapOreDictIngredient(5));
        assertNotEquals(oLookNull, new MapOreDictNBTIngredient(5, tag));
        assertFalse(oRuleNull.matchesLookup(oLookNull));
        assertFalse(oRuleNull.sameSpecialBucket(new MapOreDictNBTIngredient(6, null, null)));
        assertNotEquals(oLookNull.hashCode(), oRuleNull.hashCode());
    }

    @Test
    void branchHiddenFilterAndDynamicZeroWeightAndFindOverloadsWork() {
        RecipeMap<SimpleRecipeBuilder> m = new RecipeMap<>("s1_mnbt_hidden_m", new SimpleRecipeBuilder(), r -> null, 1, 1, 0, 0);
        Recipe hidden = new Recipe(Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.emptyList(), Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), 10, 8, true,
                new RecipePropertyStorageImpl(), m.getPrimaryRecipeCategory());
        Branch branch = new Branch();
        branch.computeSpecialNode(new MapOreDictNBTIngredient(1, NBTMatcher.ANY, null), c -> Either.left(hidden));
        assertTrue(branch.getRecipes(true).collect(Collectors.toList()).isEmpty());
        assertEquals(1, branch.getRecipes(false).collect(Collectors.toList()).size());
        assertNull(branch.getSpecialBucket(new MapFluidNBTIngredient(new FluidStack(fA, 100))));

        DynamicRecipeMap<String, String, String> dm = new DynamicRecipeMap<>(Selection.FIRST);
        DynamicRecipe<String, String> zeroW = new DynamicRecipe<String, String>() {
            @Override public String resolve(@NotNull String c) { return "z"; }
            @Override public int weight() { return 0; }
        };
        DynamicRecipe<String, String> ok = DynamicRecipe.of("ok", c -> true, c -> "win");
        dm.add("k", zeroW);
        assertNull(dm.find("k", "c", Selection.WEIGHTED, null));
        dm.add("k", ok);
        dm.setSelection(Selection.WEIGHTED);
        assertEquals("win", dm.find("k", "c"));
        assertTrue(dm.remove("k", zeroW));
        assertEquals(1, dm.size());
        assertTrue(dm.remove("k", ok));
        assertTrue(dm.isEmpty());
    }

    @SuppressWarnings("unchecked")
    @Test
    void pseudoGroupBuilderTripleQuadrupleAndZeroFluidFilterWork() {
        RecipeMap<SimpleRecipeBuilder> a = new RecipeMap<>("s1_pg_g1", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0);
        RecipeMap<SimpleRecipeBuilder> b = new RecipeMap<>("s1_pg_g2", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0);
        RecipeMap<SimpleRecipeBuilder> c = new RecipeMap<>("s1_pg_g3", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0);
        RecipeMap<SimpleRecipeBuilder> d = new RecipeMap<>("s1_pg_g4", new SimpleRecipeBuilder(), r -> null, 2, 1, 1, 0);
        RecipeMap<SimpleRecipeBuilder> tri = new PseudoGroupRecipeMapBuilder<>("s1_pg_b3", new SimpleRecipeBuilder())
                .group(new RecipeMap[] { a, b, c }).itemInputs(2).itemOutputs(1).fluidInputs(1).fluidOutputs(0).build();
        RecipeMap<SimpleRecipeBuilder> qua = new PseudoGroupRecipeMapBuilder<>("s1_pg_b4", new SimpleRecipeBuilder())
                .group(new RecipeMap[] { a, b, c, d }).itemInputs(2).itemOutputs(1).fluidInputs(1).fluidOutputs(0).build();
        Recipe ra = a.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.COAL)).duration(10).EUt(8).build().getResult();
        Recipe rc = c.recipeBuilder().inputs(new ItemStack(Items.STICK)).outputs(new ItemStack(Items.APPLE)).duration(10).EUt(8).build().getResult();
        a.compileRecipe(ra);
        c.compileRecipe(rc);
        assertTrue(tri.ownsRecipe(ra) && tri.ownsRecipe(rc) && qua.ownsRecipe(rc));
        assertNull(tri.findRecipe(16, Arrays.asList(new ItemStack(Items.STICK)), Arrays.asList(null, new FluidStack(fA, 0)), false));
        assertNull(qua.findRecipe(16, Arrays.asList(new ItemStack(Items.STICK)), Arrays.asList(null, new FluidStack(fA, 0)), false));
    }
}
