package gregtech.api.creativetab;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BaseCreativeTabHelperTest {

    @Test
    void resolveBackgroundAndValidIconPreserveExpectedValuesWithoutFallback() {
        assertEquals(BaseCreativeTabHelper.SEARCH_BAR_BACKGROUND,
                BaseCreativeTabHelper.resolveBackgroundImageName(true));
        assertEquals("item_search.png", BaseCreativeTabHelper.resolveBackgroundImageName(true));
        assertNull(BaseCreativeTabHelper.resolveBackgroundImageName(false));

        AtomicInteger fallbackCalls = new AtomicInteger();
        List<String> errors = new ArrayList<>();
        String icon = BaseCreativeTabHelper.resolveIcon(
                () -> "wrench",
                String::isEmpty,
                () -> {
                    fallbackCalls.incrementAndGet();
                    return "stone";
                },
                errors::add,
                "gregtech.tools");
        assertEquals("wrench", icon);
        assertEquals(0, fallbackCalls.get());
        assertTrue(errors.isEmpty());
    }

    @Test
    void resolveIconFallsBackAndLogsWhenSupplierOrReturnedStackIsNull() {
        List<String> errors = new ArrayList<>();

        String fromNullSupplier = BaseCreativeTabHelper.resolveIcon(
                null, String::isEmpty, () -> "stone", errors::add, "tab.null_supplier");
        assertEquals("stone", fromNullSupplier);
        assertEquals(1, errors.size());
        assertEquals("Icon supplier was null for CreativeTab tab.null_supplier", errors.get(0));

        String fromNullStack = BaseCreativeTabHelper.resolveIcon(
                () -> null, String::isEmpty, () -> "stone", errors::add, "tab.null_stack");
        assertEquals("stone", fromNullStack);
        assertEquals(2, errors.size());
        assertEquals("Icon supplier return null for CreativeTab tab.null_stack", errors.get(1));
    }

    @Test
    void resolveIconFallsBackAndLogsWhenSuppliedIconIsEmpty() {
        List<String> errors = new ArrayList<>();

        String fromEmpty = BaseCreativeTabHelper.resolveIcon(
                () -> "", String::isEmpty, () -> "stone", errors::add, "tab.empty");

        assertEquals("stone", fromEmpty);
        assertEquals(1, errors.size());
        assertEquals("Icon built from iconSupplied is EMPTY for CreativeTab tab.empty", errors.get(0));
    }
}
