package gregtech.common.crafting;

import gregtech.api.items.IDyeableItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.DummyContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DyeableRecipesTest {

    private static final class TestDyeableItem extends Item implements IDyeableItem {
        private final boolean container;
        private TestDyeableItem(boolean container) { this.container = container; }
        @Override public boolean shouldGetContainerItem() { return container; }
        @Override public Item getContainerItem() { return container ? Items.BOWL : null; }
        @Override public boolean hasContainerItem(ItemStack stack) { return container; }
    }

    private static IModuleManager prevModules;
    private static TestDyeableItem dyeable;
    private static TestDyeableItem noContainerDyeable;
    private static DyeableRecipes recipe;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        dyeable = new TestDyeableItem(true);
        noContainerDyeable = new TestDyeableItem(false);
        recipe = new DyeableRecipes();
        OreDictionary.registerOre("dyeRed", new ItemStack(Items.DYE, 1, 1));
        OreDictionary.registerOre("dyeBlue", new ItemStack(Items.DYE, 1, 4));
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static InventoryCrafting grid(ItemStack... stacks) {
        InventoryCrafting inv = new InventoryCrafting(new DummyContainer(), 3, 3);
        for (int i = 0; i < stacks.length; i++) {
            inv.setInventorySlotContents(i, stacks[i]);
        }
        return inv;
    }

    @Test
    void matchesCoversEmptyMissingItemsDuplicatesNonDyeAndValidCombo() {
        assertFalse(recipe.matches(grid(), null));
        assertFalse(recipe.matches(grid(new ItemStack(dyeable)), null));
        assertFalse(recipe.matches(grid(new ItemStack(Items.DYE, 1, 1)), null));
        assertFalse(recipe.matches(grid(new ItemStack(dyeable), new ItemStack(dyeable)), null));
        assertFalse(recipe.matches(grid(new ItemStack(dyeable), new ItemStack(Items.STICK)), null));
        assertTrue(recipe.matches(grid(new ItemStack(dyeable), new ItemStack(Items.DYE, 1, 1)), null));
    }

    @Test
    void getCraftingResultGuardsNoDyeDuplicateItemAndNonDye() {
        assertTrue(recipe.getCraftingResult(grid(new ItemStack(dyeable))).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(new ItemStack(dyeable), new ItemStack(dyeable),
                new ItemStack(Items.DYE, 1, 1))).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(new ItemStack(dyeable), new ItemStack(Items.STICK))).isEmpty());
        assertTrue(recipe.getCraftingResult(grid(new ItemStack(Items.DYE, 1, 1))).isEmpty());
    }

    @Test
    void getCraftingResultAppliesColorBlendsAndRejectsUnchangedColor() {
        ItemStack first = recipe.getCraftingResult(grid(new ItemStack(dyeable, 3), new ItemStack(Items.DYE, 1, 1)));
        assertFalse(first.isEmpty());
        assertEquals(1, first.getCount());
        assertTrue(dyeable.hasColor(first));
        int redColor = dyeable.getColor(first);
        assertEquals(0xB02E26, redColor);

        assertTrue(recipe.getCraftingResult(grid(first, new ItemStack(Items.DYE, 1, 1))).isEmpty());

        ItemStack blended = recipe.getCraftingResult(grid(first, new ItemStack(Items.DYE, 1, 4)));
        assertFalse(blended.isEmpty());
        assertEquals(0xAD5398, dyeable.getColor(blended));
    }

    @Test
    void getRemainingItemsRespectsShouldGetContainerItem() {
        var withCont = recipe.getRemainingItems(grid(new ItemStack(dyeable), new ItemStack(Items.STICK)));
        assertEquals(Items.BOWL, withCont.get(0).getItem());
        assertTrue(withCont.get(1).isEmpty());

        var withoutCont = recipe.getRemainingItems(grid(new ItemStack(noContainerDyeable)));
        assertTrue(withoutCont.get(0).isEmpty());
    }
}
