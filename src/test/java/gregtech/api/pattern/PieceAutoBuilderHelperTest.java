package gregtech.api.pattern;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PieceAutoBuilderHelperTest {

    @Test
    void editReplaceQuotaAndHintActionRules() {
        assertTrue(PieceAutoBuilderHelper.canEditBuildCell(true, true, false, () -> false));
        assertFalse(PieceAutoBuilderHelper.canEditBuildCell(false, true, true, () -> true));
        assertFalse(PieceAutoBuilderHelper.canEditBuildCell(false, false, false, () -> true));
        assertTrue(PieceAutoBuilderHelper.canEditBuildCell(false, false, true, () -> true));

        assertTrue(PieceAutoBuilderHelper.canReplaceBuildTarget(true, false, true, true, true, false));
        assertFalse(PieceAutoBuilderHelper.canReplaceBuildTarget(false, false, false, false, false, true));
        assertFalse(PieceAutoBuilderHelper.canReplaceBuildTarget(false, true, true, false, false, true));
        assertFalse(PieceAutoBuilderHelper.canReplaceBuildTarget(false, true, false, true, false, true));
        assertFalse(PieceAutoBuilderHelper.canReplaceBuildTarget(false, true, false, false, true, true));
        assertFalse(PieceAutoBuilderHelper.canReplaceBuildTarget(false, true, false, false, false, false));
        assertTrue(PieceAutoBuilderHelper.canReplaceBuildTarget(false, true, false, false, false, true));

        assertFalse(PieceAutoBuilderHelper.isQuotaReached(5, -1));
        assertTrue(PieceAutoBuilderHelper.isQuotaReached(0, 0));
        assertTrue(PieceAutoBuilderHelper.isEligibleInPass4(0, 1, 0, 1));
        assertFalse(PieceAutoBuilderHelper.isEligibleInPass4(0, 0, 0, -1));
        assertFalse(PieceAutoBuilderHelper.isEligibleInPass4(0, 1, 1, 1));

        assertEquals(PieceAutoBuilderHelper.HINT_TRIGGER_HANDLED,
                PieceAutoBuilderHelper.resolveHintAction(false, false));
        assertEquals(PieceAutoBuilderHelper.HINT_CONTEXT_FALLBACK,
                PieceAutoBuilderHelper.resolveHintAction(true, false));
        assertEquals(PieceAutoBuilderHelper.HINT_DONE,
                PieceAutoBuilderHelper.resolveHintAction(true, true));
    }

    @Test
    void selectExplicitLimitedGroupChecksAllPassesAndCrossCaps() {
        assertEquals(-1, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                1, new int[]{1}, new int[]{1}, new int[]{0}, new int[]{1}, new int[]{-1},
                new int[]{0}, new int[]{1}, i -> true));
        assertEquals(0, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                1, new int[]{2}, new int[]{2}, new int[]{0}, new int[]{-1}, new int[]{-1},
                new int[]{1}, new int[]{0}, i -> true));
        assertEquals(-1, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                3, new int[]{2, 2, 2}, new int[]{2, 1, -1}, new int[]{0, 0, 0}, new int[]{-1, -1, -1},
                new int[]{-1, -1, -1}, new int[]{2, 1, 0}, new int[]{0, 0, 0}, i -> false));
        assertEquals(1, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                2, new int[]{0, 0}, new int[]{-1, -1}, new int[]{0, 2}, new int[]{-1, 2}, new int[]{-1, -1},
                new int[]{0, 0}, new int[]{0, 1}, i -> true));
        assertEquals(-1, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                3, new int[]{0, 0, 0}, new int[]{-1, 0, -1}, new int[]{2, 2, 2}, new int[]{1, -1, -1},
                new int[]{-1, -1, -1}, new int[]{0, 0, 0}, new int[]{1, 0, 0}, i -> false));
        assertEquals(-1, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                2, new int[]{0, 0}, new int[]{-1, -1}, new int[]{1, 0}, new int[]{-1, -1}, new int[]{-1, -1},
                new int[]{1, 0}, new int[]{1, 0}, i -> true));
        assertEquals(0, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                1, new int[]{0}, new int[]{-1}, new int[]{0}, new int[]{-1}, new int[]{2},
                new int[]{0}, new int[]{1}, i -> true));
        assertEquals(-1, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                3, new int[]{0, 0, 0}, new int[]{-1, -1, 0}, new int[]{0, 0, 0}, new int[]{-1, 1, -1},
                new int[]{2, 2, 2}, new int[]{0, 0, 0}, new int[]{2, 1, 0}, i -> false));
        assertEquals(-1, PieceAutoBuilderHelper.selectExplicitLimitedGroup(
                1, new int[]{0}, new int[]{-1}, new int[]{0}, new int[]{-1}, new int[]{2},
                new int[]{0}, new int[]{1}, i -> false));
    }

    @Test
    void partitionOrientationChannelValuesAndToolingPlan() {
        int[] kept = PieceAutoBuilderHelper.partitionNonHatch(
                new boolean[]{true, false, false, false},
                new boolean[]{false, true, false, false});
        assertArrayEquals(new int[]{2, 3}, kept);
        assertEquals(1, PieceAutoBuilderHelper.remapPreferredIndex(3, kept));
        assertEquals(-1, PieceAutoBuilderHelper.remapPreferredIndex(1, kept));
        assertEquals(-1, PieceAutoBuilderHelper.remapPreferredIndex(-1, kept));

        assertEquals(2, PieceAutoBuilderHelper.selectOrientationFacing(4, i -> i == 2, i -> i == 0));
        assertEquals(1, PieceAutoBuilderHelper.selectOrientationFacing(4, i -> false, i -> i == 1));
        assertEquals(-1, PieceAutoBuilderHelper.selectOrientationFacing(4, i -> false, i -> false));

        Map<String, Integer> channels = PieceAutoBuilderHelper.buildTierChannelValues(
                new int[]{1, 1, 1}, new int[]{1, 3, 2}, new String[]{"fixed", "var", null}, 2);
        assertEquals(Collections.singletonMap("var", 2), channels);
        assertTrue(PieceAutoBuilderHelper.buildTierChannelValues(new int[]{1}, new int[]{2}, new String[]{"v"}, 0).isEmpty());

        assertArrayEquals(new int[]{1, 3}, PieceAutoBuilderHelper.planActiveToolingPieces(
                3, i -> i == 2, i -> i));
    }
}
