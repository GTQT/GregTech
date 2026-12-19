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

class MapIngredientsEdgeTest {

    private static IModuleManager prevModules;
    private static Fluid fA;
    private static Fluid fB;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fA = RecipeUnitTestFixtures.testFluid("s1_map_ing_fa");
        fB = RecipeUnitTestFixtures.testFluid("s1_map_ing_fb");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void abstractAndPlainFluidIngredientsCoverHashEqualsAndInvalidate() {
        AbstractMapIngredient base = new AbstractMapIngredient() {
            int h = 3;
            @Override protected int hash() { return h; }
        };
        assertEquals(3, base.hashCode());
        base.invalidate();
        assertEquals(3, base.hashCode());
        assertEquals(base.hashCode(), base.specialBucketHashCode());
        assertTrue(base.sameSpecialBucket(base) && base.matchesLookup(base));
        AbstractMapIngredient other = new AbstractMapIngredient() { @Override protected int hash() { return 3; } };
        assertFalse(base.sameSpecialBucket(other));
        assertFalse(base.matchesLookup(other));
        assertFalse(base.equals("other"));
        assertFalse(base.isSpecialIngredient());

        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("t", 1);
        MapFluidIngredient fiA = new MapFluidIngredient(new FluidStack(fA, 100));
        MapFluidIngredient fiATag = new MapFluidIngredient(new FluidStack(fA, 100, tag));
        MapFluidIngredient fiB = new MapFluidIngredient(new FluidStack(fB, 100));
        assertEquals(fiA, new MapFluidIngredient(new GTRecipeFluidInput(fA, 200)));
        assertNotEquals(fiA, fiATag);
        assertNotEquals(fiA, fiB);
        assertTrue(fiATag.toString().contains(fA.getName()));
    }

    @Test
    void fluidNbtIngredientCoversLookupAndBucketMatching() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("t", 1);
        GTRecipeInput ruleIn = new GTRecipeFluidInput(fA, 100)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        MapFluidNBTIngredient rule = new MapFluidNBTIngredient(ruleIn);
        MapFluidNBTIngredient lookupMatch = new MapFluidNBTIngredient(new FluidStack(fA, 100, tag));
        MapFluidNBTIngredient lookupMiss = new MapFluidNBTIngredient(new FluidStack(fA, 100));
        assertTrue(rule.isSpecialIngredient());
        assertTrue(rule.matchesLookup(lookupMatch));
        assertFalse(rule.matchesLookup(lookupMiss));
        assertFalse(rule.matchesLookup(rule));
        assertNotEquals(rule, lookupMatch);
        assertEquals(lookupMatch, new MapFluidNBTIngredient(new FluidStack(fA, 50, tag)));
        assertTrue(rule.toString().contains(fA.getName()));
        assertTrue(rule.sameSpecialBucket(lookupMatch));
        assertEquals(rule.specialBucketHashCode(), lookupMatch.specialBucketHashCode());
    }

    @Test
    void itemStackAndItemNbtIngredientsCoverLookupAndEquality() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("t", 1);
        ItemStack stickTag = new ItemStack(Items.STICK);
        stickTag.setTagCompound(tag);
        MapItemStackIngredient plain = new MapItemStackIngredient(new ItemStack(Items.STICK), 0, null);
        MapItemStackIngredient tagged = new MapItemStackIngredient(stickTag, 0, tag);
        assertNotEquals(plain, tagged);
        assertTrue(plain.toString().contains("stick"));

        GTRecipeInput itemRuleIn = new GTRecipeItemInput(new ItemStack(Items.STICK))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        MapItemStackNBTIngredient itemRule = new MapItemStackNBTIngredient(new ItemStack(Items.STICK), itemRuleIn);
        MapItemStackNBTIngredient itemLookup = new MapItemStackNBTIngredient(stickTag, 0, tag);
        assertTrue(itemRule.isSpecialIngredient());
        assertTrue(itemRule.matchesLookup(itemLookup));
        assertFalse(itemRule.matchesLookup(itemRule));
        assertNotEquals(itemRule, itemLookup);
        assertTrue(itemRule.toString().contains("stick"));
        assertTrue(itemRule.sameSpecialBucket(itemLookup));
    }

    @Test
    void oreDictAndOreDictNbtIngredientsCoverLookupAndEquality() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("t", 1);
        MapOreDictIngredient ore = new MapOreDictIngredient(5);
        assertEquals(ore, new MapOreDictIngredient(5));
        assertNotEquals(ore, new MapOreDictIngredient(6));
        MapOreDictNBTIngredient oreRule = new MapOreDictNBTIngredient(
                5, NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        MapOreDictNBTIngredient oreLookup = new MapOreDictNBTIngredient(5, tag);
        assertTrue(oreRule.isSpecialIngredient());
        assertTrue(oreRule.matchesLookup(oreLookup));
        assertFalse(oreRule.matchesLookup(new MapOreDictNBTIngredient(6, tag)));
        assertFalse(oreRule.matchesLookup(oreRule));
        assertNotEquals(oreRule, oreLookup);
        assertEquals(oreLookup, new MapOreDictNBTIngredient(5, tag));
        assertEquals(oreRule.specialBucketHashCode(), oreLookup.specialBucketHashCode());
        assertTrue(oreRule.sameSpecialBucket(oreLookup));
    }
}
