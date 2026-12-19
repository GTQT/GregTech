package gregtech.api.recipes;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.Ingredient;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModHandlerPureTest {

    private enum SampleEnum {
        ENTRY
    }

    private static IModuleManager prevModules;
    private static boolean prevHasInvalid;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        prevHasInvalid = ModHandler.hasInvalidRecipe;
    }

    @AfterEach
    void restoreFlag() {
        ModHandler.hasInvalidRecipe = prevHasInvalid;
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void isMaterialWoodAndEmptySmeltingInputsReturnSafeDefaults() {
        assertFalse(ModHandler.isMaterialWood((Material) null));
        assertSame(ItemStack.EMPTY, ModHandler.getSmeltingOutput(ItemStack.EMPTY));
        assertNull(ModHandler.getRecipeOutput(null).getLeft());
        assertSame(ItemStack.EMPTY, ModHandler.getRecipeOutput(null).getRight());
        assertSame(ItemStack.EMPTY, ModHandler.getRecipeOutput(null, new ItemStack[0]).getRight());
    }

    @Test
    void finalizeIngredientConvertsSupportedTypesAndRejectsUnsupported() {
        StandardMetaItem meta = new StandardMetaItem();
        MetaItem<?>.MetaValueItem metaVal = meta.addItem(1, "s3_mh_meta");
        Ingredient ing = Ingredient.fromItem(Items.STICK);
        ItemStack stack = new ItemStack(Items.COAL);

        assertEquals(metaVal.getStackForm().getItem(), ((ItemStack) ModHandler.finalizeIngredient(metaVal)).getItem());
        assertEquals("ENTRY", ModHandler.finalizeIngredient(SampleEnum.ENTRY));
        assertEquals(OrePrefix.dust.name(), ModHandler.finalizeIngredient(OrePrefix.dust));
        assertEquals("dust", ModHandler.finalizeIngredient(new UnificationEntry(OrePrefix.dust)));
        assertSame(stack, ModHandler.finalizeIngredient(stack));
        assertSame(Items.STICK, ModHandler.finalizeIngredient(Items.STICK));
        assertSame(Blocks.STONE, ModHandler.finalizeIngredient(Blocks.STONE));
        assertEquals("ingotIron", ModHandler.finalizeIngredient("ingotIron"));
        assertEquals('A', ModHandler.finalizeIngredient('A'));
        assertEquals(Boolean.TRUE, ModHandler.finalizeIngredient(Boolean.TRUE));
        assertSame(ing, ModHandler.finalizeIngredient(ing));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ModHandler.finalizeIngredient(123));
        assertTrue(ex.getMessage().contains("Integer"));
    }

    @Test
    void finalizeShapedRecipeInputHandlesAllStringsAndRejectsOversizedRow() {
        Object[] allStrings = ModHandler.finalizeShapedRecipeInput("A", "BB");
        assertEquals(2, allStrings.length);
        assertEquals("A", allStrings[0]);
        assertEquals("BB", allStrings[1]);

        Object[] many = new Object[135];
        many[0] = "A";
        for (int i = 1; i < many.length; i += 2) {
            many[i] = 'A';
            many[i + 1] = Items.STICK;
        }
        assertEquals(135, ModHandler.finalizeShapedRecipeInput(many).length);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ModHandler.finalizeShapedRecipeInput("ABCD", 'A', Items.STICK));
        assertTrue(ex.getMessage().contains("Index: 1"));
    }

    @Test
    void smeltingRoundTripAndErroredFlagWorkWithoutRegistryLeaks() {
        Item raw = new Item();
        Item cooked = new Item();
        ItemStack in = new ItemStack(raw);
        ItemStack out = new ItemStack(cooked);
        try {
            ModHandler.addSmeltingRecipe(in, out, 0.5f);
            assertEquals(cooked, ModHandler.getSmeltingOutput(in).getItem());
            assertTrue(ModHandler.removeFurnaceSmelting(in));
            assertFalse(ModHandler.removeFurnaceSmelting(in));
        } finally {
            FurnaceRecipes.instance().getSmeltingList().entrySet().removeIf(e -> e.getKey().getItem() == raw);
        }

        ModHandler.hasInvalidRecipe = false;
        boolean errFlag = ModHandler.setErroredInvalidRecipe("s3_test_invalid");
        assertTrue(ModHandler.hasInvalidRecipe);
        assertEquals(ModHandler.ERROR_ON_INVALID_RECIPE, errFlag);
    }

    @Test
    void addShapelessRecipeReportsElementTypeNotArrayType() {
        ModHandler.hasInvalidRecipe = false;
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ModHandler.addShapelessRecipe("s3_mh_bad_shapeless", new ItemStack(Items.STICK), 42));
        assertTrue(ex.getMessage().startsWith("Integer "), ex.getMessage());
        assertFalse(ex.getMessage().contains("Object[]"));
    }
}
