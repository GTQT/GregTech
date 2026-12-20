package gregtech.api.pattern;

import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructurePlacementDecisionHelperTest {

    @Test
    void survivalSelectionAndChannelCandidateAndPreferredIndex() {
        assertTrue(StructurePlacementDecisionHelper.shouldUseSurvivalSelection(true, false, false));
        assertTrue(StructurePlacementDecisionHelper.shouldUseSurvivalSelection(false, true, false));
        assertFalse(StructurePlacementDecisionHelper.shouldUseSurvivalSelection(true, false, true));
        assertFalse(StructurePlacementDecisionHelper.shouldUseSurvivalSelection(false, false, false));

        assertEquals(1, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(
                3, "tier", Collections.singletonMap("tier", 2)));
        assertEquals(-1, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(
                3, "tier", Collections.singletonMap("tier", 0)));
        assertEquals(-1, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(
                3, "tier", Collections.singletonMap("tier", 4)));
        assertEquals(-1, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(0, "tier", null));
        assertEquals(-1, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(
                3, null, Collections.singletonMap("tier", 1)));
        assertEquals(-1, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(3, "tier", null));
        assertEquals(-1, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(
                3, "missing", Collections.singletonMap("tier", 1)));

        assertEquals(2, StructurePlacementDecisionHelper.selectPreferredIndex(2, 0));
        assertEquals(0, StructurePlacementDecisionHelper.selectPreferredIndex(-1, 0));
    }

    @Test
    void findRequiredPlaceableAndCreativeIndicesRespectPriorityAndNonEmpty() {
        assertEquals(1, StructurePlacementDecisionHelper.findRequiredIndex(
                3, 1, i -> i >= 1, i -> true));
        assertEquals(2, StructurePlacementDecisionHelper.findRequiredIndex(
                3, 1, i -> i >= 1, i -> i == 2));
        assertEquals(2, StructurePlacementDecisionHelper.findRequiredIndex(
                3, 9, i -> i == 2, i -> true));
        assertEquals(-1, StructurePlacementDecisionHelper.findRequiredIndex(
                3, -1, i -> i == 0, i -> false));

        assertEquals(2, StructurePlacementDecisionHelper.selectPlaceableIndex(3, 0, 2, i -> true));
        assertEquals(1, StructurePlacementDecisionHelper.selectPlaceableIndex(3, 1, 9, i -> i == 1));
        assertEquals(2, StructurePlacementDecisionHelper.selectPlaceableIndex(3, 9, -1, i -> i == 2));
        assertEquals(2, StructurePlacementDecisionHelper.selectPlaceableIndex(3, 0, -1, i -> i == 2));
        assertEquals(-1, StructurePlacementDecisionHelper.selectPlaceableIndex(3, -1, -1, i -> false));

        assertEquals(2, StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(
                3, 0, 2, i -> i == 2));
        assertEquals(1, StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(
                3, 1, 2, i -> i == 1));
        assertEquals(1, StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(
                3, 9, -1, i -> i == 1));
        assertEquals(0, StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(
                3, 1, 9, i -> i == 0));
        assertEquals(-1, StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(
                3, -1, -1, i -> false));
    }

    @Test
    void survivalChoiceEncodedFollowsRequiredPreferredInventoryThenExternal() {
        assertEquals(2, StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(
                3, 1, 0, true, i -> true, i -> i == 1, i -> i == 0));
        assertEquals(-2, StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(
                3, 1, 0, true, i -> true, i -> false, i -> i == 1));
        assertEquals(-1, StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(
                3, -1, 0, true, i -> true, i -> i == 2, i -> i == 0));
        assertEquals(3, StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(
                3, 9, 0, false, i -> i != 0, i -> i == 2, i -> i == 0));
        assertEquals(-2, StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(
                3, 0, -1, true, i -> i != 0, i -> false, i -> i == 1));
        assertEquals(StructurePlacementDecisionHelper.CHOICE_NONE,
                StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(
                        3, -1, -1, false, i -> true, i -> false, i -> true));
        assertEquals(StructurePlacementDecisionHelper.CHOICE_NONE,
                StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(
                        3, -1, 0, false, i -> i == 0, i -> false, i -> true));
    }

    @Test
    void boundaryIndicesAndFallbackSelectionKillBoundaryMutants() {
        assertEquals(1, StructurePlacementDecisionHelper.findRequiredIndex(3, 0, i -> i == 1, i -> true));
        assertEquals(0, StructurePlacementDecisionHelper.findRequiredIndex(3, 3, i -> i == 0, i -> true));
        assertEquals(-1, StructurePlacementDecisionHelper.findRequiredIndex(3, 0, i -> i == 0, i -> false));
        assertEquals(0, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(3, "c", Collections.singletonMap("c", 1)));
        assertEquals(2, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(3, "c", Collections.singletonMap("c", 3)));
        assertEquals(-1, StructurePlacementDecisionHelper.resolveChannelCandidateIndex(3, "c", Collections.singletonMap("c", 4)));
        assertEquals(0, StructurePlacementDecisionHelper.selectPreferredIndex(0, 2));
        assertEquals(2, StructurePlacementDecisionHelper.selectPlaceableIndex(3, 0, 2, i -> false));
        assertEquals(-1, StructurePlacementDecisionHelper.selectPlaceableIndex(3, 3, 3, i -> false));
        assertEquals(1, StructurePlacementDecisionHelper.selectPlaceableIndex(3, 0, -1, i -> i == 1));
        assertEquals(0, StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(3, 0, 0, i -> i == 0));
        assertEquals(2, StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(3, 3, 3, i -> i == 2));
        assertEquals(1, StructurePlacementDecisionHelper.selectCreativeOrRepresentativeIndex(3, 0, -1, i -> i == 1));
        assertEquals(-3, StructurePlacementDecisionHelper.selectSurvivalChoiceEncoded(3, -1, -1, true, i -> i == 2, i -> false, i -> i == 2));
    }
}
