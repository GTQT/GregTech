package gregtech.common.crafting;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.DummyContainer;
import gregtech.common.items.behaviors.FacadeItem;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FacadeRecipeTest {

    private static IModuleManager prevModules;
    private static FacadeRecipe recipe;
    private static FacadeRecipe nullGroupRecipe;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        recipe = new FacadeRecipe(new ResourceLocation("gregtech", "s3_facade"),
                new ItemStack(Items.PAPER, 6), Ingredient.fromItem(Items.IRON_INGOT));
        nullGroupRecipe = new FacadeRecipe(null, new ItemStack(Items.PAPER, 6), Ingredient.fromItem(Items.IRON_INGOT));
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static InventoryCrafting grid(ItemStack... stacks) {
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 2, 2);
        for (int i = 0; i < stacks.length; i++) {
            inv.setInventorySlotContents(i, stacks[i]);
        }
        return inv;
    }

    @Test
    void matchesHandlesEmptyMissingDuplicateExtraAndValidGrids() {
        ItemStack plate = new ItemStack(Items.IRON_INGOT);
        ItemStack facade = new ItemStack(Blocks.DIRT);

        assertFalse(recipe.matches(grid(), null));
        assertFalse(recipe.matches(grid(plate), null));
        assertFalse(recipe.matches(grid(facade), null));
        assertFalse(recipe.matches(grid(plate, plate), null));
        assertFalse(recipe.matches(grid(facade, facade), null));
        assertFalse(recipe.matches(grid(plate, new ItemStack(Items.STICK)), null));
        assertFalse(recipe.matches(grid(new ItemStack(Items.STICK), new ItemStack(Items.ARROW)), null));
        assertFalse(recipe.matches(grid(plate, plate, facade), null));
        assertFalse(recipe.matches(grid(plate, facade, new ItemStack(Items.STICK)), null));
        assertTrue(recipe.matches(grid(plate, facade), null));
        assertTrue(recipe.matches(grid(facade, plate), null));
    }

    @Test
    void getCraftingResultMetadataAndGroupContractWork() {
        ItemStack out = recipe.getCraftingResult(grid(new ItemStack(Items.IRON_INGOT), new ItemStack(Blocks.DIRT)));
        assertEquals(6, out.getCount());
        assertEquals(Blocks.DIRT, Block.getBlockFromItem(FacadeItem.getFacadeStack(out).getItem()));

        ItemStack noFacadeOut = recipe.getCraftingResult(grid(new ItemStack(Items.IRON_INGOT)));
        assertTrue(noFacadeOut.getTagCompound() == null || !noFacadeOut.getTagCompound().hasKey("Facade"));

        ItemStack copy1 = recipe.getRecipeOutput();
        ItemStack copy2 = recipe.getRecipeOutput();
        assertNotSame(copy1, copy2);
        assertEquals(2, recipe.getIngredients().size());
        assertFalse(recipe.canFit(1, 1));
        assertTrue(recipe.canFit(1, 2));
        assertTrue(recipe.isDynamic());
        assertEquals("gregtech:s3_facade", recipe.getGroup());
        assertEquals("", nullGroupRecipe.getGroup());
    }

    @Test
    void facadeIngredientRejectsNullEmptyAndNonBlockStacks() {
        Ingredient facadeIng = recipe.getIngredients().get(1);
        assertFalse(facadeIng.apply(null));
        assertFalse(facadeIng.apply(ItemStack.EMPTY));
        assertFalse(facadeIng.apply(new ItemStack(Items.STICK)));
        assertTrue(facadeIng.apply(new ItemStack(Blocks.DIRT)));
    }
}
