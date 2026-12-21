package gregtech.integration.jei.multiblock;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompactPreviewLayoutTest {

    @Test
    void computesPartsPanelDimensionsPositionsAndSlotCoordinates() {
        assertEquals(0, CompactPreviewLayout.partsWidth(0));
        assertEquals(0, CompactPreviewLayout.partsWidth(-3));
        assertEquals(0, CompactPreviewLayout.partsHeight(0));
        assertEquals(-6, CompactPreviewLayout.partsX(0));

        assertEquals(22, CompactPreviewLayout.partsWidth(1));
        assertEquals(22, CompactPreviewLayout.partsWidth(10));
        assertEquals(40, CompactPreviewLayout.partsWidth(11));
        assertEquals(22, CompactPreviewLayout.partsHeight(1));
        assertEquals(184, CompactPreviewLayout.partsHeight(10));
        assertEquals(184, CompactPreviewLayout.partsHeight(25));
        assertEquals(-28, CompactPreviewLayout.partsX(1));
        assertEquals(-46, CompactPreviewLayout.partsX(11));

        assertEquals(-26, CompactPreviewLayout.partSlotX(0));
        assertEquals(2, CompactPreviewLayout.partSlotY(0));
        assertEquals(-26, CompactPreviewLayout.partSlotX(9));
        assertEquals(164, CompactPreviewLayout.partSlotY(9));
        assertEquals(-44, CompactPreviewLayout.partSlotX(10));
        assertEquals(2, CompactPreviewLayout.partSlotY(10));
    }

    @Test
    void controlsHeightClampsChannelRowsAndContainsChecksExactBounds() {
        assertEquals(24, CompactPreviewLayout.controlsHeight(-1));
        assertEquals(24, CompactPreviewLayout.controlsHeight(0));
        assertEquals(24, CompactPreviewLayout.controlsHeight(1));
        assertEquals(40, CompactPreviewLayout.controlsHeight(2));
        assertEquals(72, CompactPreviewLayout.controlsHeight(4));
        assertEquals(72, CompactPreviewLayout.controlsHeight(12));
        assertEquals(72, CompactPreviewLayout.CONTROLS_HEIGHT);
        assertEquals(CompactPreviewLayout.CONTROLS_Y + 72, CompactPreviewLayout.RECIPE_HEIGHT);

        assertTrue(CompactPreviewLayout.containsViewport(0, 0));
        assertTrue(CompactPreviewLayout.containsViewport(175, 183));
        assertFalse(CompactPreviewLayout.containsViewport(-1, 0));
        assertFalse(CompactPreviewLayout.containsViewport(176, 0));
        assertFalse(CompactPreviewLayout.containsViewport(0, -1));
        assertFalse(CompactPreviewLayout.containsViewport(0, 184));
    }

    @Test
    void containsExtensionsCoversPartsStripAndControlsStripOnly() {
        int controlsH = CompactPreviewLayout.controlsHeight(2);
        assertTrue(CompactPreviewLayout.containsExtensions(-28, 0, 1, controlsH));
        assertTrue(CompactPreviewLayout.containsExtensions(-7, 21, 1, controlsH));
        assertFalse(CompactPreviewLayout.containsExtensions(-6, 0, 1, controlsH));
        assertFalse(CompactPreviewLayout.containsExtensions(-28, 22, 1, controlsH));
        assertFalse(CompactPreviewLayout.containsExtensions(-10, 5, 0, controlsH));

        assertTrue(CompactPreviewLayout.containsExtensions(0, CompactPreviewLayout.CONTROLS_Y, 0, controlsH));
        assertTrue(CompactPreviewLayout.containsExtensions(175, CompactPreviewLayout.CONTROLS_Y + controlsH - 1,
                0, controlsH));
        assertFalse(CompactPreviewLayout.containsExtensions(0, CompactPreviewLayout.CONTROLS_Y - 1, 0, controlsH));
        assertFalse(CompactPreviewLayout.containsExtensions(0, CompactPreviewLayout.CONTROLS_Y + controlsH,
                0, controlsH));
    }

    @Property
    void everyPartSlotFallsInsidePartsPanelBounds(@ForAll @IntRange(min = 1, max = 50) int count) {
        int panelX = CompactPreviewLayout.partsX(count);
        int panelW = CompactPreviewLayout.partsWidth(count);
        int panelH = CompactPreviewLayout.partsHeight(count);
        int idx = count - 1;
        int sx = CompactPreviewLayout.partSlotX(idx);
        int sy = CompactPreviewLayout.partSlotY(idx);
        assertTrue(sx >= panelX && sx + 18 <= panelX + panelW);
        assertTrue(sy >= 0 && sy + 18 <= panelH);
    }
}
