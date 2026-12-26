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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

@ExtendWith(HeadlessRecipeTestExtension.class)
class CokeOvenAndAssemblyLineLayoutTest {

    private static JeiRecipeLayout layout(RecipeMap<?> map) {
        JeiRecipeLayout result = JeiRecipeLayout.resolve(map.getRecipeMapUI(), map.getMaxInputs() + map.getExtraInput(),
                map.getMaxOutputs(), map.getMaxFluidInputs(), map.getMaxFluidOutputs());
        assertNotNull(result);
        return result;
    }

    private static void checkSlot(Slot slot, boolean fluid, boolean output, int index, int x, int y) {
        assertEquals(fluid, slot.fluid);
        assertEquals(output, slot.output);
        assertEquals(index, slot.index);
        assertEquals(x, slot.x);
        assertEquals(y, slot.y);
    }

    private static void checkBar(Layer bar, UITexture texture, Direction direction, int x, int y, int w, int h) {
        assertSame(texture, bar.texture.apply(null));
        assertSame(direction, bar.direction);
        assertEquals(x, bar.x);
        assertEquals(y, bar.y);
        assertEquals(w, bar.width);
        assertEquals(h, bar.height);
        assertEquals(0.5f, bar.fraction(5000, false));
        assertEquals(0f, bar.fraction(10000, true));
    }

    @Test
    void cokeOvenKeepsItsSingleFluidOutputAtIndexZero() {
        RecipeMap<?> map = RecipeMaps.COKE_OVEN_RECIPES;
        JeiRecipeLayout oven = layout(map);
        assertEquals(176, oven.width);
        assertEquals(100, oven.templateHeight);
        assertEquals(66, oven.height(map.getRecipeMapUI().getPropertyHeightShift()));
        assertEquals(3, oven.slots.size());
        checkSlot(oven.slots.get(0), false, false, 0, 52, 10);
        checkSlot(oven.slots.get(1), false, true, 0, 106, 10);
        checkSlot(oven.slots.get(2), true, true, 0, 106, 28);
        assertEquals(1, oven.slots.get(1).heiIndex(map.getMaxInputs(), map.getMaxFluidInputs()));
        assertEquals(0, oven.slots.get(2).heiIndex(map.getMaxInputs(), map.getMaxFluidInputs()));
        for (Slot slot : oven.slots) assertNull(slot.overlay);
        assertEquals(1, oven.layers.size());
        checkBar(oven.layers.get(0), GTGuiTextures.PROGRESS_BAR_COKE_OVEN, Direction.RIGHT, 70, 19, 36, 18);
        assertEquals(36, oven.layers.get(0).imageSize);
    }

    @Test
    void assemblyResearchInputPrecedesTheGridWithoutMovingTheOutput() {
        RecipeMap<?> map = RecipeMaps.ASSEMBLY_LINE_RECIPES;
        JeiRecipeLayout line = layout(map);
        int inputs = map.getMaxInputs() + map.getExtraInput();
        assertEquals(17, inputs);
        assertEquals(22, line.slots.size());
        Slot research = line.slots.get(0);
        checkSlot(research, false, false, 16, 134, 37);
        assertEquals(16, research.heiIndex(inputs, map.getMaxFluidInputs()));
        assertSame(GTGuiTextures.DATA_ORB_OVERLAY, research.overlay);
        Slot output = line.slots.get(21);
        checkSlot(output, false, true, 0, 134, 1);
        assertEquals(17, output.heiIndex(inputs, map.getMaxFluidInputs()));
        assertNull(output.overlay);
    }

    @Test
    void assemblyInputsRetainRowMajorItemsAndAnIndependentFluidColumn() {
        JeiRecipeLayout line = layout(RecipeMaps.ASSEMBLY_LINE_RECIPES);
        int[] columns = { 8, 26, 44, 62 };
        int[] rows = { 1, 19, 37, 55 };
        for (int i = 0; i < 16; i++) {
            Slot item = line.slots.get(i + 1);
            checkSlot(item, false, false, i, columns[i % 4], rows[i / 4]);
            assertEquals(i, item.heiIndex(17, 4));
            assertNull(item.overlay);
        }
        for (int i = 0; i < 4; i++) {
            Slot fluid = line.slots.get(i + 17);
            checkSlot(fluid, true, false, i, 98, rows[i]);
            assertEquals(i, fluid.heiIndex(17, 4));
            assertNull(fluid.overlay);
        }
    }

    @Test
    void assemblyPreservesPropertyHeightAndBothProgressAxes() {
        RecipeMap<?> map = RecipeMaps.ASSEMBLY_LINE_RECIPES;
        JeiRecipeLayout line = layout(map);
        assertEquals(176, line.width);
        assertEquals(176, line.templateHeight);
        int shift = map.getRecipeMapUI().getPropertyHeightShift();
        assertEquals(117 + shift, line.height(shift));
        assertEquals(2, line.layers.size());
        Layer track = line.layers.get(0);
        Layer arrow = line.layers.get(1);
        checkBar(track, GTGuiTextures.PROGRESS_BAR_ASSEMBLY_LINE, Direction.RIGHT, 80, 1, 54, 72);
        checkBar(arrow, GTGuiTextures.PROGRESS_BAR_ASSEMBLY_LINE_ARROW, Direction.UP, 138, 19, 10, 18);
        assertEquals(54, track.imageSize);
        assertEquals(18, arrow.imageSize);
    }
}
