package gregtech.api.recipes;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeMapTreeConflictAndCollisionTest {

    private static IModuleManager prevModules;
    private static RecipeMap<SimpleRecipeBuilder> map;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        map = new RecipeMap<>("s1_rm_tree_conflict_map", new SimpleRecipeBuilder(), r -> null, 3, 2, 1, 1);
    }

    @AfterEach
    void clean() {
        GTRecipeHandler.removeAllRecipes(map);
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void compileRecipeRollsBackPartialMultiVariantConflictWithoutGhostLeaf() {
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack coal = new ItemStack(Items.COAL);
        Recipe existing = map.recipeBuilder().inputs(coal).outputs(new ItemStack(Items.APPLE))
                .duration(10).EUt(8).build().getResult();
        assertTrue(map.compileRecipe(existing));

        Recipe conflicting = map.recipeBuilder()
                .inputIngredients(Collections.singletonList(new GTRecipeItemInput(stick, coal)))
                .outputs(new ItemStack(Items.BREAD)).duration(10).EUt(8).build().getResult();
        assertFalse(map.compileRecipe(conflicting));
        assertFalse(map.compileRecipe(null));

        assertNull(map.findRecipe(Long.MAX_VALUE, Collections.singletonList(stick), Collections.emptyList()));
        assertSame(existing, map.findRecipe(Long.MAX_VALUE, Collections.singletonList(coal), Collections.emptyList()));
        assertEquals(1, map.getRecipeList().size());
    }

    @Test
    void removeRecipeExactVoltageCollisionsAndEmptyPrepareWork() {
        ItemStack stick = new ItemStack(Items.STICK);
        Recipe r = map.recipeBuilder().inputs(stick).outputs(new ItemStack(Items.COAL))
                .duration(20).EUt(32).build().getResult();
        assertFalse(map.removeRecipe(r));
        assertTrue(map.compileRecipe(r));

        assertNull(map.findRecipe(64, Collections.singletonList(stick), Collections.emptyList(), true));
        assertSame(r, map.findRecipe(32, Collections.singletonList(stick), Collections.emptyList(), true));
        assertNull(map.prepareRecipeFind(Collections.emptyList(), Collections.emptyList()));

        Set<Recipe> collisions = map.findRecipeCollisions(Collections.singletonList(stick), Collections.emptyList());
        assertNotNull(collisions);
        assertEquals(1, collisions.size());
        assertTrue(map.removeRecipe(r));
        assertFalse(map.removeRecipe(r));
    }

    @Test
    void uniqueItemsAndUniqueIngredientsListDeduplicateAndSortCircuitFirst() {
        NBTTagCompound tag1 = new NBTTagCompound();
        tag1.setInteger("t", 1);
        NBTTagCompound tag2 = new NBTTagCompound();
        tag2.setInteger("t", 2);
        ItemStack s1 = new ItemStack(Items.STICK, 1);
        ItemStack s2 = new ItemStack(Items.STICK, 2);
        ItemStack sTag1 = new ItemStack(Items.STICK, 1);
        sTag1.setTagCompound(tag1);
        ItemStack sTag2 = new ItemStack(Items.STICK, 1);
        sTag2.setTagCompound(tag2);

        ItemStack[] uniq = RecipeMap.uniqueItems(Arrays.asList(ItemStack.EMPTY, s1, s2, sTag1, sTag2));
        assertEquals(3, uniq.length);

        GTRecipeInput item = new GTRecipeItemInput(new ItemStack(Items.STICK, 1));
        GTRecipeInput circuit = IntCircuitIngredient.circuitInput(2);
        List<GTRecipeInput> list = RecipeMap.uniqueIngredientsList(Arrays.asList(item, item, circuit));
        assertEquals(2, list.size());
        assertTrue(list.get(0) instanceof IntCircuitIngredient);
    }

    @Test
    void multiIngredientRollbackAndCollisionSearchAvoidGhostBranchesAndDuplicateHits() {
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack coal = new ItemStack(Items.COAL);
        ItemStack apple = new ItemStack(Items.APPLE);
        Recipe r1 = map.recipeBuilder().inputs(stick, coal).outputs(new ItemStack(Items.PAPER))
                .duration(10).EUt(8).build().getResult();
        Recipe r2 = map.recipeBuilder().inputs(stick, apple).outputs(new ItemStack(Items.BREAD))
                .duration(10).EUt(8).build().getResult();
        assertTrue(map.compileRecipe(r1));
        assertTrue(map.compileRecipe(r2));

        Recipe partialConflict = map.recipeBuilder()
                .inputIngredients(Arrays.asList(new GTRecipeItemInput(new ItemStack(Items.DIAMOND)),
                        new GTRecipeItemInput(coal, apple)))
                .outputs(new ItemStack(Items.GOLD_INGOT)).duration(10).EUt(8).build().getResult();
        Recipe blocker = map.recipeBuilder().inputs(new ItemStack(Items.DIAMOND), apple)
                .outputs(new ItemStack(Items.IRON_INGOT)).duration(10).EUt(8).build().getResult();
        assertTrue(map.compileRecipe(blocker));
        assertFalse(map.compileRecipe(partialConflict));
        assertNull(map.findRecipe(Long.MAX_VALUE, Arrays.asList(new ItemStack(Items.DIAMOND), coal),
                Collections.emptyList()));

        Set<Recipe> hits = map.findRecipeCollisions(Arrays.asList(stick, coal, apple), Collections.emptyList());
        assertNotNull(hits);
        assertEquals(2, hits.size());
    }
}
