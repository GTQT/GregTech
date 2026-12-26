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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessRecipeTestExtension.class)
class DistillationTowerAndFormingPressLayoutTest {

    private static JeiRecipeLayout resolve(RecipeMap<?> map, int... expectedIds) {
        int items = map.getMaxInputs() + map.getExtraInput();
        int fluids = map.getMaxFluidInputs();
        JeiRecipeLayout layout = JeiRecipeLayout.resolve(map.getRecipeMapUI(), items, map.getMaxOutputs(),
                fluids, map.getMaxFluidOutputs());
        assertNotNull(layout);
        assertArrayEquals(expectedIds, layout.slots.stream().mapToInt(slot -> slot.heiIndex(items, fluids)).toArray());
        int shift = map.getRecipeMapUI().getPropertyHeightShift();
        assertEquals(176, layout.width);
        assertEquals(166, layout.templateHeight);
        assertEquals(110 + shift, layout.height(shift));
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

    private static void checkProgress(JeiRecipeLayout layout, UITexture texture, int x, int y, int width, int height) {
        assertEquals(1, layout.layers.size());
        Layer bar = layout.layers.get(0);
        assertSame(texture, bar.texture.apply(null));
        assertSame(Direction.RIGHT, bar.direction);
        assertEquals(x, bar.x);
        assertEquals(y, bar.y);
        assertEquals(width, bar.width);
        assertEquals(height, bar.height);
        assertEquals(width, bar.imageSize);
        assertEquals(0.5f, bar.fraction(5000, false));
        assertEquals(0.0f, bar.fraction(10000, true));
    }

    @Test
    void towerTwelveFluidsPlusDustKeepTheUnshiftedBottomRow() {
        RecipeMap<?> map = RecipeMaps.DISTILLATION_RECIPES;
        assertEquals(1, map.getMaxOutputs());
        assertEquals(12, map.getMaxFluidOutputs());
        assertFalse(map.getRecipeMapUI().canModifyFluidOutputs());
        JeiRecipeLayout tower = resolve(map, 0, 1, 0, 2, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
        checkSlot(tower.slots.get(0), false, false, 0, 22, 37, GTGuiTextures.DUST_OVERLAY);
        checkSlot(tower.slots.get(1), false, false, 1, 40, 37, GTGuiTextures.DUST_OVERLAY);
        checkSlot(tower.slots.get(2), true, false, 0, 58, 37, GTGuiTextures.BEAKER_OVERLAY_1);
        checkSlot(tower.slots.get(3), false, true, 0, 94, 55, GTGuiTextures.DUST_OVERLAY);
        int[] x = { 113, 131, 149 };
        int[] y = { 55, 37, 19, 1 };
        UITexture[] beakers = { GTGuiTextures.BEAKER_OVERLAY_2, GTGuiTextures.BEAKER_OVERLAY_3,
                GTGuiTextures.BEAKER_OVERLAY_4 };
        for (int i = 0; i < 12; i++) {
            checkSlot(tower.slots.get(4 + i), true, true, i, x[i % 3], y[i / 3], beakers[i % 3]);
        }
        checkProgress(tower, GTGuiTextures.PROGRESS_BAR_DISTILLATION_TOWER, 47, 8, 66, 58);
    }

    @Test
    void towerShiftsOnlyTwelveCombinedOutputsAndLeavesOverflowUncolored() {
        JeiRecipeLayout.Builder twelve = JeiRecipeLayout.builder();
        DistillationTowerUI.addOutputs(twelve, 1, 11);
        JeiRecipeLayout shifted = twelve.build();
        assertEquals(12, shifted.slots.size());
        checkSlot(shifted.slots.get(0), false, true, 0, 94, 46, GTGuiTextures.DUST_OVERLAY);
        checkSlot(shifted.slots.get(1), true, true, 0, 113, 48, GTGuiTextures.BEAKER_OVERLAY_2);

        JeiRecipeLayout.Builder expanded = JeiRecipeLayout.builder();
        DistillationTowerUI.addOutputs(expanded, 1, 13);
        JeiRecipeLayout overflow = expanded.build();
        assertEquals(14, overflow.slots.size());
        checkSlot(overflow.slots.get(13), true, true, 12, 113, -17, null);
    }

    @Test
    void pressRepeatsThreeOverlaysInRowMajorOrderBeforeOutputSix() {
        RecipeMap<?> map = RecipeMaps.FORMING_PRESS_RECIPES;
        assertTrue(map.getRecipeMapUI().usesMui2());
        assertEquals(0, map.getMaxFluidInputs());
        assertEquals(0, map.getMaxFluidOutputs());
        JeiRecipeLayout press = resolve(map, 0, 1, 2, 3, 4, 5, 6);
        UITexture[] overlays = { GTGuiTextures.PRESS_OVERLAY_2, GTGuiTextures.PRESS_OVERLAY_4,
                GTGuiTextures.PRESS_OVERLAY_1 };
        int[] x = { 16, 34, 52 };
        for (int i = 0; i < 6; i++) {
            checkSlot(press.slots.get(i), false, false, i, x[i % 3], i < 3 ? 15 : 33, overlays[i % 3]);
        }
        checkSlot(press.slots.get(6), false, true, 0, 106, 24, GTGuiTextures.PRESS_OVERLAY_3);
        checkProgress(press, GTGuiTextures.PROGRESS_BAR_COMPRESS, 78, 23, 20, 20);
    }

    @Test
    void expandedPressGridOmitsPaddingAndKeepsExtraInputsUncolored() {
        JeiRecipeLayout.Builder layout = JeiRecipeLayout.builder();
        FormingPressUI.addItemGrid(layout, false, 7, 0);
        FormingPressUI.addItemGrid(layout, true, 2, 0);
        JeiRecipeLayout press = layout.build();
        assertEquals(9, press.slots.size());
        assertEquals(7, press.slots.get(7).heiIndex(7, 0));
        assertEquals(8, press.slots.get(8).heiIndex(7, 0));
        checkSlot(press.slots.get(0), false, false, 0, 16, 6, GTGuiTextures.PRESS_OVERLAY_2);
        checkSlot(press.slots.get(6), false, false, 6, 16, 42, null);
        checkSlot(press.slots.get(7), false, true, 0, 106, 24, GTGuiTextures.PRESS_OVERLAY_3);
        checkSlot(press.slots.get(8), false, true, 1, 124, 24, GTGuiTextures.PRESS_OVERLAY_3);
    }
}
