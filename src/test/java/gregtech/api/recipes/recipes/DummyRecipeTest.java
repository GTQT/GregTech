package gregtech.api.recipes.recipes;

import gregtech.api.util.DummyContainer;

import net.minecraft.init.Bootstrap;
import net.minecraft.inventory.InventoryCrafting;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DummyRecipeTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void dummyRecipeRejectsMatchesAndReturnsEmptyOutputs() {
        DummyRecipe recipe = new DummyRecipe();
        InventoryCrafting grid = new InventoryCrafting(new DummyContainer(), 3, 3);
        assertFalse(recipe.matches(grid, null));
        assertTrue(recipe.getCraftingResult(grid).isEmpty());
        assertFalse(recipe.canFit(3, 3));
        assertFalse(recipe.canFit(1, 1));
        assertTrue(recipe.getRecipeOutput().isEmpty());
    }
}
