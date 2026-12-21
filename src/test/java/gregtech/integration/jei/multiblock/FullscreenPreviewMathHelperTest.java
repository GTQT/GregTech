package gregtech.integration.jei.multiblock;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FullscreenPreviewMathHelperTest {

    @Test
    void zoomButtonsClampBothDirectionsAndZoomPercentClampsFiveToFourHundred() {
        // Previously zoomOut clamped min(3.0) instead of max(999.0) and zoomIn clamped max(999.0) instead of min(3.0)
        assertEquals(999.0F, FullscreenPreviewMathHelper.stepZoomButton(950.0F, false), 1.0E-4F);
        assertEquals(3.0F, FullscreenPreviewMathHelper.stepZoomButton(3.1F, true), 1.0E-4F);
        assertEquals(3.0F, FullscreenPreviewMathHelper.clampZoom(Float.NaN), 1.0E-4F);
        assertEquals(115.0F, FullscreenPreviewMathHelper.stepZoomButton(100.0F, false), 1.0E-3F);
        assertEquals(100.0F / 1.15F, FullscreenPreviewMathHelper.stepZoomButton(100.0F, true), 1.0E-3F);

        assertEquals(100, FullscreenPreviewMathHelper.computeZoomPercent(32.0F, 32.0F));
        assertEquals(400, FullscreenPreviewMathHelper.computeZoomPercent(32.0F, 0.0F));
        assertEquals(5, FullscreenPreviewMathHelper.computeZoomPercent(1.0F, 999.0F));
    }

    @Test
    void stepLayerWrapsFromAllToMaxAndHandlesUnloadedPreview() {
        assertEquals(-1, FullscreenPreviewMathHelper.stepLayer(-1, -1, -1));
        assertEquals(-1, FullscreenPreviewMathHelper.stepLayer(0, 1, -1));
        // Previously stepping -1 from all layers jumped to max-1 instead of max
        assertEquals(5, FullscreenPreviewMathHelper.stepLayer(-1, -1, 5));
        assertEquals(0, FullscreenPreviewMathHelper.stepLayer(-1, -1, 0));
        assertEquals(-1, FullscreenPreviewMathHelper.stepLayer(-1, 0, 5));
        assertEquals(0, FullscreenPreviewMathHelper.stepLayer(-1, 1, 5));
        assertEquals(5, FullscreenPreviewMathHelper.stepLayer(5, 1, 5));
        assertEquals(-1, FullscreenPreviewMathHelper.stepLayer(0, -1, 5));
    }

    @Test
    void minimapVisibilitySizingAndShadeRgbHandleAllThresholds() {
        assertFalse(FullscreenPreviewMathHelper.shouldShowMinimap(false, true, 100));
        assertTrue(FullscreenPreviewMathHelper.shouldShowMinimap(true, true, 10));
        assertTrue(FullscreenPreviewMathHelper.shouldShowMinimap(true, false, -1));
        assertFalse(FullscreenPreviewMathHelper.shouldShowMinimap(true, false, 0));
        assertFalse(FullscreenPreviewMathHelper.shouldShowMinimap(true, false, 64));
        assertTrue(FullscreenPreviewMathHelper.shouldShowMinimap(true, false, 65));

        assertEquals(0, FullscreenPreviewMathHelper.computeMinimapSize(false, 1000, 1000));
        assertEquals(96, FullscreenPreviewMathHelper.computeMinimapSize(true, 200, 200));
        assertEquals(178, FullscreenPreviewMathHelper.computeMinimapSize(true, 1200, 900));
        assertEquals(120, FullscreenPreviewMathHelper.computeMinimapSize(true, 1000, 360));
        assertEquals(120, FullscreenPreviewMathHelper.computeMinimapSize(true, 600, 900));

        assertEquals(0x000000, FullscreenPreviewMathHelper.shadeRgb(0xFFFFFF, -0.5F));
        assertEquals(0x000000, FullscreenPreviewMathHelper.shadeRgb(0xFFFFFF, Float.NaN));
        assertEquals(0xFFFFFF, FullscreenPreviewMathHelper.shadeRgb(0xFFFFFF, 2.0F));
        assertEquals(0x407F20, FullscreenPreviewMathHelper.shadeRgb(0x80FF40, 0.5F));
    }

    @Test
    void popupGridScrollbarAndCategoryBackgroundHeightCalculations() {
        assertEquals(1, FullscreenPreviewMathHelper.computeGridColumns(0, 9));
        assertEquals(5, FullscreenPreviewMathHelper.computeGridColumns(5, 9));
        assertEquals(9, FullscreenPreviewMathHelper.computeGridColumns(20, 9));
        assertEquals(0, FullscreenPreviewMathHelper.computeTotalRows(0, 9));
        assertEquals(2, FullscreenPreviewMathHelper.computeTotalRows(18, 9));
        assertEquals(3, FullscreenPreviewMathHelper.computeTotalRows(20, 9));
        assertEquals(2, FullscreenPreviewMathHelper.computeVisibleRows(5, 40, 18));
        assertEquals(1, FullscreenPreviewMathHelper.computeVisibleRows(5, 10, 18));

        assertEquals(10, FullscreenPreviewMathHelper.computeScrollThumbHeight(100, 1, 20, 10));
        assertEquals(50, FullscreenPreviewMathHelper.computeScrollThumbHeight(100, 2, 4, 10));
        assertEquals(0, FullscreenPreviewMathHelper.computeScrollThumbOffset(100, 20, 3, 0));
        assertEquals(40, FullscreenPreviewMathHelper.computeScrollThumbOffset(100, 20, 2, 4));
        assertEquals(0, FullscreenPreviewMathHelper.computeScrollRowFromDrag(50, 10, 100, 20, 0));
        assertEquals(2, FullscreenPreviewMathHelper.computeScrollRowFromDrag(60, 10, 100, 20, 4));

        assertEquals(8, FullscreenPreviewMathHelper.clampPopupCoord(-5, 8, 200, 50));
        assertEquals(142, FullscreenPreviewMathHelper.clampPopupCoord(180, 8, 200, 50));
        assertEquals(264, FullscreenPreviewMathHelper.computeCategoryBackgroundHeight(0, 216, 264));
        assertEquals(264, FullscreenPreviewMathHelper.computeCategoryBackgroundHeight(500, 216, 264));
        assertEquals(217, FullscreenPreviewMathHelper.computeCategoryBackgroundHeight(500, 217, 264));
    }

    @Test
    void loadProgressPartSortAndFboResizeMatchExpectedBoundaries() {
        assertEquals(0.275F, FullscreenPreviewMathHelper.computeLoadProgress(0, 0.5F, 0, 0), 1.0E-5F);
        assertEquals(0.65F, FullscreenPreviewMathHelper.computeLoadProgress(1, 0.0F, 5, 10), 1.0E-5F);
        assertEquals(0.81F, FullscreenPreviewMathHelper.computeLoadProgress(2, 0.0F, 5, 10), 1.0E-5F);
        assertEquals(0.93F, FullscreenPreviewMathHelper.computeLoadProgress(3, 0.5F, 0, 0), 1.0E-5F);
        assertEquals(1.0F, FullscreenPreviewMathHelper.computeLoadProgress(4, 0.0F, 0, 0), 1.0E-5F);
        assertEquals(1.0F, FullscreenPreviewMathHelper.fraction(0, 0), 1.0E-5F);
        assertEquals(0.0F, FullscreenPreviewMathHelper.computeLoadProgress(0, Float.NaN, 0, 0), 1.0E-5F);
        assertEquals(0.0F, FullscreenPreviewMathHelper.computeLoadProgress(0, -0.5F, 0, 0), 1.0E-5F);

        assertTrue(FullscreenPreviewMathHelper.comparePartSortOrder(true, false, 1, 1, false, true, 99, 99) < 0);
        assertTrue(FullscreenPreviewMathHelper.comparePartSortOrder(false, true, 1, 1, false, false, 99, 99) < 0);
        assertTrue(FullscreenPreviewMathHelper.comparePartSortOrder(
                false, false, Integer.MAX_VALUE, 1, false, false, Integer.MIN_VALUE, 1) < 0);
        assertTrue(FullscreenPreviewMathHelper.comparePartSortOrder(false, false, 5, 100, false, false, 5, 10) < 0);
        assertEquals(0, FullscreenPreviewMathHelper.comparePartSortOrder(false, false, 5, 10, false, false, 5, 10));

        assertNull(FullscreenPreviewMathHelper.computeFboResize(256, 256, 1, 256, 256));
        assertNull(FullscreenPreviewMathHelper.computeFboResize(260, 256, 1, 256, 256));
        assertNull(FullscreenPreviewMathHelper.computeFboResize(800, 200, 1, 800, 195));
        assertNotNull(FullscreenPreviewMathHelper.computeFboResize(300, 260, 1, 300, 290));
        int[] wide = FullscreenPreviewMathHelper.computeFboResize(400, 200, 2, 256, 256);
        assertNotNull(wide);
        assertArrayEquals(new int[] { 800, 400 }, wide);
        int[] tall = FullscreenPreviewMathHelper.computeFboResize(100, 400, 2, 256, 256);
        assertNotNull(tall);
        assertArrayEquals(new int[] { 200, 800 }, tall);
    }
}
