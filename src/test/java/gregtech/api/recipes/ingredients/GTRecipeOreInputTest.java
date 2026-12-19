package gregtech.api.recipes.ingredients;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeOreInputTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    @SuppressWarnings("deprecation")
    void constructorsDeprecatedGetOrCreateCopyAndToString() {
        GTRecipeOreInput a = new GTRecipeOreInput("s2OreBasic");
        GTRecipeOreInput b = new GTRecipeOreInput("s2OreBasic", 4);
        assertEquals(1, a.getAmount());
        assertEquals(4, b.getAmount());
        assertTrue(a.isOreDict());
        assertEquals(OreDictionary.getOreID("s2OreBasic"), a.getOreDict());

        assertEquals(a, GTRecipeOreInput.getOrCreate("s2OreBasic"));
        assertEquals(b, GTRecipeOreInput.getOrCreate("s2OreBasic", 4));
        assertEquals(a, a.copy());
        assertEquals(a.hashCode(), a.copy().hashCode());
        assertEquals(7, a.copyWithAmount(7).getAmount());
        assertEquals("4xs2OreBasic", b.toString());

        GTRecipeOreInput byPrefix = new GTRecipeOreInput(OrePrefix.ingot, null);
        assertEquals(1, byPrefix.getAmount());
        assertEquals(byPrefix, GTRecipeOreInput.getOrCreate(OrePrefix.ingot, null));
        assertEquals(new GTRecipeOreInput(OrePrefix.ingot, null, 3),
                GTRecipeOreInput.getOrCreate(OrePrefix.ingot, null, 3));
    }

    @Test
    void stackCacheRefreshesAndMatchesWithOptionalNbtMatcher() {
        String oreName = "s2OreRefreshCache";
        OreDictionary.registerOre(oreName, new ItemStack(Items.IRON_INGOT));
        GTRecipeOreInput input = new GTRecipeOreInput(oreName, 2);

        assertEquals(1, input.getInputStacks().length);
        assertFalse(input.acceptsStack(null));
        assertFalse(input.acceptsStack(ItemStack.EMPTY));
        assertTrue(input.acceptsStack(new ItemStack(Items.IRON_INGOT)));
        assertFalse(input.acceptsStack(new ItemStack(Items.GOLD_INGOT)));

        OreDictionary.registerOre(oreName, new ItemStack(Items.GOLD_INGOT));
        assertEquals(1, input.getInputStacks().length);
        GTRecipeOreInput.refreshStackCache();
        assertEquals(2, input.getInputStacks().length);
        assertTrue(input.acceptsStack(new ItemStack(Items.GOLD_INGOT)));

        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("q", 9);
        ItemStack taggedGold = new ItemStack(Items.GOLD_INGOT);
        taggedGold.setTagCompound(tag);
        input.setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "q", 9));
        assertTrue(input.acceptsStack(taggedGold));
        assertFalse(input.acceptsStack(new ItemStack(Items.GOLD_INGOT)));
    }

    @Test
    void equalsAndEqualIgnoreAmountCompareOreConsumableAndNbt() {
        GTRecipeOreInput base = new GTRecipeOreInput("s2OreEqA", 2);
        GTRecipeOreInput diffAmt = new GTRecipeOreInput("s2OreEqA", 5);
        GTRecipeOreInput diffOre = new GTRecipeOreInput("s2OreEqB", 2);
        GTRecipeInput nonCons = base.copy().setNonConsumable();
        GTRecipeInput withNbt = base.copy().setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.ANY);
        GTRecipeInput withCond = base.copy().setNBTMatchingCondition(NBTMatcher.EQUAL_TO,
                NBTCondition.create(NBTTagType.INT, "a", 1));
        GTRecipeInput diffCond = base.copy().setNBTMatchingCondition(NBTMatcher.EQUAL_TO,
                NBTCondition.create(NBTTagType.INT, "a", 2));

        assertEquals(base, base);
        assertNotEquals(base, diffAmt);
        assertNotEquals(base, diffOre);
        assertNotEquals(base, nonCons);
        assertNotEquals(base, withNbt);
        assertNotEquals(withCond, diffCond);
        assertNotEquals(base, "other");

        assertTrue(base.equalIgnoreAmount(base));
        assertTrue(base.equalIgnoreAmount(diffAmt));
        assertTrue(base.equalIgnoreAmount(nonCons));
        assertFalse(base.equalIgnoreAmount(diffOre));
        assertFalse(base.equalIgnoreAmount(withNbt));
        assertFalse(withCond.equalIgnoreAmount(diffCond));
        assertFalse(base.equalIgnoreAmount(null));
    }
}
