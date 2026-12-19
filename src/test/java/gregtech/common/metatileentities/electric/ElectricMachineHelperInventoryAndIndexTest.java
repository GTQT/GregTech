package gregtech.common.metatileentities.electric;

import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.ingredients.GTRecipeInput;
import gregtech.api.recipes.ingredients.GTRecipeItemInput;
import gregtech.api.recipes.properties.RecipePropertyStorageImpl;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectricMachineHelperInventoryAndIndexTest {

    private static IModuleManager previousModuleManager;
    private static Item zeroLimitItem;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        zeroLimitItem = new Item() {
            @Override
            public int getItemStackLimit(ItemStack stack) {
                return 0;
            }
        };
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void collapseInventoryHandlesZeroSlotHandler() {
        ItemStackHandler empty = new ItemStackHandler(0);
        ElectricMachineHelper.collapseInventorySlotContents(empty);
        assertEquals(0, empty.getSlots());
    }

    @Test
    void collapseInventoryMergesStacksAndClearsTrailingSlots() {
        ItemStackHandler handler = new ItemStackHandler(4);
        handler.setStackInSlot(0, ItemStack.EMPTY);
        handler.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 40));
        handler.setStackInSlot(2, ItemStack.EMPTY);
        handler.setStackInSlot(3, new ItemStack(Items.IRON_INGOT, 34));

        ElectricMachineHelper.collapseInventorySlotContents(handler);

        assertEquals(64, handler.getStackInSlot(0).getCount());
        assertEquals(10, handler.getStackInSlot(1).getCount());
        assertTrue(handler.getStackInSlot(2).isEmpty());
        assertTrue(handler.getStackInSlot(3).isEmpty());
    }

    @Test
    void collapseInventoryGuardsNonPositiveMaxStackSize() {
        ItemStackHandler handler = new ItemStackHandler(3);
        handler.setStackInSlot(0, new ItemStack(zeroLimitItem, 2));
        handler.setStackInSlot(1, new ItemStack(zeroLimitItem, 1));

        ElectricMachineHelper.collapseInventorySlotContents(handler);

        assertEquals(1, handler.getStackInSlot(0).getCount());
        assertEquals(1, handler.getStackInSlot(1).getCount());
        assertEquals(1, handler.getStackInSlot(2).getCount());
    }

    @Test
    void buildAutoChiselInputIndexHandlesNullAndEmptyInputs() {
        assertTrue(ElectricMachineHelper.buildAutoChiselInputIndex(null).isEmpty());
        assertTrue(ElectricMachineHelper.buildAutoChiselInputIndex(Collections.emptyList()).isEmpty());
        assertTrue(ElectricMachineHelper.buildAutoChiselInputIndex(Collections.singletonList(null)).isEmpty());
    }

    @Test
    void buildAutoChiselInputIndexDeduplicatesVariantsAndSkipsNonConsumable() {
        ItemStack variant0 = new ItemStack(Items.IRON_INGOT, 1, 0);
        ItemStack variant1 = new ItemStack(Items.IRON_INGOT, 1, 1);
        GTRecipeInput nonConsumable = new GTRecipeItemInput(new ItemStack(Items.GOLD_INGOT, 1)).setNonConsumable();
        GTRecipeInput firstConsumable = new GTRecipeItemInput(
                new ItemStack[] { variant0, variant1, ItemStack.EMPTY }, 1);
        GTRecipeInput secondConsumable = new GTRecipeItemInput(new ItemStack(Items.DIAMOND, 1));
        Recipe recipe = RecipeUnitTestFixtures.recipe(
                Arrays.asList(nonConsumable, firstConsumable, secondConsumable), 20, 16,
                new RecipePropertyStorageImpl());

        Map<Item, List<Recipe>> index = ElectricMachineHelper.buildAutoChiselInputIndex(
                Collections.singletonList(recipe));

        assertEquals(1, index.size());
        assertEquals(Collections.singletonList(recipe), index.get(Items.IRON_INGOT));
        assertThrows(UnsupportedOperationException.class, () -> index.get(Items.IRON_INGOT).add(recipe));
        assertThrows(UnsupportedOperationException.class, () -> index.remove(Items.IRON_INGOT));
    }

    @Test
    void buildAutoChiselInputIndexPreservesDistinctRecipesForSameItem() {
        GTRecipeInput input = new GTRecipeItemInput(new ItemStack(Items.IRON_INGOT, 1));
        Recipe first = RecipeUnitTestFixtures.recipe(
                Collections.singletonList(input), 20, 16,
                new RecipePropertyStorageImpl());
        Recipe second = RecipeUnitTestFixtures.recipe(
                Collections.singletonList(input), 20, 16,
                new RecipePropertyStorageImpl());

        Map<Item, List<Recipe>> index = ElectricMachineHelper.buildAutoChiselInputIndex(
                Arrays.asList(first, second));

        assertEquals(2, index.get(Items.IRON_INGOT).size());
        assertTrue(index.get(Items.IRON_INGOT).contains(first));
        assertTrue(index.get(Items.IRON_INGOT).contains(second));
    }

    @Test
    void buildAutoChiselInputIndexHandlesNullInputStacksArray() {
        boolean[] returnNull = { false };
        GTRecipeInput nullStacks = newNullStacksInput(returnNull);
        Recipe recipe = RecipeUnitTestFixtures.recipe(
                Collections.singletonList(nullStacks), 20, 16,
                new RecipePropertyStorageImpl());
        returnNull[0] = true;

        Map<Item, List<Recipe>> index = ElectricMachineHelper.buildAutoChiselInputIndex(
                Collections.singletonList(recipe));

        assertTrue(index.isEmpty());
    }

    private static GTRecipeInput newNullStacksInput(boolean[] returnNull) {
        return new GTRecipeInput() {
            @Override public ItemStack[] getInputStacks() { return returnNull[0] ? null : new ItemStack[0]; }
            @Override protected GTRecipeInput copy() { return this; }
            @Override public GTRecipeInput copyWithAmount(int amount) { return this; }
            @Override protected int computeHash() { return System.identityHashCode(this); }
            @Override public boolean equals(Object obj) { return obj == this; }
            @Override public boolean equalIgnoreAmount(GTRecipeInput input) { return input == this; }
        };
    }
}
