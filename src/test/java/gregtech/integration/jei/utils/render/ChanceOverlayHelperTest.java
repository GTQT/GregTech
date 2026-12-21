package gregtech.integration.jei.utils.render;

import gregtech.api.recipes.chance.output.ChancedOutputLogic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChanceOverlayHelperTest {

    @Test
    void formatsChanceBadgeForAllLogicsAndBoostCombinations() {
        assertNull(ChanceOverlayHelper.formatChanceBadge(-1, 0, ChancedOutputLogic.OR));
        assertNull(ChanceOverlayHelper.formatChanceBadge(-500, 100, ChancedOutputLogic.XOR));
        assertEquals("0%", ChanceOverlayHelper.formatChanceBadge(0, 0, null));
        assertEquals("25%", ChanceOverlayHelper.formatChanceBadge(2500, 0, ChancedOutputLogic.NONE));
        assertEquals("25%", ChanceOverlayHelper.formatChanceBadge(2500, 0, ChancedOutputLogic.OR));
        assertEquals("25%+", ChanceOverlayHelper.formatChanceBadge(2500, 500, ChancedOutputLogic.OR));
        assertEquals("25%+", ChanceOverlayHelper.formatChanceBadge(2500, 500, ChancedOutputLogic.NONE));
        assertEquals("25%+", ChanceOverlayHelper.formatChanceBadge(2500, 500, null));
        assertEquals("25%*", ChanceOverlayHelper.formatChanceBadge(2500, 0, ChancedOutputLogic.XOR));
        assertEquals("25%*", ChanceOverlayHelper.formatChanceBadge(2500, 500, ChancedOutputLogic.AND));
    }

    @Test
    void formatsOverlayBadgePrioritizingChanceOverNotConsumed() {
        assertEquals("10%+", ChanceOverlayHelper.formatOverlayBadge(1000, 250, ChancedOutputLogic.OR, true));
        assertEquals("10%*", ChanceOverlayHelper.formatOverlayBadge(1000, 0, ChancedOutputLogic.XOR, false));
        assertEquals("NC", ChanceOverlayHelper.formatOverlayBadge(-1, 0, null, true));
        assertNull(ChanceOverlayHelper.formatOverlayBadge(-1, 0, null, false));
    }

    @Test
    void computesScaledOverlayCoordinatesDeterministically() {
        assertEquals(31, ChanceOverlayHelper.computeOverlayRightX(0, 0));
        assertEquals(41, ChanceOverlayHelper.computeOverlayRightX(10, 10));
        assertEquals(2, ChanceOverlayHelper.computeTopOverlayY(0));
        assertEquals(22, ChanceOverlayHelper.computeTopOverlayY(10));
        assertEquals(22, ChanceOverlayHelper.computeBottomOverlayY(0));
        assertEquals(42, ChanceOverlayHelper.computeBottomOverlayY(10));
    }
}
