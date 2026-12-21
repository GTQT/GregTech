package gregtech.integration.jei.multiblock;

import org.jetbrains.annotations.Nullable;

/**
 * Pure geometry, zoom, layer stepping, minimap, popup pagination, and preview load-progress math
 * for JEI multiblock previews.
 */
public final class FullscreenPreviewMathHelper {

    public static final float MIN_ZOOM = 3.0F;
    public static final float MAX_ZOOM = 999.0F;
    public static final float ZOOM_BUTTON_STEP = 1.15F;
    public static final int MINIMAP_FOOTPRINT_THRESHOLD = 64;
    public static final int MINIMAP_MIN = 96;
    public static final int MINIMAP_MAX = 178;
    public static final int PREVIEW_MAX_RESOLUTION = 2048;

    private FullscreenPreviewMathHelper() {}

    public static float clampZoom(float zoom) {
        if (Float.isNaN(zoom) || zoom < MIN_ZOOM) {
            return MIN_ZOOM;
        }
        return Math.min(MAX_ZOOM, zoom);
    }

    /**
     * Adjusts zoom for toolbar +/- buttons with proper upper and lower bounds clamping.
     * Zooming in decreases distance ({@code / 1.15}); zooming out increases distance ({@code * 1.15}).
     */
    public static float stepZoomButton(float currentZoom, boolean zoomIn) {
        float next = zoomIn ? currentZoom / ZOOM_BUTTON_STEP : currentZoom * ZOOM_BUTTON_STEP;
        return clampZoom(next);
    }

    public static int computeZoomPercent(float fitZoom, float currentZoom) {
        float safeZoom = Math.max(0.01F, currentZoom);
        return Math.max(5, Math.min(400, Math.round(fitZoom / safeZoom * 100.0F)));
    }

    /**
     * Steps the selected display layer ({@code -1} = all layers, {@code 0..maxLayer} = single layer).
     * Returns {@code -1} when no preview is loaded ({@code maxLayer < 0}).
     */
    public static int stepLayer(int currentLayer, int delta, int maxLayer) {
        if (maxLayer < 0) {
            return -1;
        }
        if (currentLayer == -1 && delta < 0) {
            return maxLayer;
        }
        return Math.max(-1, Math.min(maxLayer, currentLayer + delta));
    }

    public static boolean shouldShowMinimap(boolean enabled, boolean userToggled, int footprint) {
        if (!enabled) {
            return false;
        }
        if (userToggled) {
            return true;
        }
        return footprint < 0 || footprint > MINIMAP_FOOTPRINT_THRESHOLD;
    }

    public static int computeMinimapSize(boolean showMap, int screenWidth, int screenHeight) {
        if (!showMap) {
            return 0;
        }
        return Math.max(MINIMAP_MIN, Math.min(MINIMAP_MAX, Math.min(screenWidth / 5, screenHeight / 3)));
    }

    public static int shadeRgb(int rgb, float shade) {
        float clampedShade = Float.isNaN(shade) ? 0.0F : Math.max(0.0F, shade);
        int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * clampedShade));
        int g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * clampedShade));
        int b = Math.min(255, (int) ((rgb & 0xFF) * clampedShade));
        return (r << 16) | (g << 8) | b;
    }

    public static int computeGridColumns(int itemCount, int maxColumns) {
        int safeMax = Math.max(1, maxColumns);
        return Math.min(safeMax, Math.max(1, itemCount));
    }

    public static int computeTotalRows(int itemCount, int columns) {
        if (itemCount <= 0) {
            return 0;
        }
        int safeColumns = Math.max(1, columns);
        return (itemCount + safeColumns - 1) / safeColumns;
    }

    public static int computeVisibleRows(int totalRows, int availableHeight, int cellSize) {
        int safeCell = Math.max(1, cellSize);
        int maxRows = Math.max(1, availableHeight / safeCell);
        return Math.min(Math.max(0, totalRows), maxRows);
    }

    public static int computeScrollThumbHeight(int trackHeight, int visibleRows, int totalRows, int minThumb) {
        int safeTotal = Math.max(1, totalRows);
        return Math.max(minThumb, trackHeight * visibleRows / safeTotal);
    }

    public static int computeScrollThumbOffset(int trackHeight, int thumbHeight, int scrollRow, int scrollMax) {
        if (scrollMax <= 0) {
            return 0;
        }
        int travel = Math.max(1, trackHeight - thumbHeight);
        int clampedRow = Math.max(0, Math.min(scrollMax, scrollRow));
        return (int) Math.round((double) travel * clampedRow / scrollMax);
    }

    public static int computeScrollRowFromDrag(int mouseY, int trackY, int trackHeight,
                                               int thumbHeight, int scrollMax) {
        if (scrollMax <= 0) {
            return 0;
        }
        int travel = Math.max(1, trackHeight - thumbHeight);
        int relative = Math.max(0, Math.min(travel, mouseY - trackY - thumbHeight / 2));
        int row = (int) Math.round((double) relative * scrollMax / travel);
        return Math.max(0, Math.min(scrollMax, row));
    }

    public static int clampPopupCoord(int desired, int margin, int screenSpan, int popupSpan) {
        return Math.max(margin, Math.min(desired, screenSpan - margin - popupSpan));
    }

    public static int computeCategoryBackgroundHeight(int screenYSize, int currentRecipeHeight, int maxRecipeHeight) {
        if (screenYSize <= 0) {
            return maxRecipeHeight;
        }
        int available = Math.max(1, screenYSize - 40);
        return currentRecipeHeight + 14 > available / 2 ? currentRecipeHeight : maxRecipeHeight;
    }

    public static float computeLoadProgress(int stageOrdinal, float subProgress, int completed, int total) {
        switch (stageOrdinal) {
            case 0:
                return 0.55F * clampUnit(subProgress);
            case 1:
                return 0.55F + 0.20F * fraction(completed, total);
            case 2:
                return 0.75F + 0.12F * fraction(completed, total);
            case 3:
                return 0.87F + 0.12F * clampUnit(subProgress);
            default:
                return 1.0F;
        }
    }

    public static float fraction(int completed, int total) {
        if (total <= 0) {
            return 1.0F;
        }
        return clampUnit((float) completed / total);
    }

    private static float clampUnit(float value) {
        if (Float.isNaN(value) || value <= 0.0F) {
            return 0.0F;
        }
        return Math.min(1.0F, value);
    }

    /**
     * Overflow-safe comparator for multiblock preview parts: controllers first, then tile entities,
     * then higher block IDs, then higher stack amounts.
     */
    public static int comparePartSortOrder(boolean ctrlA, boolean tileA, int blockIdA, int amountA,
                                           boolean ctrlB, boolean tileB, int blockIdB, int amountB) {
        if (ctrlA != ctrlB) {
            return ctrlA ? -1 : 1;
        }
        if (tileA != tileB) {
            return tileA ? -1 : 1;
        }
        if (blockIdA != blockIdB) {
            return Integer.compare(blockIdB, blockIdA);
        }
        return Integer.compare(amountB, amountA);
    }

    /**
     * Computes target FBO dimensions when viewport aspect/scale changes significantly, or {@code null} if unchanged.
     */
    public static @Nullable int[] computeFboResize(int areaWidth, int areaHeight, int scaleFactor,
                                                   int currentWidth, int currentHeight) {
        int safeScale = Math.max(1, scaleFactor);
        int quality = Math.max(256, Math.min(Math.max(1, Math.max(areaWidth, areaHeight)) * safeScale,
                PREVIEW_MAX_RESOLUTION));
        float aspect = (float) Math.max(1, areaWidth) / Math.max(1, areaHeight);
        int width = aspect >= 1.0F ? quality : Math.max(96, Math.round(quality * aspect));
        int height = aspect >= 1.0F ? Math.max(96, Math.round(quality / aspect)) : quality;
        int safeCurrentHeight = Math.max(1, currentHeight);
        float ratio = Math.abs(width - currentWidth) / (float) Math.max(1, Math.max(width, currentWidth));
        float aspectDelta = Math.abs(currentWidth / (float) safeCurrentHeight - aspect) / Math.max(0.01F, aspect);
        if (ratio > 0.15F || aspectDelta > 0.06F) {
            return new int[] { width, height };
        }
        return null;
    }
}
