package gregtech.api.unification.stack;

import gregtech.api.GTValues;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemVariantMapTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void cleanup() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void emptyVariantMapRejectsAllQueries() {
        ItemVariantMap<String> empty = ItemVariantMap.empty();
        assertTrue(empty.isEmpty());
        assertFalse(empty.hasNonWildcardEntry());
        assertFalse(empty.hasWildcardEntry());
        assertFalse(empty.has((short) 0));
        assertNull(empty.get((short) 0));
        assertEquals("EmptyEntry", empty.toString());
    }

    @Test
    void singleItemVariantMapSharesEntryAcrossAllMetadata() {
        SingleItemVariantMap<String> map = new SingleItemVariantMap<>();
        assertFalse(map.has());
        assertTrue(map.isEmpty());
        assertNull(map.getEntry());
        assertNull(map.put((short) 2, "shared"));
        assertTrue(map.has());
        assertTrue(map.hasNonWildcardEntry());
        assertTrue(map.has((short) 99));
        assertEquals("shared", map.get((short) 0));
        assertEquals("shared", map.getEntry());
        assertTrue(map.toString().contains("shared"));
        assertEquals("shared", map.put((short) 5, null));
        assertFalse(map.has());
        map.put("again");
        map.clear();
        assertTrue(map.isEmpty());
    }

    @Test
    void multiItemVariantMapSeparatesMetadataAndWildcard() {
        MultiItemVariantMap<String> map = new MultiItemVariantMap<>();
        ItemStack meta1 = new ItemStack(Items.DYE, 1, 1);
        assertTrue(map.isEmpty());
        assertFalse(map.has((short) 1));
        assertNull(map.put((short) 1, null));
        assertNull(map.put(GTValues.W, "wildOnly"));
        assertTrue(map.toString().contains("*=wildOnly"));
        assertNull(map.put(meta1, "red"));
        assertNull(map.put((short) 2, "green"));
        assertEquals("wildOnly", map.put(GTValues.W, "wild"));
        assertTrue(map.hasNonWildcardEntry() && map.hasWildcardEntry() && map.has(meta1));
        assertEquals("red", map.get(meta1));
        assertEquals("wild", map.get(GTValues.W));
        assertTrue(map.toString().contains("1=red") && map.toString().contains("2=green") && map.toString().contains("*=wild"));
        assertEquals("red", map.put((short) 1, null));
        assertFalse(map.has((short) 1));
        map.clear();
        assertTrue(map.isEmpty());
        assertNull(map.get((short) 2));
    }

    @Test
    void unmodifiableSetViewPreventsMutationAndDelegatesQueries() {
        MultiItemVariantMap<Set<String>> backing = new MultiItemVariantMap<>();
        backing.put((short) 0, new HashSet<>(Arrays.asList("a", "b")));
        backing.put(GTValues.W, Collections.singleton("w"));
        ItemVariantMap<Set<String>> view = ItemVariantMap.unmodifiableSetView(backing);
        assertFalse(view.isEmpty());
        assertTrue(view.hasNonWildcardEntry());
        assertTrue(view.hasWildcardEntry());
        assertTrue(view.has((short) 0));
        assertFalse(view.has((short) 9));
        assertNull(view.get((short) 9));
        Set<String> read = view.get((short) 0);
        assertNotNull(read);
        assertThrows(UnsupportedOperationException.class, () -> read.add("c"));
        assertEquals(backing.toString(), view.toString());
        ItemVariantMap<Set<String>> emptyView = ItemVariantMap.unmodifiableSetView(new MultiItemVariantMap<>());
        assertTrue(emptyView.isEmpty() && !emptyView.hasNonWildcardEntry() && !emptyView.hasWildcardEntry());
    }

    @Test
    void itemAndMetadataSupportsWildcardConversionAndValueEquality() {
        ItemAndMetadata meta = new ItemAndMetadata(new ItemStack(Items.DYE, 3, 4));
        ItemAndMetadata same = new ItemAndMetadata(Items.DYE, 4);
        ItemAndMetadata diff = new ItemAndMetadata(Items.DYE, 5);
        assertEquals(meta, same);
        assertEquals(meta.hashCode(), same.hashCode());
        assertNotEquals(meta, diff);
        assertNotEquals(meta, "other");
        assertFalse(meta.isWildcard());
        ItemAndMetadata wild = meta.toWildcard();
        assertTrue(wild.isWildcard());
        assertSame(wild, wild.toWildcard());
        assertEquals(1, meta.toItemStack().getCount());
        assertEquals(7, meta.toItemStack(7).getCount());
        assertEquals(4, meta.toItemStack().getItemDamage());
        assertNotNull(meta.toString());
    }
}
