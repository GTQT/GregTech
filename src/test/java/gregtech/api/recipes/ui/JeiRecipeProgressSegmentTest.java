package gregtech.api.recipes.ui;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.ui.JeiRecipeLayout.Layer;
import gregtech.testutil.HeadlessRecipeTestExtension;

import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(HeadlessRecipeTestExtension.class)
class JeiRecipeProgressSegmentTest {

    private static Layer segment(float start, float end) {
        return JeiRecipeLayout.builder()
                .progressSegment(GTGuiTextures.PROGRESS_BAR_CRACKING, 0, 0, 20, 20, 20,
                        Direction.RIGHT, 200, start, end)
                .build().layers.get(0);
    }

    @Test
    void researchHoldsTheFirstBarAfterThreeQuartersUntilBothWrap() {
        Layer first = segment(0.0f, 0.75f);
        Layer second = segment(0.75f, 1.0f);
        assertEquals(0.0f, first.fraction(0, true));
        assertEquals(0.0f, second.fraction(0, true));
        assertEquals(1.0f / 3, first.fraction(2500, true));
        assertEquals(0.0f, second.fraction(2500, true));
        assertEquals(2.0f / 3, first.fraction(5000, true));
        assertEquals(0.0f, second.fraction(5000, true));
        assertEquals(1.0f, first.fraction(7500, true));
        assertEquals(0.0f, second.fraction(7500, true));
        assertEquals(1.0f, first.fraction(8750, true));
        assertEquals(0.5f, second.fraction(8750, true));
        assertEquals(1.0f, first.segmentFraction(1.0));
        assertEquals(1.0f, second.segmentFraction(1.0));
        assertEquals(0.0f, first.fraction(10000, true));
        assertEquals(0.0f, second.fraction(10000, true));
    }

    @Test
    void crackerSwitchesAtHalfTimeOnTheSameClock() {
        Layer first = segment(0.0f, 0.5f);
        Layer second = segment(0.5f, 1.0f);
        assertEquals(0.0f, first.fraction(0, false));
        assertEquals(0.0f, second.fraction(0, false));
        assertEquals(0.5f, first.fraction(2500, false));
        assertEquals(0.0f, second.fraction(2500, false));
        assertEquals(1.0f, first.fraction(5000, false));
        assertEquals(0.0f, second.fraction(5000, false));
        assertEquals(1.0f, first.fraction(7500, false));
        assertEquals(0.5f, second.fraction(7500, false));
        assertEquals(1.0f, first.segmentFraction(1.0));
        assertEquals(1.0f, second.segmentFraction(1.0));
        assertEquals(0.0f, first.fraction(10000, false));
        assertEquals(0.0f, second.fraction(10000, false));
        assertEquals(0.5f, second.fraction(17500, false));
    }

    @Test
    void pixelStepsApplyAfterNormalizationUsingTheExplicitImageSize() {
        Layer bar = JeiRecipeLayout.builder()
                .progressSegment(GTGuiTextures.PROGRESS_BAR_CRACKING_INPUT, 0, 0, 21, 19, 7,
                        Direction.UP, 200, 0.25f, 0.75f)
                .build().layers.get(0);
        assertEquals(7, bar.imageSize);
        assertEquals(0.0f, bar.fraction(2000, false));
        assertEquals(0.375f, bar.fraction(4375, true));
        assertEquals(2.0f / 7, bar.fraction(4375, false));
        assertEquals(0.75f, bar.fraction(6250, true));
        assertEquals(5.0f / 7, bar.fraction(6250, false));
        assertEquals(1.0f, bar.fraction(8000, false));
    }

    @Test
    void rejectsEmptyReversedOutOfRangeAndNonFiniteIntervals() {
        assertThrows(IllegalArgumentException.class, () -> segment(0, 0));
        assertThrows(IllegalArgumentException.class, () -> segment(1, 1));
        assertThrows(IllegalArgumentException.class, () -> segment(0.5f, 0.5f));
        assertThrows(IllegalArgumentException.class, () -> segment(0.75f, 0.5f));
        assertThrows(IllegalArgumentException.class, () -> segment(-0.1f, 1));
        assertThrows(IllegalArgumentException.class, () -> segment(0, 1.1f));
        for (float invalid : new float[] { Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY }) {
            assertThrows(IllegalArgumentException.class, () -> segment(invalid, 1));
            assertThrows(IllegalArgumentException.class, () -> segment(0, invalid));
        }
    }

    @Test
    void invalidDimensionsAndTickOverflowLeaveTheBuilderUnchanged() {
        JeiRecipeLayout.Builder builder = JeiRecipeLayout.builder();
        int[][] invalid = {
                { 0, 20, 20, 200 }, { 20, -1, 20, 200 }, { 20, 20, 0, 200 }, { 20, 20, -1, 200 },
                { 20, 20, 20, 0 }, { 20, 20, 20, -1 }, { 20, 20, 20, Integer.MAX_VALUE / 50 + 1 }
        };
        for (int[] args : invalid) {
            assertThrows(IllegalArgumentException.class, () -> builder.progressSegment(
                    GTGuiTextures.PROGRESS_BAR_CRACKING, 0, 0, args[0], args[1], args[2],
                    Direction.RIGHT, args[3], 0.0f, 1.0f));
        }
        assertEquals(0, builder.build().layers.size());
    }

    @Test
    void existingProgressBuildersRetainTheirFullPeriodAndAutomaticAxisSize() {
        JeiRecipeLayout layout = JeiRecipeLayout.builder()
                .progress(GTGuiTextures.PROGRESS_BAR_CRACKING, Direction.RIGHT, 40, 0, 0, 20, 12)
                .progressForRecipe(recipe -> GTGuiTextures.PROGRESS_BAR_CRACKING_INPUT,
                        Direction.UP, 40, 0, 0, 20, 12)
                .build();
        Layer horizontal = layout.layers.get(0);
        Layer vertical = layout.layers.get(1);
        assertSame(GTGuiTextures.PROGRESS_BAR_CRACKING_INPUT, vertical.texture.apply(null));
        assertEquals(20, horizontal.imageSize);
        assertEquals(12, vertical.imageSize);
        assertEquals(7.0f / 20, horizontal.fraction(750, false));
        assertEquals(4.0f / 12, vertical.fraction(750, false));
        for (Layer bar : layout.layers) {
            assertEquals(0.0f, bar.startFraction);
            assertEquals(1.0f, bar.endFraction);
            assertEquals(0.375f, bar.fraction(750, true));
            assertEquals(0.0f, bar.fraction(2000, true));
        }
    }
}
