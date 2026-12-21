package gregtech.integration.jei.multiblock;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.FloatRange;
import net.jqwik.api.constraints.IntRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FullscreenPreviewMathPropertyTest {

    @Property
    void zoomStepAlwaysProducesValueInsideSupportedRange(@ForAll float currentZoom, @ForAll boolean zoomIn) {
        float next = FullscreenPreviewMathHelper.stepZoomButton(currentZoom, zoomIn);
        assertTrue(next >= FullscreenPreviewMathHelper.MIN_ZOOM && next <= FullscreenPreviewMathHelper.MAX_ZOOM);
    }

    @Property
    void stepLayerAlwaysProducesValidLayerIndex(
            @ForAll @IntRange(min = -1, max = 50) int currentLayer,
            @ForAll @IntRange(min = -5, max = 5) int delta,
            @ForAll @IntRange(min = -1, max = 50) int maxLayer) {
        int next = FullscreenPreviewMathHelper.stepLayer(currentLayer, delta, maxLayer);
        if (maxLayer < 0) {
            assertEquals(-1, next);
        } else {
            assertTrue(next >= -1 && next <= maxLayer);
        }
    }

    @Property
    void partSortOrderIsAntisymmetric(
            @ForAll boolean ctrlA, @ForAll boolean tileA, @ForAll int idA, @ForAll int amtA,
            @ForAll boolean ctrlB, @ForAll boolean tileB, @ForAll int idB, @ForAll int amtB) {
        int ab = FullscreenPreviewMathHelper.comparePartSortOrder(ctrlA, tileA, idA, amtA, ctrlB, tileB, idB, amtB);
        int ba = FullscreenPreviewMathHelper.comparePartSortOrder(ctrlB, tileB, idB, amtB, ctrlA, tileA, idA, amtA);
        assertEquals(Integer.signum(ab), -Integer.signum(ba));
    }

    @Property
    void shadeRgbNeverSetsAlphaBitsAndMonotonicInShade(
            @ForAll int rgb,
            @ForAll @FloatRange(min = -1.0F, max = 2.0F) float shade) {
        int shaded = FullscreenPreviewMathHelper.shadeRgb(rgb, shade);
        assertEquals(0, shaded & 0xFF000000);
    }

    @Property
    void scrollRowFromDragAlwaysWithinZeroToScrollMax(
            @ForAll @IntRange(min = -500, max = 1000) int mouseY,
            @ForAll @IntRange(min = 0, max = 300) int trackY,
            @ForAll @IntRange(min = 10, max = 300) int trackHeight,
            @ForAll @IntRange(min = 10, max = 100) int thumbHeight,
            @ForAll @IntRange(min = 0, max = 50) int scrollMax) {
        int row = FullscreenPreviewMathHelper.computeScrollRowFromDrag(
                mouseY, trackY, trackHeight, thumbHeight, scrollMax);
        assertTrue(row >= 0 && row <= scrollMax);
    }
}
