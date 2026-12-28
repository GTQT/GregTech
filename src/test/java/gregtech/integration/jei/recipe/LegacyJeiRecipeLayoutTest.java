package gregtech.integration.jei.recipe;

import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.widgets.SlotWidget;
import gregtech.api.gui.widgets.TankWidget;
import gregtech.api.recipes.GCYMRecipeMaps;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.ui.JeiRecipeLayout;
import gregtech.api.recipes.ui.RecipeMapUI;
import gregtech.testutil.HeadlessRecipeTestExtension;

import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@ExtendWith(HeadlessRecipeTestExtension.class)
class LegacyJeiRecipeLayoutTest {

    @Test
    void mixerKeepsItsBackgroundAndAllTenSlotsInTemplateOrder() {
        RecipeMap<?> mixer = RecipeMaps.MIXER_RECIPES;
        LegacyJeiRecipeLayout layout = new LegacyJeiRecipeLayout(mixer, () -> null);
        assertEquals(176, layout.width());
        assertEquals(110 + mixer.getRecipeMapUI().getPropertyHeightShift(), layout.height());

        List<Slot> slots = bind(layout);
        assertEquals(10, slots.size());
        slots.get(0).check(Kind.ITEM_IN, 0, 0, 17, 7, 16, 16);
        slots.get(1).check(Kind.ITEM_IN, 1, 1, 35, 7, 16, 16);
        slots.get(2).check(Kind.ITEM_IN, 2, 2, 53, 7, 16, 16);
        slots.get(3).check(Kind.ITEM_IN, 3, 3, 17, 25, 16, 16);
        slots.get(4).check(Kind.ITEM_IN, 4, 4, 35, 25, 16, 16);
        slots.get(5).check(Kind.ITEM_IN, 5, 5, 53, 25, 16, 16);
        slots.get(6).check(Kind.FLUID_IN, 0, 0, 53, 43, 16, 16);
        slots.get(7).check(Kind.FLUID_IN, 1, 1, 35, 43, 16, 16);
        slots.get(8).check(Kind.ITEM_OUT, 0, 6, 107, 25, 16, 16);
        slots.get(9).check(Kind.FLUID_OUT, 0, 2, 125, 25, 16, 16);
    }

    @Test
    void nativeLayoutsMatchLegacySlotOrderIdsAndIngredientBounds() {
        for (RecipeMap<?> map : new RecipeMap<?>[] {
                RecipeMaps.BLAST_RECIPES, RecipeMaps.FUSION_RECIPES, RecipeMaps.IMPLOSION_RECIPES,
                RecipeMaps.ELECTRIC_IMPLOSION_RECIPES, RecipeMaps.LARGE_CHEMICAL_RECIPES,
                RecipeMaps.PRIMITIVE_BLAST_FURNACE_RECIPES, RecipeMaps.PYROLYSE_RECIPES, RecipeMaps.VACUUM_RECIPES,
                RecipeMaps.COMBS_PRODUCT, RecipeMaps.ATTRACTOR_RECIPES, RecipeMaps.BATTERY_ACCUMULATOR_RECIPES,
                GCYMRecipeMaps.ALLOY_BLAST_RECIPES, RecipeMaps.MIXER_RECIPES, RecipeMaps.FORGE_HAMMER_RECIPES,
                RecipeMaps.COMPRESSOR_RECIPES, RecipeMaps.ROASTER_RECIPES }) {
            int items = map.getMaxInputs() + map.getExtraInput();
            int fluids = map.getMaxFluidInputs();
            JeiRecipeLayout layout = JeiRecipeLayout.resolve(map.getRecipeMapUI(), items, map.getMaxOutputs(),
                    fluids, map.getMaxFluidOutputs());
            assertNotNull(layout, map.getUnlocalizedName());
            LegacyJeiRecipeLayout legacy = new LegacyJeiRecipeLayout(map, () -> null);
            assertEquals(legacy.width(), layout.width);
            assertEquals(legacy.height(), layout.height(map.getRecipeMapUI().getPropertyHeightShift()));
            List<Slot> slots = bind(legacy);
            assertEquals(slots.size(), layout.slots.size(), map.getUnlocalizedName());
            for (int i = 0; i < slots.size(); i++) {
                JeiRecipeLayout.Slot slot = layout.slots.get(i);
                Kind kind = slot.fluid ? (slot.output ? Kind.FLUID_OUT : Kind.FLUID_IN) :
                        (slot.output ? Kind.ITEM_OUT : Kind.ITEM_IN);
                slots.get(i).check(kind, slot.index, slot.heiIndex(items, fluids), slot.x + 1, slot.y + 1, 16, 16);
            }
        }
    }

    @Test
    void customTemplateMatchesEntriesAndDelegatesButSkipsForeignHandlers() {
        CustomUI ui = new CustomUI();
        ui.setUsesMui2();
        assertNull(JeiRecipeLayout.resolve(ui, 2, 2, 3, 2));
        LegacyJeiRecipeLayout layout = ui.createLayout();
        assertEquals(179, layout.width());
        assertEquals(141, layout.height());
        assertEquals(16000, ui.output.fluidTank.getCapacity());

        List<Slot> slots = bind(layout);
        assertEquals(4, slots.size());
        slots.get(0).check(Kind.FLUID_OUT, 1, 4, 15, 20, 18, 20);
        slots.get(1).check(Kind.ITEM_IN, 1, 1, 7, 9, 16, 16);
        slots.get(2).check(Kind.FLUID_IN, 2, 2, 34, 5, 20, 19);
        slots.get(3).check(Kind.ITEM_OUT, 1, 3, 45, 9, 16, 16);
    }

    @Test
    void rebindingReadsLiveWidgetBoundsWithoutRebuildingOrReinitializing() {
        CustomUI ui = new CustomUI();
        LegacyJeiRecipeLayout layout = ui.createLayout();
        bind(layout).get(0).check(Kind.FLUID_OUT, 1, 4, 15, 20, 18, 20);

        ui.output.addSelfPosition(4, -1);
        ui.output.setFluidRenderOffset(1);
        List<Slot> rebound = bind(layout);
        assertEquals(4, rebound.size());
        rebound.get(0).check(Kind.FLUID_OUT, 1, 4, 17, 17, 22, 24);
        assertEquals(1, ui.builds);
        assertEquals(1, ui.initializations);
    }

    private static final class CustomUI extends RecipeMapUI<RecipeMap<?>> {

        private TankWidget output;
        private int builds;
        private int initializations;

        CustomUI() {
            super(RecipeMaps.CHEMICAL_RECIPES, false, false, false, false);
        }

        LegacyJeiRecipeLayout createLayout() {
            RecipeMap<?> map = recipeMap();
            RecipeMapUI<?> previous = map.getRecipeMapUI();
            try {
                map.setRecipeMapUI(this);
                return new LegacyJeiRecipeLayout(map, () -> null);
            } finally {
                map.setRecipeMapUI(previous);
            }
        }

        @Override
        public int getPropertyHeightShift() {
            return 30;
        }

        @Override
        public ModularUI.Builder createJeiUITemplate(IItemHandlerModifiable importItems,
                                                     IItemHandlerModifiable exportItems,
                                                     FluidTankList importFluids, FluidTankList exportFluids,
                                                     int yOffset) {
            builds++;
            output = new TankWidget(exportFluids.getTankAt(1).getDelegate(), 12, 17, 24, 26).setFluidRenderOffset(3);
            return ModularUI.defaultBuilder(179, 167)
                    .widget(new SlotWidget(new ItemStackHandler(2), 0, 1, 1))
                    .widget(output)
                    .widget(new TankWidget(new FluidTank(16000), 3, 5, 18, 18))
                    .widget(new SlotWidget(importItems, 1, 6, 8) {

                        @Override
                        public void initWidget() {
                            initializations++;
                        }
                    })
                    .widget(new TankWidget(importFluids.getTankAt(2), 34, 5, 20, 19).setFluidRenderOffset(0))
                    .widget(new SlotWidget(exportItems, 1, 44, 8));
        }
    }

    private static List<Slot> bind(LegacyJeiRecipeLayout layout) {
        List<Slot> slots = new ArrayList<>();
        layout.forEachSlot(
                (out, index, id, x, y, w, h) ->
                        slots.add(new Slot(out ? Kind.ITEM_OUT : Kind.ITEM_IN, index, id, x, y, w, h)),
                (out, index, id, x, y, w, h) ->
                        slots.add(new Slot(out ? Kind.FLUID_OUT : Kind.FLUID_IN, index, id, x, y, w, h)));
        return slots;
    }

    private enum Kind {
        ITEM_IN, ITEM_OUT, FLUID_IN, FLUID_OUT
    }

    private static final class Slot {

        private final Kind kind;
        private final int index, id;
        private final Rectangle bounds;

        Slot(Kind kind, int index, int id, int x, int y, int width, int height) {
            this.kind = kind;
            this.index = index;
            this.id = id;
            this.bounds = new Rectangle(x, y, width, height);
        }

        void check(Kind expectedKind, int expectedIndex, int expectedId, int x, int y, int width, int height) {
            assertEquals(expectedKind, kind);
            assertEquals(expectedIndex, index);
            assertEquals(expectedId, id);
            assertEquals(new Rectangle(x, y, width, height), bounds);
        }
    }
}
