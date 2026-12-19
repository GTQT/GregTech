package gregtech.api.recipes.ui;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.gui.resources.TextureArea;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMapBuilder;
import gregtech.api.recipes.builders.SimpleRecipeBuilder;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.drawable.UITexture;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ProgressWidget;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class RecipeMapUIGridTest {

    private static IModuleManager prevModules;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void determineSlotsGridAndOverlayKeysCoverAllBranches() {
        assertArrayEquals(new int[] { 0, 0 }, RecipeMapUI.determineSlotsGrid(0));
        assertArrayEquals(new int[] { 1, 1 }, RecipeMapUI.determineSlotsGrid(1));
        assertArrayEquals(new int[] { 2, 1 }, RecipeMapUI.determineSlotsGrid(2));
        assertArrayEquals(new int[] { 3, 1 }, RecipeMapUI.determineSlotsGrid(3));
        assertArrayEquals(new int[] { 2, 2 }, RecipeMapUI.determineSlotsGrid(4));
        assertArrayEquals(new int[] { 3, 2 }, RecipeMapUI.determineSlotsGrid(5));
        assertArrayEquals(new int[] { 3, 3 }, RecipeMapUI.determineSlotsGrid(7));
        assertArrayEquals(new int[] { 3, 1, 2, 1 }, RecipeMapUI.determineSlotsGrid(3, 2));

        assertEquals(0, RecipeMapUI.computeOverlayKey(false, false, false));
        assertEquals(1, RecipeMapUI.computeOverlayKey(false, true, false));
        assertEquals(2, RecipeMapUI.computeOverlayKey(true, false, false));
        assertEquals(4, RecipeMapUI.computeOverlayKey(false, false, true));
        assertEquals(7, RecipeMapUI.computeOverlayKey(true, true, true));
        assertEquals(0, RecipeMapUI.computeKey(false, false));
        assertEquals(1, RecipeMapUI.computeKey(false, true));
        assertEquals(2, RecipeMapUI.computeKey(true, false));
        assertEquals(3, RecipeMapUI.computeKey(true, true));
    }

    private static final class CapturingUI extends RecipeMapUI<RecipeMap<?>> {
        UITexture capturedBar;
        ProgressWidget.Direction capturedDir;
        Consumer<Widget<?>> capturedExtra;

        CapturingUI(RecipeMap<?> m) {
            super(m, true, true, true, true);
        }

        @Override public void setProgressBarTexture(@NotNull UITexture t) {
            this.capturedBar = t;
            super.setProgressBarTexture(t);
        }

        @Override public void setProgressBarDirection(@NotNull ProgressWidget.Direction d) {
            this.capturedDir = d;
            super.setProgressBarDirection(d);
        }

        @Override public void setSpecialTexture(Consumer<Widget<?>> c) {
            this.capturedExtra = c;
            super.setSpecialTexture(c);
        }
    }

    @Test
    void recipeMapUiBuilderAppliesOverlaysProgressAndSpecialTexture() {
        RecipeMap<SimpleRecipeBuilder> map = new RecipeMap<>("s1_rmui_builder_map", new SimpleRecipeBuilder(),
                CapturingUI::new, 2, 3, 2, 3);
        CapturingUI ui = (CapturingUI) map.getRecipeMapUI();
        IDrawable icon = mock(IDrawable.class);
        UITexture bar = mock(UITexture.class);
        Consumer<Widget<?>> extra = w -> {};
        new RecipeMapUIBuilder(ui)
                .progressBar(bar, ProgressWidget.Direction.RIGHT)
                .itemSlotOverlay(icon, false).itemSlotOverlay(icon, 0, true)
                .itemSlotOverlay(icon, true, true).itemSlotOverlay(icon, true, false)
                .fluidSlotOverlay(icon, false).fluidSlotOverlay(icon, 0, true)
                .fluidSlotOverlay(icon, true, true).fluidSlotOverlay(icon, true, false)
                .specialTexture(extra);
        assertTrue(ui.usesMui2());
        assertSame(bar, ui.capturedBar);
        assertSame(ProgressWidget.Direction.RIGHT, ui.capturedDir);
        assertSame(extra, ui.capturedExtra);
        assertSame(icon, ui.getOverlayMap(false, false).get(0));
        assertSame(icon, ui.getOverlayMap(false, false).get(1));
        assertSame(icon, ui.getOverlayMap(true, false).get(0));
        assertSame(icon, ui.getOverlayMap(true, false).get(1));
        assertSame(icon, ui.getOverlayMap(true, false).get(2));
        assertSame(icon, ui.getOverlayMap(false, true).get(0));
        assertSame(icon, ui.getOverlayMap(true, true).get(0));
        assertSame(icon, ui.getOverlayMap(true, true).get(2));
    }

    @Test
    void calculatedGridComputesSingleRowAndStackedDimensions() {
        RecipeMapUI.CalculatedGrid single = RecipeMapUI.calculateGrid(
                new ItemStackHandler(2), new FluidTankList(false, new FluidTank(1000)));
        assertEquals(2, single.getItemCount());
        assertEquals(2, single.getItemHandler().getSlots());
        assertEquals(2, single.getItemGridWidth());
        assertEquals(1, single.getItemGridHeight());
        assertEquals(1, single.getFluidCount());
        assertEquals(1, single.getFluidHandler().getTanks());
        assertEquals(1, single.getFluidGridWidth());
        assertEquals(1, single.getFluidGridHeight());
        assertEquals(3, single.getMaxWidth());
        assertEquals(1, single.getMaxHeight());

        RecipeMapUI.CalculatedGrid stacked = RecipeMapUI.calculateGrid(
                new ItemStackHandler(3), new FluidTankList(false, new FluidTank(1000), new FluidTank(1000)));
        assertEquals(3, stacked.getMaxWidth());
        assertEquals(2, stacked.getMaxHeight());
    }

    @Test
    void recipeMapBuilderForwardsLegacySlotOverlaysToRecipeMapUi() {
        TextureArea itemOv = mock(TextureArea.class);
        TextureArea fluidOv = mock(TextureArea.class);
        RecipeMap<SimpleRecipeBuilder> map = new RecipeMapBuilder<>("s1_rmui_legacy_ov", new SimpleRecipeBuilder())
                .itemInputs(2).itemOutputs(1).fluidOutputs(2)
                .itemSlotOverlay(itemOv, false)
                .fluidSlotOverlay(fluidOv, true, true)
                .build();
        assertSame(itemOv, map.getRecipeMapUI().getOverlaysForSlot(false, false, false)[1]);
        assertSame(itemOv, map.getRecipeMapUI().getOverlaysForSlot(false, false, true)[1]);
        assertSame(fluidOv, map.getRecipeMapUI().getOverlaysForSlot(true, true, true)[1]);
        assertEquals(1, map.getRecipeMapUI().getOverlaysForSlot(true, true, false).length);
    }
}
