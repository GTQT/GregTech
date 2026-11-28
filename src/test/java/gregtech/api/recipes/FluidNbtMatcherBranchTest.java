package gregtech.api.recipes;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.api.recipes.logic.ParallelLogic;
import gregtech.api.recipes.map.MapFluidNBTIngredient;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidNbtMatcherBranchTest {

    private static IModuleManager previousModuleManager;
    private static RecipeMap<SimpleRecipeBuilder> recipeMap;
    private static Fluid fluidA;
    private static Fluid fluidB;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluidA = RecipeUnitTestFixtures.testFluid("gtqt_fluid_nbt_test_a");
        fluidB = RecipeUnitTestFixtures.testFluid("gtqt_fluid_nbt_test_b");
        recipeMap = new RecipeMap<>("fluid_nbt_branch_test", new SimpleRecipeBuilder(), r -> null, 2, 2, 4, 2);
    }

    @AfterAll
    static void restore() {
        recipeMap.removeAllRecipes();
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @BeforeEach
    void clearMap() {
        recipeMap.removeAllRecipes();
    }

    @Test
    void mapFluidNbtIngredientEnforcesSymmetricEqualityBucketingAndMatchesLookup() {
        MapFluidNBTIngredient k1 = new MapFluidNBTIngredient(nbtFluid(fluidA, 100, NBTMatcher.EQUAL_TO, tier(2)));
        MapFluidNBTIngredient k2 = new MapFluidNBTIngredient(nbtFluid(fluidA, 500, NBTMatcher.EQUAL_TO, tier(2)));
        MapFluidNBTIngredient kAny = new MapFluidNBTIngredient(nbtFluid(fluidA, 100, NBTMatcher.ANY, NBTCondition.ANY));
        MapFluidNBTIngredient lookup2 = new MapFluidNBTIngredient(taggedFluid(fluidA, 100, 2));
        MapFluidNBTIngredient lookup2Copy = new MapFluidNBTIngredient(taggedFluid(fluidA, 250, 2));
        MapFluidNBTIngredient lookup1 = new MapFluidNBTIngredient(taggedFluid(fluidA, 100, 1));

        assertEquals(k1, k1);
        assertEquals(k1, k2);
        assertEquals(k1.hashCode(), k2.hashCode());
        assertNotEquals(k1, kAny);
        assertEquals(lookup2, lookup2Copy);
        assertEquals(lookup2.hashCode(), lookup2Copy.hashCode());
        assertFalse(k1.equals(lookup2) || lookup2.equals(k1));
        assertFalse(k1.equals(null));
        assertEquals(k1.specialBucketHashCode(), lookup2.specialBucketHashCode());
        assertTrue(k1.sameSpecialBucket(lookup2) && lookup2.sameSpecialBucket(k1));
        assertTrue(k1.matchesLookup(lookup2) && !k1.matchesLookup(lookup1) && !lookup2.matchesLookup(k1));
    }

    @Test
    void overlappingFluidNbtRulesBacktrackOnVoltageIteratorAndSingleTankMultiEdge() {
        Recipe highAny = fluidRecipe(Collections.singletonList(nbtFluid(fluidA, 100, NBTMatcher.ANY, NBTCondition.ANY)), 500);
        Recipe lowExact = fluidRecipe(Collections.singletonList(nbtFluid(fluidA, 100, NBTMatcher.EQUAL_TO, tier(2))), 30);
        Recipe dualSameFluid = fluidRecipe(Arrays.asList(
                nbtFluid(fluidA, 100, NBTMatcher.GREATER_THAN_OR_EQUAL_TO, tier(1)),
                nbtFluid(fluidA, 100, NBTMatcher.EQUAL_TO, tier(3))), 30);
        assertTrue(recipeMap.compileRecipe(highAny) && recipeMap.compileRecipe(lowExact));
        assertTrue(recipeMap.compileRecipe(dualSameFluid));

        List<FluidStack> t2 = Collections.singletonList(taggedFluid(fluidA, 100, 2));
        assertSame(lowExact, recipeMap.findRecipe(32, Collections.emptyList(), t2));
        Set<Recipe> collisions = recipeMap.findRecipeCollisions(Collections.emptyList(), t2);
        assertEquals(2, collisions.size());
        assertTrue(collisions.contains(highAny) && collisions.contains(lowExact));

        RecipeIterator iter = recipeMap.findRecipeIterator(Collections.emptyList(), t2,
                r -> r.matches(false, Collections.emptyList(), t2));
        assertTrue(iter != null && iter.hasNext());
        Recipe hit1 = iter.next();
        assertTrue(iter.hasNext());
        Recipe hit2 = iter.next();
        assertFalse(iter.hasNext());
        assertTrue((hit1 == highAny && hit2 == lowExact) || (hit1 == lowExact && hit2 == highAny));
        assertSame(dualSameFluid, recipeMap.findRecipe(32, Collections.emptyList(),
                Collections.singletonList(taggedFluid(fluidA, 200, 3))));
    }

    @Test
    void sharedFirstFluidNbtRuleCoexistsAndRemovesCleanly() {
        Recipe first = fluidRecipe(Arrays.asList(
                nbtFluid(fluidA, 100, NBTMatcher.EQUAL_TO, tier(2)), new GTRecipeFluidInput(fluidB, 100)), 30);
        Recipe second = fluidRecipe(Arrays.asList(
                nbtFluid(fluidA, 100, NBTMatcher.EQUAL_TO, tier(2)),
                nbtFluid(fluidB, 100, NBTMatcher.EQUAL_TO, tier(9))), 30);
        assertTrue(recipeMap.compileRecipe(first) && recipeMap.compileRecipe(second));

        List<FluidStack> in1 = Arrays.asList(taggedFluid(fluidA, 100, 2), new FluidStack(fluidB, 100));
        List<FluidStack> in2 = Arrays.asList(taggedFluid(fluidA, 100, 2), taggedFluid(fluidB, 100, 9));
        assertSame(first, recipeMap.findRecipe(64, Collections.emptyList(), in1));
        assertSame(second, recipeMap.findRecipe(64, Collections.emptyList(), in2));
        assertTrue(recipeMap.removeRecipe(first));
        assertNull(recipeMap.findRecipe(64, Collections.emptyList(), in1));
        assertSame(second, recipeMap.findRecipe(64, Collections.emptyList(), in2));
        assertTrue(recipeMap.removeRecipe(second));
        assertTrue(recipeMap.getLookup().isEmptyBranch());
    }

    @Test
    void parallelMultiplierAndOrderIndependentMatchingRespectFluidNbtAndCatalyst() {
        Recipe recipe = fluidRecipe(Arrays.asList(
                nbtFluid(fluidA, 100, NBTMatcher.ANY, NBTCondition.ANY),
                nbtFluid(fluidA, 100, NBTMatcher.EQUAL_TO, tier(2)).setNonConsumable()), 30);
        FluidTank catalystTank = new FluidTank(taggedFluid(fluidA, 100, 2), 1000);
        FluidTank feedTank = new FluidTank(taggedFluid(fluidA, 350, 1), 1000);
        IMultipleTankHandler tanks = new FluidTankList(true, catalystTank, feedTank);
        ItemStackHandler emptyItems = new ItemStackHandler(0);

        assertEquals(3, ParallelLogic.getMaxRecipeMultiplier(recipe, emptyItems, tanks, 10));
        assertTrue(recipe.matches(true, emptyItems, tanks));
        assertEquals(100, catalystTank.getFluidAmount());
        assertEquals(250, feedTank.getFluidAmount());
        assertTrue(recipe.hasInputFluid(taggedFluid(fluidA, 1, 2)));
        assertFalse(recipe.hasInputFluid(new FluidStack(fluidB, 100)));
    }

    private static NBTCondition tier(int value) {
        return NBTCondition.create(NBTTagType.INT, "tier", value);
    }

    private static GTRecipeInput nbtFluid(Fluid fluid, int amount, NBTMatcher matcher, NBTCondition condition) {
        return new GTRecipeFluidInput(fluid, amount).setNBTMatchingCondition(matcher, condition);
    }

    private static FluidStack taggedFluid(Fluid fluid, int amount, int tierValue) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("tier", tierValue);
        return new FluidStack(fluid, amount, tag);
    }

    private static Recipe fluidRecipe(List<GTRecipeInput> fluidInputs, long eut) {
        return new Recipe(Collections.emptyList(), Collections.singletonList(new ItemStack(Items.STICK)),
                ChancedOutputList.empty(), fluidInputs, Collections.emptyList(), ChancedOutputList.empty(),
                Collections.singletonList(ItemStack.EMPTY), 20, eut, false,
                new RecipePropertyStorageImpl(), recipeMap.getPrimaryRecipeCategory());
    }
}
