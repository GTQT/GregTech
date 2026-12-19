package gregtech.api.recipes.map;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.testutil.RecipeUnitTestFixtures;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BranchEdgeTest {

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
    void emptyAndCombinedStreamsRespectNullsAndHiddenFilter() {
        Branch branch = new Branch();
        assertTrue(branch.isEmptyBranch());
        assertEquals(0L, branch.getRecipes(false).count());
        assertNull(branch.getNode(new MapOreDictIngredient(1)));
        assertNull(branch.getSpecialBucket(new MapOreDictNBTIngredient(1, NBTMatcher.ANY, null)));
        branch.removeExactSpecialNode(new MapOreDictNBTIngredient(1, NBTMatcher.ANY, null));

        Recipe visible = RecipeUnitTestFixtures.recipe(10, 8);
        MapOreDictIngredient k1 = new MapOreDictIngredient(1);
        MapOreDictNBTIngredient s1 = new MapOreDictNBTIngredient(2, NBTMatcher.ANY, null);
        branch.getNodes().put(k1, Either.left(visible));
        branch.computeSpecialNode(s1, cur -> Either.left(visible));
        assertFalse(branch.isEmptyBranch());
        assertEquals(2, branch.getRecipes(false).collect(Collectors.toList()).size());
        assertEquals(2, branch.getRecipes(true).collect(Collectors.toList()).size());
        branch.clear();
        assertTrue(branch.isEmptyBranch());
    }

    @Test
    void specialNodesSupportBucketMissRemovalAndCrossClassIsolation() {
        Branch branch = new Branch();
        Recipe r1 = RecipeUnitTestFixtures.recipe(10, 8), r2 = RecipeUnitTestFixtures.recipe(20, 8);
        MapOreDictNBTIngredient ruleA = new MapOreDictNBTIngredient(7, NBTMatcher.ANY, null);
        MapOreDictNBTIngredient ruleB = new MapOreDictNBTIngredient(
                7, NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "a", 1));
        MapOreDictNBTIngredient miss = new MapOreDictNBTIngredient(
                7, NBTMatcher.GREATER_THAN, NBTCondition.create(NBTTagType.INT, "a", 2));

        assertNull(branch.computeSpecialNode(miss, cur -> null));
        branch.computeSpecialNode(ruleA, cur -> Either.left(r1));
        branch.computeSpecialNode(ruleB, cur -> Either.left(r2));
        assertSame(r1, branch.getExactSpecialNode(ruleA).map(l -> l, r -> null));
        assertNull(branch.getExactSpecialNode(miss));
        assertNotNull(branch.getSpecialNodes().get(ruleA));
        assertSame(r1, branch.computeSpecialNode(ruleB, cur -> Either.left(r1)).map(l -> l, r -> null));
        assertSame(r1, branch.getExactSpecialNode(ruleB).map(l -> l, r -> null));
        assertNull(branch.computeSpecialNode(ruleA, cur -> null));
        assertEquals(1, branch.getSpecialBucket(ruleB).size());
        assertNull(branch.computeSpecialNode(ruleB, cur -> null));
        assertTrue(branch.isEmptyBranch());
        branch.computeSpecialNode(ruleA, cur -> Either.left(r1));
        branch.removeExactSpecialNode(miss);
        assertEquals(1, branch.getSpecialBucket(ruleA).size());
        branch.removeExactSpecialNode(ruleA);
        assertTrue(branch.isEmptyBranch());
    }

    @Test
    void specialBucketStrategyHandlesNullKeysAndHashCollisions() {
        Branch branch = new Branch();
        Recipe r = RecipeUnitTestFixtures.recipe(10, 8);
        assertNull(branch.getSpecialNodes().get(null));
        AbstractMapIngredient k1 = new SameBucketKey(1);
        AbstractMapIngredient k2 = new SameBucketKey(2);
        branch.computeSpecialNode(k1, cur -> Either.left(r));
        assertFalse(branch.getSpecialNodes().containsKey(null));
        assertNull(branch.getSpecialBucket(k2));
        assertSame(r, branch.getExactSpecialNode(k1).map(l -> l, rt -> null));
    }

    private static final class SameBucketKey extends AbstractMapIngredient {
        private final int id;
        SameBucketKey(int id) { this.id = id; }
        @Override protected int hash() { return id; }
        @Override public int specialBucketHashCode() { return 42; }
        @Override public boolean sameSpecialBucket(AbstractMapIngredient other) {
            return other instanceof SameBucketKey && this.id == ((SameBucketKey) other).id;
        }
    }
}
