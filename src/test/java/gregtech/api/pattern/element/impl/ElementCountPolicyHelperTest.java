package gregtech.api.pattern.element.impl;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElementCountPolicyHelperTest {

    @Test
    void validateCountBoundsAndAbilityHelpers() {
        assertEquals(0, ElementCountPolicyHelper.normalizeMinCount(-5));
        assertEquals(3, ElementCountPolicyHelper.normalizeMinCount(3));
        ElementCountPolicyHelper.validateCountBounds(-2, -1, "test");
        ElementCountPolicyHelper.validateCountBounds(2, 5, "test");
        assertThrows(IllegalArgumentException.class,
                () -> ElementCountPolicyHelper.validateCountBounds(0, -2, "test"));
        assertThrows(IllegalArgumentException.class,
                () -> ElementCountPolicyHelper.validateCountBounds(4, 3, "test"));

        assertFalse(ElementCountPolicyHelper.hasLimit(0, -1));
        assertTrue(ElementCountPolicyHelper.hasLimit(1, -1));
        assertTrue(ElementCountPolicyHelper.hasLimit(0, 0));
        assertTrue(ElementCountPolicyHelper.isPreviewLimited(0, -1, 0, 2));
        assertTrue(ElementCountPolicyHelper.shouldDeclareSingleAbility(true, false));
        assertFalse(ElementCountPolicyHelper.shouldDeclareSingleAbility(false, true));
    }

    @Test
    void identityMatchAndContainsEqualsHandleNulls() {
        String a = new String("a");
        String aCopy = new String("a");
        assertEquals(-1, ElementCountPolicyHelper.indexOfIdentityMatch(null, new Object[]{a}));
        assertEquals(-1, ElementCountPolicyHelper.indexOfIdentityMatch(new Object[]{a}, null));
        assertEquals(-1, ElementCountPolicyHelper.indexOfIdentityMatch(new Object[]{a}, new Object[]{null, aCopy}));
        assertEquals(1, ElementCountPolicyHelper.indexOfIdentityMatch(new Object[]{a}, new Object[]{aCopy, a}));

        assertFalse(ElementCountPolicyHelper.containsEquals(null, "a"));
        assertFalse(ElementCountPolicyHelper.containsEquals(new Object[]{"a"}, null));
        assertTrue(ElementCountPolicyHelper.containsEquals(new Object[]{null, "a"}, aCopy));
        assertFalse(ElementCountPolicyHelper.containsEquals(new Object[]{"b"}, aCopy));
    }

    @Property(tries = 100)
    void normalizedBoundsSatisfyLimitInvariant(
            @ForAll @IntRange(min = -5, max = 10) int min,
            @ForAll @IntRange(min = -2, max = 15) int max) {
        int norm = ElementCountPolicyHelper.normalizeMinCount(min);
        assertTrue(norm >= 0);
        if (max < -1 || (max >= 0 && max < norm)) {
            assertThrows(IllegalArgumentException.class,
                    () -> ElementCountPolicyHelper.validateCountBounds(min, max, "p"));
        } else {
            ElementCountPolicyHelper.validateCountBounds(min, max, "p");
            assertEquals(norm > 0 || max >= 0, ElementCountPolicyHelper.hasLimit(norm, max));
        }
    }
}
