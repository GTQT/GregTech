package gregtech.api.recipes.ui.impl;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.JeiRecipeLayout.Layer;
import gregtech.api.recipes.ui.JeiRecipeLayout.Slot;
import gregtech.testutil.HeadlessRecipeTestExtension;

import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.widgets.ProgressWidget.Direction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(HeadlessRecipeTestExtension.class)
class ResearchStationAndCrackerLayoutTest {

    private static JeiRecipeLayout resolve(RecipeMap<?> map, int... ids) {
        int items = map.getMaxInputs() + map.getExtraInput();
        int fluids = map.getMaxFluidInputs();
        JeiRecipeLayout layout = JeiRecipeLayout.resolve(map.getRecipeMapUI(), items, map.getMaxOutputs(),
                fluids, map.getMaxFluidOutputs());
        assertNotNull(layout);
        assertArrayEquals(ids, layout.slots.stream().mapToInt(slot -> slot.heiIndex(items, fluids)).toArray());
        assertEquals(176, layout.width);
        assertEquals(166, layout.templateHeight);
        assertEquals(110, layout.height(map.getRecipeMapUI().getPropertyHeightShift()));
        assertEquals(130, layout.height(20));
        return layout;
    }

    private static void checkSlot(Slot slot, boolean fluid, boolean output, int index, int x, int y,
                                  UITexture overlay) {
        assertEquals(fluid, slot.fluid);
        assertEquals(output, slot.output);
        assertEquals(index, slot.index);
        assertEquals(x, slot.x);
        assertEquals(y, slot.y);
        assertSame(overlay, slot.overlay);
    }

    private static void checkLayer(Layer layer, UITexture texture, int x, int y, int width, int height) {
        assertSame(texture, layer.texture.apply(null));
        assertEquals(x, layer.x);
        assertEquals(y, layer.y);
        assertEquals(width, layer.width);
        assertEquals(height, layer.height);
    }

    private static void checkSegment(Layer layer, Direction direction, int size, float start, float end) {
        assertSame(direction, layer.direction);
        assertEquals(size, layer.imageSize);
        assertEquals(start, layer.startFraction);
        assertEquals(end, layer.endFraction);
        assertEquals(0.5f, layer.fraction((long) ((start + end) * 5000), true));
        assertEquals(0.0f, layer.fraction(10000, true));
    }

    @Test
    void researchStationKeepsOutputFirstAndDrawsTheBaseUnderBothStages() {
        JeiRecipeLayout station = resolve(RecipeMaps.RESEARCH_STATION_RECIPES, 2, 1, 0);
        checkSlot(station.slots.get(0), false, true, 0, 115, 50, GTGuiTextures.DATA_ORB_OVERLAY);
        checkSlot(station.slots.get(1), false, false, 1, 43, 21, GTGuiTextures.SCANNER_OVERLAY);
        checkSlot(station.slots.get(2), false, false, 0, 97, 21, GTGuiTextures.RESEARCH_STATION_OVERLAY);

        assertEquals(3, station.layers.size());
        Layer base = station.layers.get(0);
        checkLayer(base, GTGuiTextures.PROGRESS_BAR_RESEARCH_STATION_BASE, 10, 0, 84, 60);
        assertNull(base.direction);
        assertEquals(1.0f, base.fraction(0, false));
        Layer first = station.layers.get(1);
        Layer second = station.layers.get(2);
        checkLayer(first, GTGuiTextures.PROGRESS_BAR_RESEARCH_STATION_1, 72, 28, 54, 5);
        checkLayer(second, GTGuiTextures.PROGRESS_BAR_RESEARCH_STATION_2, 119, 32, 10, 18);
        checkSegment(first, Direction.RIGHT, 54, 0.0f, 0.75f);
        checkSegment(second, Direction.DOWN, 18, 0.75f, 1.0f);
        assertEquals(1.0f, first.fraction(7500, false));
        assertEquals(0.0f, second.fraction(7500, false));
    }

    @Test
    void crackerKeepsFluidIdsSeparateFromTheCircuitAndFillsUpThenRight() {
        JeiRecipeLayout cracker = resolve(RecipeMaps.CRACKING_RECIPES, 0, 2, 3, 0, 1);
        checkSlot(cracker.slots.get(0), false, false, 0, 52, 24, GTGuiTextures.CIRCUIT_OVERLAY);
        checkSlot(cracker.slots.get(1), true, true, 0, 106, 24, GTGuiTextures.CRACKING_OVERLAY_2);
        checkSlot(cracker.slots.get(2), true, true, 1, 124, 24, GTGuiTextures.CRACKING_OVERLAY_2);
        checkSlot(cracker.slots.get(3), true, false, 0, 52, 61, GTGuiTextures.CRACKING_OVERLAY_1);
        checkSlot(cracker.slots.get(4), true, false, 1, 34, 61, GTGuiTextures.CRACKING_OVERLAY_1);

        assertEquals(2, cracker.layers.size());
        Layer first = cracker.layers.get(0);
        Layer second = cracker.layers.get(1);
        checkLayer(first, GTGuiTextures.PROGRESS_BAR_CRACKING_INPUT, 42, 42, 21, 19);
        checkLayer(second, GTGuiTextures.PROGRESS_BAR_CRACKING, 78, 23, 20, 20);
        checkSegment(first, Direction.UP, 19, 0.0f, 0.5f);
        checkSegment(second, Direction.RIGHT, 20, 0.5f, 1.0f);
        assertEquals(9.0f / 19, first.fraction(2500, false));
        assertEquals(1.0f, first.fraction(5000, false));
        assertEquals(0.0f, second.fraction(5000, false));
    }

    @Test
    void expandedCrackerOmitsGridPaddingAndPlacesFluidsBesideSmallItemOutputs() {
        JeiRecipeLayout.Builder builder = JeiRecipeLayout.builder();
        CrackerUnitUI.addCircuitInputs(builder, 5);
        CrackerUnitUI.addOutputs(builder, 2, 1);
        JeiRecipeLayout layout = builder.build();
        assertEquals(8, layout.slots.size());
        checkSlot(layout.slots.get(0), false, false, 0, 16, 6, GTGuiTextures.CIRCUIT_OVERLAY);
        checkSlot(layout.slots.get(4), false, false, 4, 34, 24, GTGuiTextures.CIRCUIT_OVERLAY);
        checkSlot(layout.slots.get(5), false, true, 0, 106, 24, null);
        checkSlot(layout.slots.get(6), false, true, 1, 124, 24, null);
        checkSlot(layout.slots.get(7), true, true, 0, 142, 24, GTGuiTextures.CRACKING_OVERLAY_2);
    }

    @Test
    void twelveCombinedOutputsKeepTheExtraFluidRowOffset() {
        JeiRecipeLayout.Builder builder = JeiRecipeLayout.builder();
        CrackerUnitUI.addOutputs(builder, 1, 11);
        JeiRecipeLayout layout = builder.build();
        assertEquals(12, layout.slots.size());
        checkSlot(layout.slots.get(0), false, true, 0, 106, 15, null);
        checkSlot(layout.slots.get(1), true, true, 0, 106, 35, GTGuiTextures.CRACKING_OVERLAY_2);
        checkSlot(layout.slots.get(3), true, true, 2, 142, 35, GTGuiTextures.CRACKING_OVERLAY_2);
        checkSlot(layout.slots.get(4), true, true, 3, 106, 53, GTGuiTextures.CRACKING_OVERLAY_2);
        checkSlot(layout.slots.get(11), true, true, 10, 124, 89, GTGuiTextures.CRACKING_OVERLAY_2);
        assertEquals(12, layout.slots.get(11).heiIndex(1, 2));
    }
}
