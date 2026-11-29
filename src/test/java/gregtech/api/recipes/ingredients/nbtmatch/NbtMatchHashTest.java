package gregtech.api.recipes.ingredients.nbtmatch;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagLongArray;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NbtMatchHashTest {

    @Test
    void equalToAndRecursiveEqualToMatchClonedPrimitiveArrays() {
        NBTTagCompound inner = new NBTTagCompound();
        inner.setByteArray("bytes", new byte[] { 1, 2, 3 });
        inner.setIntArray("ints", new int[] { 10, 20 });
        inner.setTag("longs", new NBTTagLongArray(new long[] { 100L, 200L }));
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("nested", inner);

        NBTCondition bytesCond = NBTCondition.create(NBTTagType.BYTE_ARRAY, "bytes", new byte[] { 1, 2, 3 });
        NBTCondition intsCond = NBTCondition.create(NBTTagType.INT_ARRAY, "ints", new int[] { 10, 20 });
        NBTCondition longsCond = NBTCondition.create(NBTTagType.LONG_ARRAY, "longs", new long[] { 100L, 200L });
        NBTCondition wrongInts = NBTCondition.create(NBTTagType.INT_ARRAY, "ints", new int[] { 10, 99 });

        assertTrue(NBTMatcher.EQUAL_TO.evaluate(inner, bytesCond));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(inner, intsCond));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(inner, longsCond));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(inner, wrongInts));

        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(root,
                NBTCondition.create(NBTTagType.COMPOUND, "nested", bytesCond)));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(root,
                NBTCondition.create(NBTTagType.COMPOUND, "nested", intsCond)));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(root,
                NBTCondition.create(NBTTagType.COMPOUND, "nested", longsCond)));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(root,
                NBTCondition.create(NBTTagType.COMPOUND, "nested", wrongInts)));
    }

    @Test
    void notPresentOrDefaultHandlesMissingAndPopulatedLongArraySafely() {
        NBTCondition longArrCond = NBTCondition.create(NBTTagType.LONG_ARRAY, "arr", new long[0]);
        NBTTagCompound empty = new NBTTagCompound();
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(empty, longArrCond));

        NBTTagCompound withEmpty = new NBTTagCompound();
        withEmpty.setTag("arr", new NBTTagLongArray(new long[0]));
        assertTrue(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(withEmpty, longArrCond));

        NBTTagCompound populated = new NBTTagCompound();
        populated.setTag("arr", new NBTTagLongArray(new long[] { 7L }));
        assertFalse(NBTMatcher.NOT_PRESENT_OR_DEFAULT.evaluate(populated, longArrCond));
    }

    @Test
    void nbtConditionSupportsArrayDeepHashAnyNullSafetyAndListSymmetry() {
        NBTCondition b1 = NBTCondition.create(NBTTagType.BYTE_ARRAY, "b", new byte[] { 4, 5 });
        NBTCondition b2 = NBTCondition.create(NBTTagType.BYTE_ARRAY, "b", new byte[] { 4, 5 });
        NBTCondition l1 = NBTCondition.create(NBTTagType.LONG_ARRAY, "l", new long[] { 9L });
        NBTCondition l2 = NBTCondition.create(NBTTagType.LONG_ARRAY, "l", new long[] { 9L });
        assertEquals(b1, b2);
        assertEquals(b1.hashCode(), b2.hashCode());
        assertEquals(l1, l2);
        assertEquals(l1.hashCode(), l2.hashCode());

        NBTCondition nullCond = new NBTCondition(null, null, null);
        assertEquals(NBTCondition.ANY, nullCond);
        assertEquals(NBTCondition.ANY.hashCode(), nullCond.hashCode());
        assertNotEquals(NBTCondition.ANY, b1);

        ListNBTCondition listCond = ListNBTCondition.create(
                NBTTagType.INT, "items", Collections.singletonList(new NBTTagInt(1)));
        NBTCondition baseList = new NBTCondition(
                NBTTagType.LIST, "items", Collections.singletonList(new NBTTagInt(1)));
        assertFalse(baseList.equals(listCond));
        assertFalse(listCond.equals(baseList));
    }
}
