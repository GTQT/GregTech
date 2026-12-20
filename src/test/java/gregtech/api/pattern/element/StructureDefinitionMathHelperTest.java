package gregtech.api.pattern.element;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StructureDefinitionMathHelperTest {

    @Test
    void abilityRangeAndAddAbilityLimitsHandleUnboundedAndOverflow() {
        StructureDefinitionMathHelper.validateAbilityRange(0, -1);
        StructureDefinitionMathHelper.validateAbilityRange(1, 3);
        assertThrows(IllegalArgumentException.class, () -> StructureDefinitionMathHelper.validateAbilityRange(-1, 2));
        assertThrows(IllegalArgumentException.class, () -> StructureDefinitionMathHelper.validateAbilityRange(0, -2));
        assertThrows(IllegalArgumentException.class, () -> StructureDefinitionMathHelper.validateAbilityRange(3, 2));

        assertArrayEquals(new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE},
                StructureDefinitionMathHelper.addAbilityLimits(
                        new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE}, new int[]{5, 5}));
        assertArrayEquals(new int[]{3, -1},
                StructureDefinitionMathHelper.addAbilityLimits(new int[]{1, 4}, new int[]{2, -1}));
        assertArrayEquals(new int[]{3, -1},
                StructureDefinitionMathHelper.addAbilityLimits(new int[]{1, -1}, new int[]{2, 4}));
    }

    @Test
    void unpackFlatRangesAndAnchorStepValidateInputs() {
        int[][] unpacked = StructureDefinitionMathHelper.unpackFlatRanges(new int[]{1, 3, 0, 2});
        assertArrayEquals(new int[]{1, 3}, unpacked[0]);
        assertArrayEquals(new int[]{0, 2}, unpacked[1]);
        assertThrows(IllegalArgumentException.class,
                () -> StructureDefinitionMathHelper.unpackFlatRanges(new int[]{1, 2, 3}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureDefinitionMathHelper.unpackFlatRanges(new int[]{-1, 2}));
        assertThrows(IllegalArgumentException.class,
                () -> StructureDefinitionMathHelper.unpackFlatRanges(new int[]{3, 2}));

        int[] input = new int[]{1, 2, 3};
        int[] copy = StructureDefinitionMathHelper.validateAnchorStep(input);
        input[0] = 99;
        assertArrayEquals(new int[]{1, 2, 3}, copy);
        assertThrows(IllegalArgumentException.class, () -> StructureDefinitionMathHelper.validateAnchorStep(null));
        assertThrows(IllegalArgumentException.class,
                () -> StructureDefinitionMathHelper.validateAnchorStep(new int[]{1, 2}));
    }

    @Test
    void validateRepeatSpecAndPieceRegistrationRejectInvalidConfigs() {
        StructureDefinitionMathHelper.validateRepeatSpec("ok", new int[]{0, 2}, new int[][]{{1, 2}, {0, 1}}, new int[]{2, 3});
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "len", new int[]{0}, new int[][]{{1, 2}, {1, 2}}, new int[]{1}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "dup", new int[]{1, 1}, new int[][]{{1, 2}, {1, 2}}, new int[]{1, 1}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "zero", new int[]{0}, new int[][]{{1, 2}}, new int[]{0}));

        StructureDefinitionMathHelper.validatePieceRegistration("p", false, null, false, false, false, false);
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validatePieceRegistration(
                "", false, null, false, false, false, false));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validatePieceRegistration(
                "p", true, null, false, false, false, false));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validatePieceRegistration(
                "p", false, "anchor", false, false, false, false));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validatePieceRegistration(
                "opt", false, null, false, true, true, false));
    }

    @Test
    void computePieceSizeExtentsAndEnumerateCornersHandleZeroAndMinValue() {
        assertArrayEquals(new int[]{0, 0, 0, 0, 0, 0}, StructureDefinitionMathHelper.computePieceSizeExtents(
                "zero", 3, 2, new int[]{1}, new int[]{1}, new int[]{0}, new int[][]{{0, 0}}, new int[]{2}));
        int[] optional = StructureDefinitionMathHelper.computePieceSizeExtents(
                "opt", 3, 2, new int[]{1}, new int[]{2},
                new int[]{0, 1, 2}, new int[][]{{0, 3}, {1, 2}, {1, 2}}, new int[]{Integer.MIN_VALUE, 2, 1});
        assertEquals(0, optional[0]);
        assertEquals(Integer.MAX_VALUE, optional[1]);
        assertEquals(4, optional[3]);
        assertEquals(3, optional[5]);

        assertEquals(0, StructureDefinitionMathHelper.enumerateRepeatCornerOffsets(
                new int[]{0}, new int[][]{{0, 0}}, new int[]{3}).length);
        int[][] corners = StructureDefinitionMathHelper.enumerateRepeatCornerOffsets(
                new int[]{0, 2}, new int[][]{{1, 3}, {1, 2}}, new int[]{2, -4});
        assertEquals(4, corners.length);
        assertArrayEquals(new int[]{4, 0, -4}, corners[3]);
    }

    @Test
    void addLimitsValidateRepeatSpecAndRegistrationCoverRemainingBranches() {
        assertArrayEquals(new int[]{5, 11},
                StructureDefinitionMathHelper.addAbilityLimits(new int[]{2, 4}, new int[]{3, 7}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "steps", new int[]{0}, new int[][]{{1, 2}}, new int[]{1, 2}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "negAxis", new int[]{-1}, new int[][]{{1, 2}}, new int[]{1}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "bigAxis", new int[]{3}, new int[][]{{1, 2}}, new int[]{1}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "nullRange", new int[]{0}, new int[][]{null}, new int[]{1}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "shortRange", new int[]{0}, new int[][]{{1}}, new int[]{1}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "negMin", new int[]{0}, new int[][]{{-1, 2}}, new int[]{1}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validateRepeatSpec(
                "badOrder", new int[]{0}, new int[][]{{3, 2}}, new int[]{1}));
        StructureDefinitionMathHelper.validateRepeatSpec("zeroStepSingle", new int[]{0}, new int[][]{{1, 1}}, new int[]{0});
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validatePieceRegistration(
                "opt", false, "a", true, true, false, false));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.validatePieceRegistration(
                "opt", false, null, false, true, false, true));
    }

    @Test
    void computePieceSizeExtentsCoversNullSpecsNonZeroMinInvalidAxisAndClamp() {
        assertArrayEquals(new int[]{3, 3, 2, 2, 4, 4}, StructureDefinitionMathHelper.computePieceSizeExtents(
                "noAxes", 3, 2, new int[]{4}, new int[]{4}, null, new int[][]{{1, 1}}, new int[]{1}));
        assertArrayEquals(new int[]{0, 0, 2, 2, 1, 1}, StructureDefinitionMathHelper.computePieceSizeExtents(
                "noRanges", -5, 2, new int[]{1}, new int[]{1}, new int[]{0}, null, new int[]{1}));
        assertArrayEquals(new int[]{3, 3, 2, 2, 1, 1}, StructureDefinitionMathHelper.computePieceSizeExtents(
                "noSteps", 3, 2, new int[]{1}, new int[]{1}, new int[]{0}, new int[][]{{1, 1}}, null));
        assertArrayEquals(new int[]{3, 3, 4, 6, 4, 7}, StructureDefinitionMathHelper.computePieceSizeExtents(
                "nonZeroMin", 3, 2, new int[]{1}, new int[]{1},
                new int[]{0, 1, 2}, new int[][]{{1, 1}, {2, 3}, {2, 3}}, new int[]{0, 2, 3}));
        assertThrows(IllegalStateException.class, () -> StructureDefinitionMathHelper.computePieceSizeExtents(
                "badAxis", 3, 2, new int[]{1}, new int[]{1},
                new int[]{3}, new int[][]{{1, 2}}, new int[]{1}));
    }
}
