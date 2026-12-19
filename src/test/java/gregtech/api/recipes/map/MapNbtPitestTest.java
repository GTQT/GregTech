package gregtech.api.recipes.map;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.GTRecipeFluidInput;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapNbtPitestTest {

    private static IModuleManager prevModules;
    private static Fluid fA;
    private static Fluid fB;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fA = RecipeUnitTestFixtures.testFluid("s13b_mnbt_fa");
        fB = RecipeUnitTestFixtures.testFluid("s13b_mnbt_fb");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static NBTTagCompound intTag(String key, int value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(key, value);
        return tag;
    }

    @Test
    void fluidNbtCoversLookupTagDiffSameFluidSubclassAndBucketMismatch() {
        NBTTagCompound t1 = intTag("t", 1);
        NBTTagCompound t2 = intTag("t", 2);
        GTRecipeInput ruleIn = new GTRecipeFluidInput(fA, 100)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        MapFluidNBTIngredient rule1 = new MapFluidNBTIngredient(ruleIn);
        MapFluidNBTIngredient ruleSameIn = new MapFluidNBTIngredient(ruleIn);
        MapFluidNBTIngredient ruleSub = new MapFluidNBTIngredient(ruleIn) {};
        MapFluidNBTIngredient look1 = new MapFluidNBTIngredient(new FluidStack(fA, 100, t1));
        MapFluidNBTIngredient look2 = new MapFluidNBTIngredient(new FluidStack(fA, 100, t2));
        MapFluidNBTIngredient lookOther = new MapFluidNBTIngredient(new FluidStack(fB, 100, t1));

        assertEquals(rule1, ruleSameIn);
        assertNotEquals(rule1, ruleSub);
        assertNotEquals(rule1, look1);
        assertNotEquals(look1, lookOther);
        assertNotEquals(look1, look2);
        assertFalse(rule1.sameSpecialBucket(lookOther));
        assertFalse(rule1.matchesLookup(new MapOreDictIngredient(1)));
        assertFalse(rule1.matchesLookup(ruleSameIn));
    }

    @Test
    void fluidNbtCoversUnequalAndNullMatcherInputs() {
        GTRecipeInput rA = new GTRecipeFluidInput(fA, 100)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        GTRecipeInput rB = new GTRecipeFluidInput(fA, 100)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 2));
        MapFluidNBTIngredient mA = new MapFluidNBTIngredient(rA);
        MapFluidNBTIngredient mB = new MapFluidNBTIngredient(rB);
        MapFluidNBTIngredient mOther = new MapFluidNBTIngredient(new GTRecipeFluidInput(fB, 100));
        assertNotEquals(mA, mB);
        assertNotEquals(mA, mOther);
        assertFalse(mA.matchesLookup(new MapFluidNBTIngredient(new FluidStack(fA, 100, intTag("t", 2)))));
    }

    @Test
    void itemNbtCoversNullRecipeInputMetaMismatchAndEqualityBranches() {
        ItemStack coal0 = new ItemStack(Items.COAL, 1, 0);
        ItemStack coal1 = new ItemStack(Items.COAL, 1, 1);
        GTRecipeInput ruleIn = new GTRecipeItemInput(coal0)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        MapItemStackNBTIngredient rule = new MapItemStackNBTIngredient(coal0, ruleIn);
        MapItemStackNBTIngredient ruleSameIn = new MapItemStackNBTIngredient(coal0, ruleIn);
        MapItemStackNBTIngredient ruleNullIn = new MapItemStackNBTIngredient(coal0, (GTRecipeInput) null);
        MapItemStackNBTIngredient ruleSub = new MapItemStackNBTIngredient(coal0, ruleIn) {};
        MapItemStackNBTIngredient ruleOtherMeta = new MapItemStackNBTIngredient(coal1, ruleIn);
        assertEquals(rule, ruleSameIn);
        assertNotEquals(rule, ruleSub);
        assertNotEquals(rule, ruleNullIn);
        assertNotEquals(ruleNullIn, rule);
        assertNotEquals(rule, ruleOtherMeta);
        assertNotEquals(ruleNullIn.hashCode(), rule.hashCode());
    }

    @Test
    void itemNbtCoversLookupMismatchesAndDistinctEqualRuleInputs() {
        ItemStack coal0 = new ItemStack(Items.COAL, 1, 0);
        ItemStack coal1 = new ItemStack(Items.COAL, 1, 1);
        NBTTagCompound t1 = intTag("t", 1);
        coal0.setTagCompound(t1);
        coal1.setTagCompound(t1);
        GTRecipeInput r1 = new GTRecipeItemInput(new ItemStack(Items.COAL, 1, 0))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        GTRecipeInput r2 = new GTRecipeItemInput(new ItemStack(Items.COAL, 1, 0))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        GTRecipeInput rDiff = new GTRecipeItemInput(new ItemStack(Items.COAL, 1, 0))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 2));
        MapItemStackNBTIngredient rule = new MapItemStackNBTIngredient(coal0, r1);
        assertEquals(rule, new MapItemStackNBTIngredient(coal0, r2));
        assertNotEquals(rule, new MapItemStackNBTIngredient(coal0, rDiff));
        assertFalse(rule.sameSpecialBucket(new MapItemStackNBTIngredient(coal1, 1, t1)));
        assertFalse(rule.matchesLookup(new MapItemStackNBTIngredient(coal1, 1, t1)));
        assertFalse(rule.matchesLookup(new MapItemStackNBTIngredient(new ItemStack(Items.STICK), 0, t1)));
        assertFalse(rule.matchesLookup(new MapItemStackNBTIngredient(coal0, r2)));
        assertFalse(rule.matchesLookup(new MapOreDictIngredient(1)));
        assertTrue(rule.matchesLookup(new MapItemStackNBTIngredient(coal0, 0, t1)));
    }

    @Test
    void oreDictNbtCoversEqualsAndLookupMismatchBranches() {
        NBTTagCompound t1 = intTag("t", 1);
        NBTTagCompound t2 = intTag("t", 2);
        MapOreDictNBTIngredient rule1 = new MapOreDictNBTIngredient(
                5, NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        MapOreDictNBTIngredient ruleDiffCond = new MapOreDictNBTIngredient(
                5, NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 2));
        MapOreDictNBTIngredient ruleDiffMatcher = new MapOreDictNBTIngredient(
                5, NBTMatcher.ANY, NBTCondition.create(NBTTagType.INT, "t", 1));
        MapOreDictNBTIngredient look = new MapOreDictNBTIngredient(5, t1);
        assertNotEquals(rule1, look);
        assertNotEquals(rule1, ruleDiffCond);
        assertNotEquals(rule1, ruleDiffMatcher);
        assertFalse(rule1.matchesLookup(new MapOreDictIngredient(5)));
        assertFalse(rule1.matchesLookup(ruleDiffCond));
        assertFalse(rule1.matchesLookup(new MapOreDictNBTIngredient(5, t2)));
        assertTrue(rule1.matchesLookup(look));
    }
}
