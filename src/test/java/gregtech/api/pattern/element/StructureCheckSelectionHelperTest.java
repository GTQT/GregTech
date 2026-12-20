package gregtech.api.pattern.element;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class StructureCheckSelectionHelperTest {

    @Test
    void flipStatesToTryRespectsAllowsFlipAndRequestedOrientation() {
        assertArrayEquals(new boolean[]{false}, StructureCheckSelectionHelper.flipStatesToTry(false, false));
        assertArrayEquals(new boolean[]{true}, StructureCheckSelectionHelper.flipStatesToTry(false, true));
        assertArrayEquals(new boolean[]{false, true}, StructureCheckSelectionHelper.flipStatesToTry(true, false));
        assertArrayEquals(new boolean[]{true, false}, StructureCheckSelectionHelper.flipStatesToTry(true, true));
    }

    @Test
    void activePieceDepthAndDeferredFailureClassification() {
        assertEquals(0, StructureCheckSelectionHelper.activePieceDepth(-1));
        assertEquals(1, StructureCheckSelectionHelper.activePieceDepth(0));
        assertEquals(4, StructureCheckSelectionHelper.activePieceDepth(3));

        assertEquals(StructureCheckSelectionHelper.DEFERRED_NONE,
                StructureCheckSelectionHelper.classifyDeferredFailureCode(true, true));
        assertEquals(StructureCheckSelectionHelper.DEFERRED_MISSING_ABILITY,
                StructureCheckSelectionHelper.classifyDeferredFailureCode(false, true));
        assertEquals(StructureCheckSelectionHelper.DEFERRED_COUNT_LIMIT,
                StructureCheckSelectionHelper.classifyDeferredFailureCode(false, false));

        assertEquals("", StructureCheckSelectionHelper.resolveDeferredFailureMessage(
                StructureCheckSelectionHelper.DEFERRED_NONE, "ignored"));
        assertEquals("Missing required multiblock abilities",
                StructureCheckSelectionHelper.resolveDeferredFailureMessage(
                        StructureCheckSelectionHelper.DEFERRED_MISSING_ABILITY, "ignored"));
        assertEquals("Structure-wide validation failed",
                StructureCheckSelectionHelper.resolveDeferredFailureMessage(
                        StructureCheckSelectionHelper.DEFERRED_COUNT_LIMIT, ""));
        assertEquals("Too many hatches",
                StructureCheckSelectionHelper.resolveDeferredFailureMessage(
                        StructureCheckSelectionHelper.DEFERRED_COUNT_LIMIT, "Too many hatches"));
    }
}
