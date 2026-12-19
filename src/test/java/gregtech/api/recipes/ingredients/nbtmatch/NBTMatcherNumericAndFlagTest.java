package gregtech.api.recipes.ingredients.nbtmatch;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLongArray;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NBTMatcherNumericAndFlagTest {

    private static IModuleManager previousModuleManager;
    private static Fluid fluid;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluid = RecipeUnitTestFixtures.testFluid("s2_nbtmatch_fluid");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void nbtTagTypeNumericClassificationAndIds() {
        for (NBTTagType t : new NBTTagType[] { NBTTagType.BYTE, NBTTagType.SHORT, NBTTagType.INT,
                NBTTagType.LONG, NBTTagType.FLOAT, NBTTagType.DOUBLE, NBTTagType.NUMBER }) {
            assertTrue(NBTTagType.isNumeric(t));
        }
        for (NBTTagType t : new NBTTagType[] { NBTTagType.BOOLEAN, NBTTagType.BYTE_ARRAY, NBTTagType.STRING,
                NBTTagType.LIST, NBTTagType.COMPOUND, NBTTagType.INT_ARRAY, NBTTagType.LONG_ARRAY }) {
            assertFalse(NBTTagType.isNumeric(t));
        }
        assertEquals(99, NBTTagType.NUMBER.typeId);
        assertEquals(12, NBTTagType.LONG_ARRAY.typeId);
    }

    @Test
    void numericOrderingMatchersAndGuardBranches() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("n", 10L);
        NBTCondition c9 = NBTCondition.create(NBTTagType.LONG, "n", 9L);
        NBTCondition c10 = NBTCondition.create(NBTTagType.LONG, "n", 10L);
        NBTCondition c11 = NBTCondition.create(NBTTagType.LONG, "n", 11L);
        NBTCondition nonNum = NBTCondition.create(NBTTagType.STRING, "n", "10");

        assertTrue(NBTMatcher.ANY.evaluate((NBTTagCompound) null, null));
        assertFalse(NBTMatcher.LESS_THAN.evaluate(tag, null));
        assertFalse(NBTMatcher.LESS_THAN.evaluate(tag, NBTCondition.ANY));
        assertFalse(NBTMatcher.LESS_THAN.evaluate(tag, nonNum));
        assertFalse(NBTMatcher.LESS_THAN.evaluate(tag, c10));
        assertTrue(NBTMatcher.LESS_THAN.evaluate(tag, c11));

        assertTrue(NBTMatcher.LESS_THAN_OR_EQUAL_TO.evaluate(tag, c10));
        assertFalse(NBTMatcher.LESS_THAN_OR_EQUAL_TO.evaluate(tag, c9));
        assertFalse(NBTMatcher.LESS_THAN_OR_EQUAL_TO.evaluate(tag, null));

        assertTrue(NBTMatcher.GREATER_THAN.evaluate(tag, c9));
        assertFalse(NBTMatcher.GREATER_THAN.evaluate(tag, c10));
        assertFalse(NBTMatcher.GREATER_THAN.evaluate(tag, null));

        assertTrue(NBTMatcher.GREATER_THAN_OR_EQUAL_TO.evaluate(tag, c10));
        assertFalse(NBTMatcher.GREATER_THAN_OR_EQUAL_TO.evaluate(tag, c11));
        assertFalse(NBTMatcher.GREATER_THAN_OR_EQUAL_TO.evaluate(tag, null));
    }

    @Test
    void notPresentOrDefaultHandlesEmptyAndMissingTags() {
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate((NBTTagCompound) null, null));
        NBTTagCompound empty = new NBTTagCompound();
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, NBTCondition.ANY));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, NBTCondition.create(NBTTagType.INT, "i", 0)));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, NBTCondition.create(NBTTagType.BOOLEAN, "b", false)));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", new byte[0])));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, NBTCondition.create(NBTTagType.STRING, "s", "")));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, NBTCondition.create(NBTTagType.COMPOUND, "c", empty)));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, NBTCondition.create(NBTTagType.INT_ARRAY, "ia", new int[0])));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, ListNBTCondition.create(NBTTagType.INT, "l", Collections.emptyList())));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, new NBTCondition(NBTTagType.LIST, "l", Collections.emptyList())));
    }

    @Test
    void notPresentOrDefaultRejectsPopulatedTagsForAllTypes() {
        NBTTagCompound empty = new NBTTagCompound();
        NBTTagCompound full = new NBTTagCompound();
        full.setInteger("i", 1);
        full.setBoolean("b", true);
        full.setByteArray("ba", new byte[] { 1 });
        full.setString("s", "x");
        NBTTagCompound inner = new NBTTagCompound();
        inner.setInteger("z", 1);
        full.setTag("c", inner);
        full.setIntArray("ia", new int[] { 2 });
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagInt(3));
        full.setTag("l", list);
        full.setTag("la", new NBTTagLongArray(new long[] { 4L }));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(full, NBTCondition.create(NBTTagType.INT, "i", 0)));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(full, NBTCondition.create(NBTTagType.BOOLEAN, "b", false)));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(full, NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", new byte[0])));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(full, NBTCondition.create(NBTTagType.STRING, "s", "")));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(full, NBTCondition.create(NBTTagType.COMPOUND, "c", empty)));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(full, NBTCondition.create(NBTTagType.INT_ARRAY, "ia", new int[0])));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(full, ListNBTCondition.create(NBTTagType.INT, "l", Collections.emptyList())));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(full, NBTCondition.create(NBTTagType.LONG_ARRAY, "la", new long[0])));
    }

    @Test
    void notPresentOrHasKeyAndItemFluidEvaluateDefaults() {
        assertFalse(NBTMatcher.hasKey(null, "k", NBTTagType.INT.typeId));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_HAS_KEY.evaluate((NBTTagCompound) null, NBTCondition.ANY));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("k", 5);
        assertTrue(NBTMatcher.NOT_PRESENT_OR_HAS_KEY.evaluate(tag, NBTCondition.ANY));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_HAS_KEY.evaluate(tag, NBTCondition.create(NBTTagType.INT, "k", 0)));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_HAS_KEY.evaluate(tag, NBTCondition.create(NBTTagType.STRING, "k", "")));

        ItemStack stack = new ItemStack(Items.IRON_INGOT);
        stack.setTagCompound(tag);
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(stack, NBTCondition.create(NBTTagType.INT, "k", 5)));
        FluidStack fs = new FluidStack(fluid, 100, tag);
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(fs, NBTCondition.create(NBTTagType.INT, "k", 5)));
    }
}
