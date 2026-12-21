package gregtech.loaders.recipe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WoodRecipeHelperTest {

    @Test
    void outputCountsAndRecipeNameResolutionCoverAllModes() {
        assertEquals(2, WoodRecipeHelper.plankOutputCount(true));
        assertEquals(4, WoodRecipeHelper.plankOutputCount(false));
        assertEquals(4, WoodRecipeHelper.sawPlankOutputCount(true));
        assertEquals(6, WoodRecipeHelper.sawPlankOutputCount(false));
        assertEquals(2, WoodRecipeHelper.treatedStickOutputCount(true));
        assertEquals(4, WoodRecipeHelper.treatedStickOutputCount(false));

        assertEquals("oak_planks", WoodRecipeHelper.resolveRecipeName(null, null, "oak", "planks"));
        assertEquals("custom_planks", WoodRecipeHelper.resolveRecipeName(null, "custom_planks", "oak", "planks"));
        assertEquals("fp_oak_planks", WoodRecipeHelper.resolveRecipeName("fp", null, "oak", "planks"));
        assertEquals("fp_custom_planks", WoodRecipeHelper.resolveRecipeName("fp", "custom_planks", "oak", "planks"));
        assertEquals("oak_stairs", WoodRecipeHelper.resolveDefaultRecipeName(null, "oak", "stairs"));
        assertEquals("fp_oak_stairs", WoodRecipeHelper.resolveDefaultRecipeName("fp", "oak", "stairs"));
    }

    @Test
    void woodRecipePredicatesVerifyEveryConfigAndEntryFlag() {
        assertTrue(WoodRecipeHelper.shouldRemoveExistingRecipe(true, "oak_door"));
        assertFalse(WoodRecipeHelper.shouldRemoveExistingRecipe(false, "oak_door"));
        assertFalse(WoodRecipeHelper.shouldRemoveExistingRecipe(true, null));

        assertTrue(WoodRecipeHelper.shouldAddDefaultCraftRecipe(false, null));
        assertFalse(WoodRecipeHelper.shouldAddDefaultCraftRecipe(true, null));
        assertFalse(WoodRecipeHelper.shouldAddDefaultCraftRecipe(false, "oak_door"));

        assertTrue(WoodRecipeHelper.shouldAddSlabCraftRecipe(true, false));
        assertFalse(WoodRecipeHelper.shouldAddSlabCraftRecipe(false, false));
        assertFalse(WoodRecipeHelper.shouldAddSlabCraftRecipe(true, true));

        assertTrue(WoodRecipeHelper.shouldAddHardBoatRecipe(true, true));
        assertFalse(WoodRecipeHelper.shouldAddHardBoatRecipe(false, true));
        assertFalse(WoodRecipeHelper.shouldAddHardBoatRecipe(true, false));
    }

    @Test
    void charcoalFireproofAndFruitPredicatesEnforceAllGuards() {
        assertTrue(WoodRecipeHelper.shouldRemoveCharcoal(true, true));
        assertFalse(WoodRecipeHelper.shouldRemoveCharcoal(false, true));
        assertFalse(WoodRecipeHelper.shouldRemoveCharcoal(true, false));

        assertTrue(WoodRecipeHelper.shouldAddCharcoal(false, true));
        assertFalse(WoodRecipeHelper.shouldAddCharcoal(true, true));
        assertFalse(WoodRecipeHelper.shouldAddCharcoal(false, false));

        assertTrue(WoodRecipeHelper.shouldRemoveFireproofPlanks("fp", true, "oak_planks"));
        assertFalse(WoodRecipeHelper.shouldRemoveFireproofPlanks(null, true, "oak_planks"));
        assertFalse(WoodRecipeHelper.shouldRemoveFireproofPlanks("fp", false, "oak_planks"));
        assertFalse(WoodRecipeHelper.shouldRemoveFireproofPlanks("fp", true, null));

        assertTrue(WoodRecipeHelper.shouldRegisterFruitGrowth(false, false));
        assertFalse(WoodRecipeHelper.shouldRegisterFruitGrowth(true, false));
        assertFalse(WoodRecipeHelper.shouldRegisterFruitGrowth(false, true));
    }
}
