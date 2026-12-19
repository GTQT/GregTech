package gregtech.api.recipes.ingredients.nbtmatch;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLongArray;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NBTMatcherBranchGapTest {

    @Test
    void orderingMatchersRejectNonNumericNonNumberAndMissingKeys() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("n", 10L);
        NBTCondition strCond = NBTCondition.create(NBTTagType.STRING, "n", "10");
        NBTCondition badNum = NBTCondition.create(NBTTagType.LONG, "n", "nope");
        NBTCondition missing = NBTCondition.create(NBTTagType.LONG, "miss", 10L);

        for (NBTMatcher m : new NBTMatcher[] { NBTMatcher.LESS_THAN, NBTMatcher.LESS_THAN_OR_EQUAL_TO,
                NBTMatcher.GREATER_THAN, NBTMatcher.GREATER_THAN_OR_EQUAL_TO }) {
            assertFalse(m.evaluate(tag, NBTCondition.ANY));
            assertFalse(m.evaluate(tag, strCond));
            assertFalse(m.evaluate(tag, badNum));
            assertFalse(m.evaluate(tag, missing));
        }
    }

    @Test
    void equalToRejectsWrongValueTypesAndNullListTagType() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("b", true);
        tag.setByteArray("ba", new byte[] { 1 });
        tag.setIntArray("ia", new int[] { 2 });
        tag.setTag("la", new NBTTagLongArray(new long[] { 3L }));
        tag.setTag("l", new NBTTagList());
        tag.setInteger("i", 5);

        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BOOLEAN, "b", "x")));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", "x")));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT_ARRAY, "ia", "x")));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.LONG_ARRAY, "la", "x")));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.LONG_ARRAY, "la", new long[] { 9L })));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, ListNBTCondition.create(null, "l", Collections.emptyList())));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, ListNBTCondition.create(
                NBTTagType.INT, "l", Collections.singletonList(new NBTTagInt(99)))));
        NBTTagCompound wrongSub = new NBTTagCompound();
        wrongSub.setInteger("x", 1);
        tag.setTag("c", new NBTTagCompound());
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.COMPOUND, "c", wrongSub)));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "i", "x")));
    }

    @Test
    void recursiveEqualToRejectsWrongValueTypesMissingKeyAndNullListTagType() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("b", true);
        tag.setByteArray("ba", new byte[] { 1 });
        tag.setIntArray("ia", new int[] { 2 });
        tag.setTag("la", new NBTTagLongArray(new long[] { 3L }));
        tag.setTag("l", new NBTTagList());
        tag.setInteger("i", 5);

        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "miss", 1)));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "i", "x")));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BOOLEAN, "b", false)));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BOOLEAN, "b", "x")));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", "x")));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", new byte[] { 9 })));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT_ARRAY, "ia", "x")));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.LONG_ARRAY, "la", "x")));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.LONG_ARRAY, "la", new long[] { 9L })));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, ListNBTCondition.create(null, "l", Collections.emptyList())));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, ListNBTCondition.create(
                NBTTagType.INT, "l", Collections.singletonList(new NBTTagInt(99)))));
        NBTTagCompound wrongSub = new NBTTagCompound();
        wrongSub.setInteger("x", 1);
        tag.setTag("c", new NBTTagCompound());
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.COMPOUND, "c", wrongSub)));
    }

    @Test
    void notPresentMatchersHandleNullConditionAndNullListTagType() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("l", new NBTTagList());
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(tag, null));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(tag,
                ListNBTCondition.create(null, "l", Collections.emptyList())));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_HAS_KEY.evaluate(tag, null));
    }
}
