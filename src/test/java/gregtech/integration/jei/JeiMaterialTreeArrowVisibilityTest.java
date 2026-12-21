package gregtech.integration.jei;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiMaterialTreeArrowVisibilityTest {

    @Test
    void guardsNullShortListAndOutOfRangeArrowIndices() {
        List<Boolean> allTrue = new ArrayList<>(Collections.nCopies(29, Boolean.TRUE));
        List<Boolean> shortList = new ArrayList<>(Collections.nCopies(28, Boolean.TRUE));

        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(0, null));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(0, shortList));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(-1, allTrue));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(32, allTrue));
        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(0, allTrue));
    }

    @Test
    void verifiesNegatedArrowConditions() {
        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(2, flags(1, 7)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(2, flags(1, 5, 7)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(2, flags(1, 6, 7)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(2, flags(1)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(2, flags(7)));

        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(4, flags(1, 5)));
        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(4, flags(1, 6)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(4, flags(1, 4, 5)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(4, flags(5)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(4, flags(1)));

        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(11, flags(5, 12)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(11, flags(5, 8, 12)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(11, flags(12)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(11, flags(5)));
    }

    @Test
    void verifiesDisjunctiveArrowConditions() {
        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(6, flags(7, 5)));
        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(6, flags(7, 6)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(6, flags(5, 6)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(6, flags(7)));

        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(8, flags(9, 5)));
        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(8, flags(9, 6)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(8, flags(5, 6)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(8, flags(9)));

        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(23, flags(11, 15)));
        assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(23, flags(11, 16)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(23, flags(11)));
        assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(23, flags(15, 16)));
    }

    @Test
    void verifiesAllConjunctiveArrowsRangeZeroThroughFifteen() {
        int[][] pairs = {
                { 0, 0, 1 }, { 1, 1, 2 }, { 3, 1, 4 }, { 5, 4, 5 },
                { 7, 5, 8 }, { 9, 5, 10 }, { 10, 5, 11 }, { 12, 7, 11 },
                { 13, 8, 3 }, { 14, 8, 12 }, { 15, 9, 13 }
        };
        for (int[] spec : pairs) {
            assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(spec[0], flags(spec[1], spec[2])));
            assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(spec[0], flags(spec[1])));
            assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(spec[0], flags(spec[2])));
        }
    }

    @Test
    void verifiesAllConjunctiveArrowsRangeSixteenThroughThirtyOne() {
        int[][] pairs = {
                { 16, 9, 18 }, { 17, 9, 19 }, { 18, 9, 22 }, { 19, 9, 23 },
                { 20, 9, 25 }, { 21, 9, 26 }, { 22, 10, 14 }, { 24, 11, 19 },
                { 25, 11, 20 }, { 26, 11, 23 }, { 27, 11, 24 }, { 28, 11, 27 },
                { 29, 11, 28 }, { 30, 18, 17 }, { 31, 22, 21 }
        };
        for (int[] spec : pairs) {
            assertTrue(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(spec[0], flags(spec[1], spec[2])));
            assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(spec[0], flags(spec[1])));
            assertFalse(JeiCategoryLayoutHelper.isMaterialTreeArrowVisible(spec[0], flags(spec[2])));
        }
    }

    private static List<Boolean> flags(int... enabledIndices) {
        List<Boolean> list = new ArrayList<>(Collections.nCopies(29, Boolean.FALSE));
        for (int idx : enabledIndices) {
            list.set(idx, Boolean.TRUE);
        }
        return list;
    }
}
