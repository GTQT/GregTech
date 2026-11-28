package gregtech.api.mui.widget;

import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressBarSizingTest {

    @Test
    void prematureZeroAreaResizeKeepsAutoSentinelUntilLayoutResolves() {
        assertEquals(-1, ProgressBarSizing.resolveAutoImageSize(Direction.RIGHT, 0, 0));
        assertEquals(20, ProgressBarSizing.resolveAutoImageSize(Direction.RIGHT, 20, 20));
        assertEquals(94, ProgressBarSizing.resolveAutoImageSize(Direction.LEFT, 94, 14));
    }

    @Test
    void verticalDirectionsResolveHeightInsteadOfWidth() {
        assertEquals(54, ProgressBarSizing.resolveAutoImageSize(Direction.UP, 10, 54));
        assertEquals(54, ProgressBarSizing.resolveAutoImageSize(Direction.DOWN, 10, 54));
        assertEquals(-1, ProgressBarSizing.resolveAutoImageSize(Direction.UP, 10, 0));
    }

    @Test
    void explicitPositiveImageSizeOverridesAreaExtent() {
        assertEquals(77, ProgressBarSizing.resolveEffectiveImageSize(77, Direction.CIRCULAR_CW, 20, 20));
        assertEquals(54, ProgressBarSizing.resolveEffectiveImageSize(-1, Direction.UP, 10, 54));
        assertEquals(20, ProgressBarSizing.resolveEffectiveImageSize(0, Direction.RIGHT, 20, 15));
    }

    @Test
    void nonSmoothProgressNeverProducesNaNAndAdvancesMonotonicallyAcrossRecipe() {
        assertEquals(0.25f, ProgressBarSizing.computeProgressUV(0.25f, 0, false), 1e-6f);
        assertEquals(0.25f, ProgressBarSizing.computeProgressUV(0.25f, -1, false), 1e-6f);
        assertEquals(0.37f, ProgressBarSizing.computeProgressUV(0.37f, 20, true), 1e-6f);

        int maxProgress = 100;
        float previous = 0.0f;
        int distinctPositiveSteps = 0;
        for (int tick = 1; tick < maxProgress; tick++) {
            float uv = ProgressBarSizing.computeProgressUV((float) (tick / (maxProgress * 1.0)), 20, false);
            assertFalse(Float.isNaN(uv), "Progress UV must never be NaN at tick " + tick);
            assertTrue(uv >= previous && uv <= 1.0f, "Progress UV must advance monotonically");
            if (uv > previous) {
                distinctPositiveSteps++;
            }
            previous = uv;
        }
        assertEquals(19, distinctPositiveSteps);
    }
}
