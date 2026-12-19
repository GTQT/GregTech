package gregtech.api.recipes.ingredients;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeInputPitestGapTest {

    private static IModuleManager prevModules;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s1_in_pit_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void itemInputGroupsSameMetaDistinctTagAndFormatsTranslationKeyAndMeta() {
        ItemStack plain = new ItemStack(Items.DYE, 2, 4);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("p", 1);
        ItemStack tagged = new ItemStack(Items.DYE, 2, 4);
        tagged.setTagCompound(tag);
        ItemStack otherMeta = new ItemStack(Items.DYE, 2, 5);
        GTRecipeItemInput multi = new GTRecipeItemInput(plain, tagged, otherMeta);
        assertTrue(multi.acceptsStack(plain));
        assertTrue(multi.acceptsStack(tagged));
        assertTrue(multi.acceptsStack(otherMeta));
        NBTTagCompound wrongTag = new NBTTagCompound();
        wrongTag.setInteger("p", 2);
        ItemStack wrong = new ItemStack(Items.DYE, 2, 4);
        wrong.setTagCompound(wrongTag);
        assertFalse(multi.acceptsStack(wrong));

        String text = new GTRecipeItemInput(plain, 2).toString();
        assertEquals("2x" + plain.getItem().getTranslationKey(plain) + "@4", text);
    }

    @Test
    void itemInputGroupsRepeatSameItemMetaWithDifferentMetaAfterMatchingTag() {
        NBTTagCompound t1 = new NBTTagCompound();
        t1.setInteger("k", 1);
        ItemStack s1 = new ItemStack(Items.IRON_INGOT, 1, 0);
        s1.setTagCompound(t1);
        ItemStack s2 = new ItemStack(Items.IRON_INGOT, 1, 0);
        ItemStack s3 = new ItemStack(Items.IRON_INGOT, 1, 1);
        GTRecipeItemInput in = new GTRecipeItemInput(s1, s2, s3);
        assertTrue(in.acceptsStack(s2));
        assertTrue(in.acceptsStack(s3));
        assertFalse(in.acceptsStack(new ItemStack(Items.IRON_INGOT, 1, 2)));
    }

    @Test
    void fluidInputEqualsRejectsDifferentMatcherWithSameCondition() {
        NBTCondition cond = NBTCondition.create(NBTTagType.INT, "p", 3);
        GTRecipeInput eq = new GTRecipeFluidInput(fluid, 100).setNBTMatchingCondition(NBTMatcher.EQUAL_TO, cond);
        GTRecipeInput gt = new GTRecipeFluidInput(fluid, 100).setNBTMatchingCondition(NBTMatcher.GREATER_THAN, cond);
        assertNotEquals(eq, gt);
    }
}
