package gregtech.api.metatileentity.multiblock;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbilityInstancesAndAbilityTest {

    @Test
    void emptySingletonRejectsEverythingAndCastsToEmptyList() {
        MultiblockAbility<String> strings = MultiblockAbility.ability("TestEmptyStr", String.class);
        assertFalse(AbilityInstances.EMPTY.isKey(strings));
        assertFalse(AbilityInstances.EMPTY.canAdd("value"));
        assertFalse(AbilityInstances.EMPTY.add("value"));
        assertEquals(0, AbilityInstances.EMPTY.size());
        assertTrue(AbilityInstances.EMPTY.cast().isEmpty());
    }

    @Test
    void addHandlesSingleIterableDuplicateAndWrongType() {
        MultiblockAbility<String> strings = MultiblockAbility.ability("TestStr", String.class);
        AbilityInstances instances = new AbilityInstances(strings);

        assertTrue(instances.isKey(strings));
        assertFalse(instances.isKey(MultiblockAbility.ability("other", Integer.class)));
        assertTrue(instances.add("a"));
        assertFalse(instances.add("a"));
        assertTrue(instances.add(Arrays.asList("a", "b", "c")));
        assertFalse(instances.add(Collections.singletonList(123)));
        assertFalse(instances.add(42));
        assertEquals(Arrays.asList("a", "b", "c"), instances.cast());
    }

    @Test
    void setReplacesUniqueValidAndRejectsDuplicateOrWrongType() {
        MultiblockAbility<String> strings = MultiblockAbility.ability("TestSet", String.class);
        AbilityInstances instances = new AbilityInstances(strings);
        instances.add("first");
        instances.add("second");

        assertNull(instances.set(0, 999));
        assertNull(instances.set(0, "second"));
        assertEquals("first", instances.set(0, "updated"));
        assertEquals("updated", instances.get(0));
        assertEquals("second", instances.remove(1));
        assertEquals(1, instances.size());
        assertTrue(instances.toString().contains("testset"));
        assertTrue(instances.toString().contains("updated"));
    }

    @Test
    void multiblockAbilityLowercasesChecksTypeAndCastsOrThrows() {
        MultiblockAbility<CharSequence> chars = MultiblockAbility.ability("MixedName", CharSequence.class);
        MultiblockAbility<Integer> ints = MultiblockAbility.ability("Ints", Integer.class);
        AbilityInstances instances = new AbilityInstances(chars);
        instances.add("hello");

        assertEquals("mixedname", chars.toString());
        assertTrue(chars.checkType("abc"));
        assertFalse(chars.checkType(123));
        List<CharSequence> cast = chars.castList(instances);
        assertSame(instances, cast);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> ints.castList(instances));
        assertTrue(ex.getMessage().contains("Integer"));
    }

    @Test
    void registerMultiblockAbilityAddsAndRestoresRegistry() {
        MultiblockAbility<String> temp = MultiblockAbility.ability("TempRegCheck", String.class);
        try {
            assertFalse(MultiblockAbility.REGISTRY.containsKey(temp));
            MultiblockAbility.registerMultiblockAbility(temp, null);
            MultiblockAbility.registerMultiblockAbility(temp, null);
            assertEquals(2, MultiblockAbility.REGISTRY.get(temp).size());
        } finally {
            MultiblockAbility.REGISTRY.remove(temp);
        }
    }
}
