package gregtech.api.recipes.ui;

import gregtech.api.mui.GTGuiTextures;
import gregtech.api.recipes.GCYMRecipeMaps;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.RecipeMaps;
import gregtech.api.recipes.ui.JeiRecipeLayout.Layer;
import gregtech.api.recipes.ui.JeiRecipeLayout.Slot;
import gregtech.api.recipes.ui.impl.CokeOvenUI;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessRecipeTestExtension.class)
class StandardRecipeMapLayoutTest {

    private static JeiRecipeLayout standard(RecipeMap<?> map, int itemsIn, int itemsOut, int fluidsIn, int fluidsOut,
                                            UITexture progress) {
        assertArrayEquals(new int[] { itemsIn, itemsOut, fluidsIn, fluidsOut },
                new int[] { map.getMaxInputs() + map.getExtraInput(), map.getMaxOutputs(),
                        map.getMaxFluidInputs(), map.getMaxFluidOutputs() });
        assertSame(RecipeMapUI.class, map.getRecipeMapUI().getClass());
        assertTrue(map.getRecipeMapUI().usesMui2());
        JeiRecipeLayout layout = JeiRecipeLayout.resolve(map.getRecipeMapUI(), itemsIn, itemsOut, fluidsIn, fluidsOut);
        assertNotNull(layout, map.getUnlocalizedName());
        assertEquals(itemsIn + itemsOut + fluidsIn + fluidsOut, layout.slots.size());
        assertEquals(176, layout.width);
        assertEquals(166, layout.templateHeight);
        assertEquals(140, layout.height(30));
        checkBar(layout, progress, Direction.RIGHT);
        return layout;
    }

    private static void checkBar(JeiRecipeLayout layout, UITexture texture, Direction direction) {
        assertEquals(1, layout.layers.size());
        Layer bar = layout.layers.get(0);
        assertSame(texture, bar.texture.apply(null));
        assertSame(direction, bar.direction);
        assertArrayEquals(new int[] { 78, 23, 20, 20 }, new int[] { bar.x, bar.y, bar.width, bar.height });
        assertEquals(0.5f, bar.fraction(5000, true));
        assertEquals(0f, bar.fraction(10000, true));
    }

    @Test
    void defaultArrowMapsKeepTheirOriginalCapacitiesAndBareSlots() {
        UITexture arrow = GTGuiTextures.PROGRESS_BAR_ARROW;
        for (JeiRecipeLayout layout : new JeiRecipeLayout[] {
                standard(RecipeMaps.BLAST_RECIPES, 3, 3, 1, 1, arrow),
                standard(RecipeMaps.PRIMITIVE_BLAST_FURNACE_RECIPES, 3, 3, 0, 0, arrow),
                standard(RecipeMaps.PYROLYSE_RECIPES, 2, 1, 1, 1, arrow),
                standard(RecipeMaps.VACUUM_RECIPES, 2, 2, 2, 2, arrow),
                standard(RecipeMaps.COMBS_PRODUCT, 3, 9, 2, 3, arrow),
                standard(RecipeMaps.ATTRACTOR_RECIPES, 1, 9, 1, 0, arrow) }) {
            for (Slot slot : layout.slots) assertNull(slot.overlay);
        }
    }

    @Test
    void fluidOnlyInputsUseThePrimaryGridAndOffsetFluidOutputIds() {
        JeiRecipeLayout fusion = standard(RecipeMaps.FUSION_RECIPES, 0, 0, 2, 1, GTGuiTextures.PROGRESS_BAR_FUSION);
        JeiRecipeLayout battery = standard(RecipeMaps.BATTERY_ACCUMULATOR_RECIPES, 0, 0, 1, 1,
                GTGuiTextures.PROGRESS_BAR_ARROW);
        assertEquals(34, fusion.slots.get(0).x);
        assertEquals(52, fusion.slots.get(1).x);
        assertEquals(52, battery.slots.get(0).x);
        for (JeiRecipeLayout layout : new JeiRecipeLayout[] { fusion, battery }) {
            int inputs = layout.slots.size() - 1;
            for (Slot slot : layout.slots) {
                assertTrue(slot.fluid);
                assertNull(slot.overlay);
                assertEquals(24, slot.y);
            }
            Slot output = layout.slots.get(inputs);
            assertTrue(output.output);
            assertEquals(106, output.x);
            assertEquals(inputs, output.heiIndex(0, inputs));
        }
    }

    @Test
    void implosionsReserveTheLastInputAndLastOutputForDistinctOverlays() {
        UITexture arrows = GTGuiTextures.PROGRESS_BAR_ARROW_MULTIPLE;
        JeiRecipeLayout normal = standard(RecipeMaps.IMPLOSION_RECIPES, 3, 2, 0, 0, arrows);
        JeiRecipeLayout electric = standard(RecipeMaps.ELECTRIC_IMPLOSION_RECIPES, 1, 2, 0, 0, arrows);
        assertSame(GTGuiTextures.IMPLOSION_OVERLAY_2, normal.slots.get(0).overlay);
        assertSame(GTGuiTextures.IMPLOSION_OVERLAY_2, normal.slots.get(1).overlay);
        for (JeiRecipeLayout layout : new JeiRecipeLayout[] { normal, electric }) {
            int firstOutput = layout.slots.size() - 2;
            assertSame(GTGuiTextures.IMPLOSION_OVERLAY_1, layout.slots.get(firstOutput - 1).overlay);
            assertNull(layout.slots.get(firstOutput).overlay);
            assertSame(GTGuiTextures.DUST_OVERLAY, layout.slots.get(firstOutput + 1).overlay);
        }
    }

    @Test
    void largeChemicalOverlaysStaySeparateAcrossAllFourGroups() {
        JeiRecipeLayout layout = standard(RecipeMaps.LARGE_CHEMICAL_RECIPES, 3, 3, 5, 4,
                GTGuiTextures.PROGRESS_BAR_ARROW_MULTIPLE);
        assertSame(GTGuiTextures.MOLECULAR_OVERLAY_1, layout.slots.get(0).overlay);
        assertSame(GTGuiTextures.MOLECULAR_OVERLAY_1, layout.slots.get(1).overlay);
        assertSame(GTGuiTextures.MOLECULAR_OVERLAY_2, layout.slots.get(2).overlay);
        for (int i = 3; i < 7; i++) assertSame(GTGuiTextures.MOLECULAR_OVERLAY_3, layout.slots.get(i).overlay);
        assertSame(GTGuiTextures.MOLECULAR_OVERLAY_4, layout.slots.get(7).overlay);
        for (int i = 8; i < 11; i++) assertSame(GTGuiTextures.VIAL_OVERLAY_1, layout.slots.get(i).overlay);
        for (int i = 11; i < 15; i++) assertSame(GTGuiTextures.VIAL_OVERLAY_2, layout.slots.get(i).overlay);
    }

    @Test
    void alloyBlastShiftsTheTwelveInputsAndLeavesItsOnlyOutputBare() {
        JeiRecipeLayout layout = standard(GCYMRecipeMaps.ALLOY_BLAST_RECIPES, 9, 0, 3, 1,
                GTGuiTextures.PROGRESS_BAR_ARROW);
        assertEquals(-3, layout.slots.get(0).y);
        for (int i = 0; i < 9; i++) assertSame(GTGuiTextures.FURNACE_OVERLAY_1, layout.slots.get(i).overlay);
        for (int i = 9; i < 12; i++) {
            assertSame(GTGuiTextures.FURNACE_OVERLAY_2, layout.slots.get(i).overlay);
            assertEquals(53, layout.slots.get(i).y);
        }
        assertEquals(52, layout.slots.get(9).x);
        assertEquals(16, layout.slots.get(11).x);
        assertNull(layout.slots.get(12).overlay);
    }

    @Test
    void subclassUsesStandardLayoutWithCustomHeightShiftAndExtraInputCapacity() {
        RecipeMap<?> map = RecipeMaps.ASSEMBLY_LINE_RECIPES;
        RecipeMapUI<?> ui = new RecipeMapUI<RecipeMap<?>>(map, true, true, true, true) {
            @Override public int getPropertyHeightShift() { return 37; }
        };
        int inputs = map.getMaxInputs() + map.getExtraInput();
        assertTrue(ui.usesMui2());
        JeiRecipeLayout original = JeiRecipeLayout.resolve(ui, inputs, 1, 4, 0);
        ui.buildMui2(b -> b.itemSlotOverlay(GTGuiTextures.DATA_ORB_OVERLAY, 16, false));
        JeiRecipeLayout configured = JeiRecipeLayout.resolve(ui, inputs, 1, 4, 0);
        for (JeiRecipeLayout layout : new JeiRecipeLayout[] { original, configured }) {
            assertNotNull(layout);
            assertEquals(147, layout.height(ui.getPropertyHeightShift()));
            assertEquals(22, layout.slots.size());
            assertEquals(17, layout.slots.get(21).heiIndex(inputs, 4));
        }
        assertNull(original.slots.get(16).overlay);
        assertSame(GTGuiTextures.DATA_ORB_OVERLAY, configured.slots.get(16).overlay);
    }

    @Test
    void explicitProviderOwnsItsTemplateRegardlessOfMachineProgressTexture() {
        CokeOvenUI<?> ui = new CokeOvenUI<>(RecipeMaps.COKE_OVEN_RECIPES);
        assertTrue(ui.usesMui2());
        JeiRecipeLayout original = JeiRecipeLayout.resolve(ui, 1, 1, 0, 1);
        ui.buildMui2(b -> b.progressBar(GTGuiTextures.PROGRESS_BAR_ARROW));
        JeiRecipeLayout configured = JeiRecipeLayout.resolve(ui, 1, 1, 0, 1);
        for (JeiRecipeLayout layout : new JeiRecipeLayout[] { original, configured }) {
            assertNotNull(layout);
            assertEquals(100, layout.templateHeight);
            assertSame(GTGuiTextures.PROGRESS_BAR_COKE_OVEN, layout.layers.get(0).texture.apply(null));
        }
    }

    @Test
    void explicitSteamTexturesSurviveWithoutInferringPressureFromTheSharedMap() {
        for (boolean steel : new boolean[] { false, true }) {
            UITexture progress = steel ? GTGuiTextures.PROGRESS_BAR_COMPRESS_STEEL :
                    GTGuiTextures.PROGRESS_BAR_COMPRESS_BRONZE;
            UITexture overlay = steel ? GTGuiTextures.COMPRESSOR_OVERLAY_STEEL :
                    GTGuiTextures.COMPRESSOR_OVERLAY_BRONZE;
            UITexture slot = steel ? GTGuiTextures.SLOT_STEEL : GTGuiTextures.SLOT_BRONZE;
            RecipeMapUI<?> ui = new RecipeMapUI<>(RecipeMaps.COMPRESSOR_RECIPES, true, true, true, true);
            ui.buildMui2(b -> b.progressBar(progress)
                    .itemSlotOverlay(overlay, 0, false)
                    .itemSlotOverlay(slot, 0, true));
            JeiRecipeLayout layout = JeiRecipeLayout.resolve(ui, 1, 1, 0, 0);
            assertNotNull(layout);
            checkBar(layout, progress, Direction.RIGHT);
            assertSame(overlay, layout.slots.get(0).overlay);
            assertSame(slot, layout.slots.get(1).overlay);
        }
    }

    @Test
    void sharedMachineMapsRetainDownwardCircularAndRightwardProgress() {
        JeiRecipeLayout hammer = JeiRecipeLayout.resolve(RecipeMaps.FORGE_HAMMER_RECIPES.getRecipeMapUI(), 1, 1, 0, 0);
        JeiRecipeLayout mixer = JeiRecipeLayout.resolve(RecipeMaps.MIXER_RECIPES.getRecipeMapUI(), 6, 1, 2, 1);
        assertNotNull(hammer);
        assertNotNull(mixer);
        checkBar(hammer, GTGuiTextures.PROGRESS_BAR_HAMMER, Direction.DOWN);
        checkBar(mixer, GTGuiTextures.PROGRESS_BAR_MIXER, Direction.CIRCULAR_CW);
        standard(RecipeMaps.COMPRESSOR_RECIPES, 1, 1, 0, 0, GTGuiTextures.PROGRESS_BAR_COMPRESS);
        standard(RecipeMaps.LATHE_RECIPES, 1, 2, 0, 0, GTGuiTextures.PROGRESS_BAR_LATHE);
        standard(RecipeMaps.ROASTER_RECIPES, 3, 3, 3, 3, GTGuiTextures.PROGRESS_BAR_ARROW);
    }
}
