package gregtech.api.recipes.ingredients;

import gregtech.api.GTValues;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.api.recipes.ingredients.nbtmatch.NBTTagType;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTRecipeItemAndFluidInputTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluidA;
    private static Fluid fluidB;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluidA = RecipeUnitTestFixtures.testFluid("s2_item_fl_a");
        fluidB = RecipeUnitTestFixtures.testFluid("s2_item_fl_b");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    @SuppressWarnings("deprecation")
    void itemInputConstructorsWildcardCopyAndDeprecatedGetOrCreate() {
        Item subItem = new Item() {
            @Override
            public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
                items.add(new ItemStack(this, 1, 0));
                items.add(new ItemStack(this, 1, 1));
            }
        };
        GTRecipeItemInput wildcard = new GTRecipeItemInput(new ItemStack(subItem, 2, GTValues.W));
        assertEquals(2, wildcard.getInputStacks().length);
        assertTrue(wildcard.acceptsStack(new ItemStack(subItem, 1, 0)));
        assertTrue(wildcard.acceptsStack(new ItemStack(subItem, 1, 1)));

        ItemStack iron = new ItemStack(Items.IRON_INGOT, 3);
        GTRecipeInput g1 = GTRecipeItemInput.getOrCreate(iron);
        GTRecipeInput g2 = GTRecipeItemInput.getOrCreate(iron, 4);
        GTRecipeInput g3 = GTRecipeItemInput.getOrCreate(g1);
        GTRecipeInput g4 = GTRecipeItemInput.getOrCreate(g1, 5);
        GTRecipeInput g5 = GTRecipeItemInput.getOrCreate(new ItemStack[] { iron, ItemStack.EMPTY });
        assertEquals(3, g3.getAmount());
        assertEquals(4, g2.getAmount());
        assertEquals(5, g4.getAmount());
        assertEquals(3, g5.getAmount());
        assertEquals(6, g1.copyWithAmount(6).getAmount());
    }

    @Test
    void itemInputMultiStackMatchingAndNbtMatcher() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("tier", 2);
        ItemStack taggedIron = new ItemStack(Items.IRON_INGOT, 2);
        taggedIron.setTagCompound(tag);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT, 2);

        GTRecipeItemInput multi = new GTRecipeItemInput(iron, taggedIron, gold, ItemStack.EMPTY);
        assertFalse(multi.acceptsStack(null));
        assertFalse(multi.acceptsStack(ItemStack.EMPTY));
        assertTrue(multi.acceptsStack(iron));
        assertTrue(multi.acceptsStack(taggedIron));
        assertTrue(multi.acceptsStack(gold));
        assertFalse(multi.acceptsStack(new ItemStack(Items.STICK)));
        assertTrue(multi.toString().contains("|"));

        GTRecipeItemInput matched = new GTRecipeItemInput(taggedIron);
        matched.setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "tier", 2));
        assertTrue(matched.acceptsStack(taggedIron));
        assertFalse(matched.acceptsStack(iron));
    }

    @Test
    void itemInputEqualityHashAndToString() {
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 2);
        GTRecipeItemInput a = new GTRecipeItemInput(iron, 2);
        GTRecipeItemInput b = new GTRecipeItemInput(iron, 5);
        GTRecipeItemInput nc = (GTRecipeItemInput) a.copy().setNonConsumable();
        GTRecipeItemInput m1 = (GTRecipeItemInput) a.copy()
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 1));
        GTRecipeItemInput m2 = (GTRecipeItemInput) a.copy()
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "t", 2));
        assertEquals(a, a);
        assertEquals(a, a.copy());
        assertEquals(a.hashCode(), a.copy().hashCode());
        assertNotEquals(a, b);
        assertNotEquals(a, nc);
        assertNotEquals(a, m1);
        assertNotEquals(m1, m2);
        assertNotEquals(a, new GTRecipeItemInput(new ItemStack(Items.GOLD_INGOT, 2)));
        assertNotEquals(a, new GTRecipeItemInput(iron, new ItemStack(Items.GOLD_INGOT)));
        assertNotEquals(a, "other");
        assertTrue(a.equalIgnoreAmount(b));
        assertFalse(a.equalIgnoreAmount(m1));
        assertFalse(m1.equalIgnoreAmount(m2));
        assertFalse(a.equalIgnoreAmount(null));
        assertEquals("2x[]", new GTRecipeItemInput(new ItemStack[0], 2).toString());
        assertTrue(a.toString().startsWith("2x"));
        assertEquals(m1.hashCode(), m1.copy().hashCode());
    }

    @Test
    @SuppressWarnings("deprecation")
    void fluidInputCopyDeprecatedAndMatching() {
        FluidStack sA = new FluidStack(fluidA, 100);
        GTRecipeInput g1 = GTRecipeFluidInput.getOrCreate(fluidA, 100);
        GTRecipeInput g2 = GTRecipeFluidInput.getOrCreate(sA, 200);
        GTRecipeInput g3 = GTRecipeFluidInput.getOrCreate(g1, 300);
        assertEquals(100, g1.getAmount());
        assertEquals(200, g2.getAmount());
        assertEquals(300, g3.getAmount());
        assertEquals(g1, ((GTRecipeFluidInput) g1).copy());
        assertEquals(g1.hashCode(), ((GTRecipeFluidInput) g1).copy().hashCode());
        assertEquals(400, g1.copyWithAmount(400).getAmount());
        assertFalse(g1.acceptsFluid(null));
        assertFalse(g1.acceptsFluid(new FluidStack(fluidA, 0)));
        assertFalse(g1.acceptsFluid(new FluidStack(fluidB, 100)));
        assertTrue(g1.acceptsFluid(new FluidStack(fluidA, 50)));
        assertTrue(g1.toString().startsWith("100x"));
    }

    @Test
    void fluidInputEqualityAndNbtMatcherBranches() {
        GTRecipeInput g1 = new GTRecipeFluidInput(fluidA, 100);
        GTRecipeInput g2 = new GTRecipeFluidInput(fluidA, 200);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("p", 3);
        GTRecipeInput matcherIn = new GTRecipeFluidInput(fluidA, 100)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "p", 3));
        GTRecipeInput diffCond = new GTRecipeFluidInput(fluidA, 100)
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "p", 4));
        GTRecipeInput taggedNoMatcher = new GTRecipeFluidInput(new FluidStack(fluidA, 100, tag));
        assertEquals(g1, g1);
        assertTrue(g1.equalIgnoreAmount(g1));
        assertTrue(g1.equalIgnoreAmount(g2));
        assertNotEquals(g1, g2);
        assertNotEquals(g1, "other");
        assertFalse(g1.equalIgnoreAmount(null));
        assertNotEquals(matcherIn, diffCond);
        assertNotEquals(g1, new GTRecipeFluidInput(fluidB, 100));
        assertNotEquals(g1, taggedNoMatcher);
        assertFalse(g1.equalIgnoreAmount(taggedNoMatcher));
        assertTrue(matcherIn.equalIgnoreAmount(new GTRecipeFluidInput(new FluidStack(fluidA, 50, tag))
                .setNBTMatchingCondition(NBTMatcher.EQUAL_TO, NBTCondition.create(NBTTagType.INT, "p", 3))));
        assertTrue(matcherIn.acceptsFluid(new FluidStack(fluidA, 100, tag)));
        assertFalse(matcherIn.acceptsFluid(new FluidStack(fluidA, 100)));
    }
}
