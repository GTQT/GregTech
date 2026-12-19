package gregtech.api.recipes.ingredients.nbtmatch;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLongArray;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NBTMatcherEqualityAndConditionTest {

    private static NBTTagCompound sampleTag() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("i", 42);
        tag.setBoolean("b", true);
        tag.setByteArray("ba", new byte[] { 1, 2 });
        tag.setString("s", "ok");
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagInt(7));
        tag.setTag("l", list);
        NBTTagCompound inner = new NBTTagCompound();
        inner.setString("sub", "val");
        tag.setTag("c", inner);
        tag.setIntArray("ia", new int[] { 8, 9 });
        tag.setTag("la", new NBTTagLongArray(new long[] { 11L }));
        return tag;
    }

    @Test
    void equalToMatchesAndRejectsEveryTagType() {
        NBTTagCompound tag = sampleTag();
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, null));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.ANY));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "miss", 1)));

        assertTrue(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "i", 42)));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "i", 43)));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "i", "x")));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BOOLEAN, "b", true)));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BOOLEAN, "b", false)));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", new byte[] { 1, 2 })));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", new byte[] { 1 })));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.STRING, "s", "ok")));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.STRING, "s", "no")));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(tag, ListNBTCondition.create(NBTTagType.INT, "l", Collections.singletonList(new NBTTagInt(7)))));
        assertFalse(NBTMatcher.EQUAL_TO.evaluate(tag, new NBTCondition(NBTTagType.LIST, "l", Collections.emptyList())));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.COMPOUND, "c", tag.getCompoundTag("c"))));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT_ARRAY, "ia", new int[] { 8, 9 })));
        assertTrue(NBTMatcher.EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.LONG_ARRAY, "la", new long[] { 11L })));
    }

    @Test
    void recursiveEqualToMatchesNestedConditionAndAllTagTypes() {
        NBTTagCompound tag = sampleTag();
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, null));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.ANY));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "i", 42)));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT, "i", 99)));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BOOLEAN, "b", true)));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.BYTE_ARRAY, "ba", new byte[] { 1, 2 })));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.STRING, "s", "ok")));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, ListNBTCondition.create(NBTTagType.INT, "l", Collections.singletonList(new NBTTagInt(7)))));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, new NBTCondition(NBTTagType.LIST, "l", Collections.emptyList())));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.COMPOUND, "c", tag.getCompoundTag("c"))));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.COMPOUND, "c", NBTCondition.create(NBTTagType.STRING, "sub", "val"))));
        assertFalse(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.COMPOUND, "c", NBTCondition.create(NBTTagType.STRING, "sub", "no"))));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.INT_ARRAY, "ia", new int[] { 8, 9 })));
        assertTrue(NBTMatcher.RECURSIVE_EQUAL_TO.evaluate(tag, NBTCondition.create(NBTTagType.LONG_ARRAY, "la", new long[] { 11L })));
    }

    @Test
    void nbtConditionAndListConditionContracts() {
        assertThrows(IllegalArgumentException.class,
                () -> NBTCondition.create(NBTTagType.LIST, "l", Collections.emptyList()));

        NBTCondition arr1 = NBTCondition.create(NBTTagType.INT_ARRAY, "ia", new int[] { 1, 2 });
        NBTCondition arr2 = NBTCondition.create(NBTTagType.INT_ARRAY, "ia", new int[] { 1, 2 });
        NBTCondition objArr1 = new NBTCondition(NBTTagType.STRING, "oa", new String[] { "a", "b" });
        NBTCondition objArr2 = new NBTCondition(NBTTagType.STRING, "oa", new String[] { "a", "b" });
        assertEquals(arr1, arr1);
        assertEquals(arr1, arr2);
        assertEquals(arr1.hashCode(), arr2.hashCode());
        assertEquals(objArr1, objArr2);
        assertEquals(objArr1.hashCode(), objArr2.hashCode());
        assertNotEquals(arr1, null);
        assertNotEquals(arr1, "other");
        assertTrue(NBTCondition.create(NBTTagType.INT, "k", 5).toString().equals("k: 5"));

        ListNBTCondition l1 = ListNBTCondition.create(NBTTagType.INT, "l", Collections.singletonList(new NBTTagInt(1)));
        ListNBTCondition l2 = ListNBTCondition.create(NBTTagType.INT, "l", Collections.singletonList(new NBTTagInt(1)));
        ListNBTCondition lNull = ListNBTCondition.create(null, "l", Collections.singletonList(new NBTTagInt(1)));
        assertEquals(l1, l1);
        assertEquals(l1, l2);
        assertEquals(l1.hashCode(), l2.hashCode());
        assertNotEquals(l1, lNull);
        assertNotEquals(l1, null);
        assertNotEquals(l1, "other");
        assertTrue(l1.toString().contains("type INT"));
    }
}
