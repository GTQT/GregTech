package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.chance.output.ChancedOutputList;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.GTRecipeOreInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMapSpecialBranchTest {

    private static final String TEST_ORE = "gtqtWave5HashTestOre";

    private static IModuleManager previousModuleManager;
    private static RecipeMap<SimpleRecipeBuilder> recipeMap;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        OreDictionary.registerOre(TEST_ORE, new ItemStack(Items.RABBIT_FOOT));
        recipeMap = new RecipeMap<>("wave5_special_branch_test", new SimpleRecipeBuilder(),
                r -> null, 4, 2, 2, 2);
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
    void overlappingItemNbtRulesCoexistAndBacktrackOnSecondInput() {
        Recipe anyWithIron = buildRecipe(
                nbtItem(Items.PAPER, NBTMatcher.ANY, NBTCondition.ANY),
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT)), 30);
        Recipe tierTwoWithDiamond = buildRecipe(
                nbtItem(Items.PAPER, NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "tier", 2)),
                new GTRecipeItemInput(new ItemStack(Items.DIAMOND)), 30);

        assertTrue(recipeMap.compileRecipe(anyWithIron));
        assertTrue(recipeMap.compileRecipe(tierTwoWithDiamond));

        ItemStack paperTierTwo = taggedStack(Items.PAPER, "tier", 2);
        Recipe foundDiamond = recipeMap.findRecipe(128,
                Arrays.asList(paperTierTwo, new ItemStack(Items.DIAMOND)), Collections.emptyList());
        Recipe foundIron = recipeMap.findRecipe(128,
                Arrays.asList(paperTierTwo, new ItemStack(Items.IRON_INGOT)), Collections.emptyList());
        assertSame(tierTwoWithDiamond, foundDiamond);
        assertSame(anyWithIron, foundIron);
    }

    @Test
    void overlappingSingleInputNbtRulesBacktrackOnCanHandleAndPreserveCollisions() {
        Recipe highVoltageAny = buildRecipe(
                nbtItem(Items.PAPER, NBTMatcher.ANY, NBTCondition.ANY), null, 500);
        Recipe lowVoltageExact = buildRecipe(
                nbtItem(Items.PAPER, NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "tier", 2)), null, 30);

        assertTrue(recipeMap.compileRecipe(highVoltageAny));
        assertTrue(recipeMap.compileRecipe(lowVoltageExact));

        ItemStack paperTierTwo = taggedStack(Items.PAPER, "tier", 2);
        Recipe foundLow = recipeMap.findRecipe(32, Collections.singletonList(paperTierTwo), Collections.emptyList());
        assertSame(lowVoltageExact, foundLow);
        assertEquals(2, recipeMap.getRecipeList().size());

        Set<Recipe> collisions = recipeMap.findRecipeCollisions(
                Collections.singletonList(paperTierTwo), Collections.emptyList());
        assertEquals(2, collisions.size());
        assertTrue(collisions.contains(highVoltageAny) && collisions.contains(lowVoltageExact));
    }

    @Test
    void oreDictNbtSameConditionMergesBranchesAndSupportsRemoveRecipe() {
        NBTCondition levelFive = NBTCondition.create(NBTTagType.INT, "lvl", 5);
        Recipe first = buildRecipe(
                new GTRecipeOreInput(TEST_ORE, 1).setNBTMatchingCondition(NBTMatcher.EQUAL_TO, levelFive),
                new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT)), 30);
        Recipe second = buildRecipe(
                new GTRecipeOreInput(TEST_ORE, 1).setNBTMatchingCondition(NBTMatcher.EQUAL_TO, levelFive),
                new GTRecipeItemInput(new ItemStack(Items.GOLD_INGOT)), 30);

        assertTrue(recipeMap.compileRecipe(first));
        assertTrue(recipeMap.compileRecipe(second));

        ItemStack oreMatch = taggedStack(Items.RABBIT_FOOT, "lvl", 5);
        assertSame(first, recipeMap.findRecipe(64,
                Arrays.asList(oreMatch, new ItemStack(Items.IRON_INGOT)), Collections.emptyList()));
        assertSame(second, recipeMap.findRecipe(64,
                Arrays.asList(oreMatch, new ItemStack(Items.GOLD_INGOT)), Collections.emptyList()));

        assertTrue(recipeMap.removeRecipe(first));
        assertNull(recipeMap.findRecipe(64,
                Arrays.asList(oreMatch, new ItemStack(Items.IRON_INGOT)), Collections.emptyList()));
        assertSame(second, recipeMap.findRecipe(64,
                Arrays.asList(oreMatch, new ItemStack(Items.GOLD_INGOT)), Collections.emptyList()));

        assertTrue(recipeMap.removeRecipe(second));
        assertTrue(recipeMap.getLookup().isEmptyBranch());
    }

    @Test
    void multiStackVariantsIsolateChildBranchesWithoutCrossPollution() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        ItemStack coal = new ItemStack(Items.COAL);
        ItemStack diamond = new ItemStack(Items.DIAMOND);

        Recipe multiWithCoal = buildRecipe(new GTRecipeItemInput(iron, gold), new GTRecipeItemInput(coal), 30);
        Recipe ironWithDiamond = buildRecipe(new GTRecipeItemInput(iron), new GTRecipeItemInput(diamond), 30);
        Recipe goldWithDiamond = buildRecipe(new GTRecipeItemInput(gold), new GTRecipeItemInput(diamond), 30);

        assertTrue(recipeMap.compileRecipe(multiWithCoal));
        assertTrue(recipeMap.compileRecipe(ironWithDiamond));
        assertTrue(recipeMap.compileRecipe(goldWithDiamond));

        assertSame(ironWithDiamond, recipeMap.findRecipe(64, Arrays.asList(iron, diamond), Collections.emptyList()));
        assertSame(goldWithDiamond, recipeMap.findRecipe(64, Arrays.asList(gold, diamond), Collections.emptyList()));

        Set<Recipe> goldDiamondCollisions = recipeMap.findRecipeCollisions(
                Arrays.asList(gold, diamond), Collections.emptyList());
        assertEquals(1, goldDiamondCollisions.size());
        assertTrue(goldDiamondCollisions.contains(goldWithDiamond));

        assertTrue(recipeMap.removeRecipe(multiWithCoal));
        assertSame(ironWithDiamond, recipeMap.findRecipe(64, Arrays.asList(iron, diamond), Collections.emptyList()));
        assertSame(goldWithDiamond, recipeMap.findRecipe(64, Arrays.asList(gold, diamond), Collections.emptyList()));
    }

    private static GTRecipeInput nbtItem(Item item, NBTMatcher matcher, NBTCondition condition) {
        return new GTRecipeItemInput(new ItemStack(item)).setNBTMatchingCondition(matcher, condition);
    }

    private static ItemStack taggedStack(Item item, String key, int value) {
        ItemStack stack = new ItemStack(item);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(key, value);
        stack.setTagCompound(tag);
        return stack;
    }

    private static Recipe buildRecipe(GTRecipeInput first, GTRecipeInput second, long eut) {
        List<GTRecipeInput> inputs = second == null ? Collections.singletonList(first) : Arrays.asList(first, second);
        return new Recipe(inputs, Collections.singletonList(new ItemStack(Items.STICK)),
                ChancedOutputList.empty(), Collections.emptyList(), Collections.emptyList(),
                ChancedOutputList.empty(), Collections.singletonList(ItemStack.EMPTY),
                20, eut, false, new RecipePropertyStorageImpl(), recipeMap.getPrimaryRecipeCategory());
    }
}
