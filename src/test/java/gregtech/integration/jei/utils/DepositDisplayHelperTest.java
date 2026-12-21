package gregtech.integration.jei.utils;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DepositDisplayHelperTest {

    @Test
    void formatsDimensionTokensAndWrapsLinesAcrossPageWidth() {
        assertEquals("0 (Overworld), ", DepositDisplayHelper.formatDimensionToken(0, "Overworld", false));
        assertEquals("-1 (Nether)", DepositDisplayHelper.formatDimensionToken(-1, "Nether", true));
        assertEquals("7, ", DepositDisplayHelper.formatDimensionToken(7, null, false));
        assertEquals("7", DepositDisplayHelper.formatDimensionToken(7, null, true));

        assertTrue(DepositDisplayHelper.layoutDimensionLines(null, id -> null, String::length,
                5, 10, 20, 40, 12).isEmpty());
        assertTrue(DepositDisplayHelper.layoutDimensionLines(new int[0], id -> null, String::length,
                5, 10, 20, 40, 12).isEmpty());

        List<DepositDisplayHelper.PositionedLabel> labels = DepositDisplayHelper.layoutDimensionLines(
                new int[] { 0, 1, 2 },
                id -> id == 0 ? "OW" : null,
                s -> s.length() * 5,
                4, 10, 10, 50, 12);
        assertEquals(3, labels.size());
        assertEquals("0 (OW), ", labels.get(0).text);
        assertEquals(10, labels.get(0).x);
        assertEquals(10, labels.get(0).y);
        assertEquals("1, ", labels.get(1).text);
        assertEquals(4, labels.get(1).x);
        assertEquals(22, labels.get(1).y);
        assertEquals("2", labels.get(2).text);
        assertEquals(19, labels.get(2).x);
        assertEquals(22, labels.get(2).y);
    }

    @Test
    void evaluatesBiomeModifiersAndSubtypeFormatting() {
        assertFalse(DepositDisplayHelper.isBiomeModified(0));
        assertTrue(DepositDisplayHelper.isBiomeModified(10));
        assertTrue(DepositDisplayHelper.isBiomeModified(-5));
        assertEquals(35, DepositDisplayHelper.computeModifiedBiomeWeight(40, -5));
        assertTrue(DepositDisplayHelper.isBiomeNoSpawn(0));
        assertTrue(DepositDisplayHelper.isBiomeNoSpawn(-3));
        assertFalse(DepositDisplayHelper.isBiomeNoSpawn(1));

        assertEquals("12;extra", DepositDisplayHelper.formatSubtypeKey(12, "extra"));
        assertEquals("0;", DepositDisplayHelper.formatSubtypeKey(0, null));
        assertEquals("5;", DepositDisplayHelper.formatSubtypeKey(5, ""));
    }

    @Test
    void stripsTrailingSlotCountAndVoltageOnlyWhenBothSegmentsMatch() {
        assertEquals("huge_item_bus.import",
                DepositDisplayHelper.stripTrailingSlotCountAndVoltage("huge_item_bus.import.lv.4",
                        s -> "lv".equals(s) || "mv".equals(s)));
        assertEquals("single",
                DepositDisplayHelper.stripTrailingSlotCountAndVoltage("single", s -> true));
        assertEquals(".4",
                DepositDisplayHelper.stripTrailingSlotCountAndVoltage(".4", s -> true));
        assertEquals("machine.lv.abc",
                DepositDisplayHelper.stripTrailingSlotCountAndVoltage("machine.lv.abc", s -> true));
        assertEquals("lv.4",
                DepositDisplayHelper.stripTrailingSlotCountAndVoltage("lv.4", s -> true));
        assertEquals("machine.other.4",
                DepositDisplayHelper.stripTrailingSlotCountAndVoltage("machine.other.4", "lv"::equals));
        assertEquals("machine.lv.",
                DepositDisplayHelper.stripTrailingSlotCountAndVoltage("machine.lv.", "lv"::equals));

        assertFalse(DepositDisplayHelper.isAllDigits(""));
        assertTrue(DepositDisplayHelper.isAllDigits("0123456789"));
        assertFalse(DepositDisplayHelper.isAllDigits("12a"));
        assertFalse(DepositDisplayHelper.isAllDigits("/"));
        assertFalse(DepositDisplayHelper.isAllDigits(":"));
    }

    @Test
    void performsInclusiveRectAndInteractableTextHitTests() {
        assertTrue(DepositDisplayHelper.isWithinInclusiveRect(10, 20, 10, 20, 30, 15));
        assertTrue(DepositDisplayHelper.isWithinInclusiveRect(40, 35, 10, 20, 30, 15));
        assertFalse(DepositDisplayHelper.isWithinInclusiveRect(9, 25, 10, 20, 30, 15));
        assertFalse(DepositDisplayHelper.isWithinInclusiveRect(41, 25, 10, 20, 30, 15));
        assertFalse(DepositDisplayHelper.isWithinInclusiveRect(20, 19, 10, 20, 30, 15));
        assertFalse(DepositDisplayHelper.isWithinInclusiveRect(20, 36, 10, 20, 30, 15));

        assertEquals(15, DepositDisplayHelper.computeInteractableTextX(15, 40, false, 176));
        assertEquals(121, DepositDisplayHelper.computeInteractableTextX(15, 40, true, 176));

        assertTrue(DepositDisplayHelper.isHoveringInteractableText(15, 30, 15, 30, 40, false, 176));
        assertTrue(DepositDisplayHelper.isHoveringInteractableText(55, 40, 15, 30, 40, false, 176));
        assertFalse(DepositDisplayHelper.isHoveringInteractableText(14, 35, 15, 30, 40, false, 176));
        assertFalse(DepositDisplayHelper.isHoveringInteractableText(56, 35, 15, 30, 40, false, 176));
        assertFalse(DepositDisplayHelper.isHoveringInteractableText(30, 29, 15, 30, 40, false, 176));
        assertFalse(DepositDisplayHelper.isHoveringInteractableText(30, 41, 15, 30, 40, false, 176));

        assertTrue(DepositDisplayHelper.isHoveringInteractableText(121, 35, 15, 30, 40, true, 176));
        assertTrue(DepositDisplayHelper.isHoveringInteractableText(161, 35, 15, 30, 40, true, 176));
        assertFalse(DepositDisplayHelper.isHoveringInteractableText(120, 35, 15, 30, 40, true, 176));
        assertFalse(DepositDisplayHelper.isHoveringInteractableText(162, 35, 15, 30, 40, true, 176));
    }

    @Property
    void dimensionLayoutPreservesCountAndMonotonicY(
            @ForAll List<@IntRange(min = -5, max = 50) Integer> ids,
            @ForAll @IntRange(min = 20, max = 200) int pageWidth) {
        int[] raw = ids.stream().mapToInt(Integer::intValue).toArray();
        List<DepositDisplayHelper.PositionedLabel> labels = DepositDisplayHelper.layoutDimensionLines(
                raw, id -> "D" + id, s -> s.length() * 6, 4, 10, 12, pageWidth, 10);
        assertEquals(raw.length, labels.size());
        int prevY = 10;
        for (DepositDisplayHelper.PositionedLabel label : labels) {
            assertTrue(label.y >= prevY);
            prevY = label.y;
        }
    }
}
