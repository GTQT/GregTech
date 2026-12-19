package gregtech.api.recipes.ingredients;

import gregtech.api.items.gui.PlayerInventoryHolder;
import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;
import gregtech.common.items.MetaItems;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IntCircuitIngredientTest {

    private static IModuleManager previousModuleManager;
    private static MetaItem<?>.MetaValueItem previousCircuit;
    private static MetaItem<?>.MetaValueItem circuitItem;

    @BeforeAll
    static void init() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        StandardMetaItem meta = new StandardMetaItem();
        circuitItem = meta.addItem(1, "s2_test_circuit");
        previousCircuit = MetaItems.INTEGRATED_CIRCUIT;
        MetaItems.INTEGRATED_CIRCUIT = circuitItem;
    }

    @AfterAll
    static void restore() {
        MetaItems.INTEGRATED_CIRCUIT = previousCircuit;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    @SuppressWarnings("deprecation")
    void circuitInputCachingBoundsAndDefaults() {
        IntCircuitIngredient c0 = IntCircuitIngredient.circuitInput(0);
        IntCircuitIngredient c32 = IntCircuitIngredient.circuitInput(32);
        assertSame(c0, IntCircuitIngredient.circuitInput(0));
        assertSame(c0, IntCircuitIngredient.getOrCreate(c0));
        assertTrue(c0.isCached());
        assertTrue(c0.isNonConsumable());
        assertEquals(1, c0.getAmount());
        assertEquals(1, c32.getAmount());
        assertEquals(GTRecipeInput.SORTING_ORDER_INT_CIRCUIT, c0.getSortingOrder());
        assertThrows(IndexOutOfBoundsException.class, () -> IntCircuitIngredient.circuitInput(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> IntCircuitIngredient.circuitInput(33));

        IntCircuitIngredient raw = new IntCircuitIngredient(5);
        assertEquals(GTRecipeInput.SORTING_ORDER_COMMON, raw.getSortingOrder());
        assertSame(raw, raw.setNBTMatchingCondition(NBTMatcher.ANY, NBTCondition.ANY));
        assertEquals(1, raw.copyWithAmount(99).getAmount());
        assertEquals(raw, raw.copy());
        assertEquals(raw.hashCode(), raw.copy().hashCode());
        assertEquals("1xcircuit(5)", raw.toString());
    }

    @Test
    void equalsAndEqualIgnoreAmountCompareConfigAndConsumable() {
        IntCircuitIngredient c5 = new IntCircuitIngredient(5);
        IntCircuitIngredient c5nc = (IntCircuitIngredient) c5.copy().setNonConsumable();
        IntCircuitIngredient c6 = new IntCircuitIngredient(6);

        assertEquals(c5, c5);
        assertNotEquals(c5, c5nc);
        assertNotEquals(c5, c6);
        assertNotEquals(c5, "other");
        assertTrue(c5.equalIgnoreAmount(c5));
        assertTrue(c5.equalIgnoreAmount(c5nc));
        assertFalse(c5.equalIgnoreAmount(c6));
        assertFalse(c5.equalIgnoreAmount(null));
    }

    @Test
    void acceptsStackHandlesNullMetaValueItemAndMatchesConfiguration() {
        IntCircuitIngredient c5 = new IntCircuitIngredient(5);
        ItemStack stack = circuitItem.getStackForm();
        IntCircuitIngredient.setCircuitConfiguration(stack, 5, circuitItem);

        assertFalse(c5.acceptsStack(null, circuitItem));
        assertFalse(c5.acceptsStack(stack, null));
        assertFalse(c5.acceptsStack(new ItemStack(Items.IRON_INGOT), circuitItem));
        assertTrue(c5.acceptsStack(stack, circuitItem));
        assertFalse(new IntCircuitIngredient(6).acceptsStack(stack, circuitItem));
    }

    @Test
    void setAndAdjustConfigurationValidateBoundsAndPreventOverflow() {
        ItemStack stack = circuitItem.getStackForm();
        ItemStack notCircuit = new ItemStack(Items.IRON_INGOT);
        assertThrows(IllegalArgumentException.class,
                () -> IntCircuitIngredient.setCircuitConfiguration(notCircuit, 1, circuitItem));
        assertThrows(IllegalArgumentException.class,
                () -> IntCircuitIngredient.setCircuitConfiguration(stack, -1, circuitItem));
        assertThrows(IllegalArgumentException.class,
                () -> IntCircuitIngredient.setCircuitConfiguration(stack, 33, circuitItem));

        IntCircuitIngredient.setCircuitConfiguration(stack, 10, circuitItem);
        assertEquals(10, IntCircuitIngredient.getCircuitConfiguration(stack, circuitItem));

        IntCircuitIngredient.adjustConfiguration(stack, Integer.MAX_VALUE, circuitItem);
        assertEquals(32, IntCircuitIngredient.getCircuitConfiguration(stack, circuitItem));

        IntCircuitIngredient.adjustConfiguration(stack, Integer.MIN_VALUE, circuitItem);
        assertEquals(0, IntCircuitIngredient.getCircuitConfiguration(stack, circuitItem));

        IntCircuitIngredient.adjustConfiguration(stack, 7, circuitItem);
        assertEquals(7, IntCircuitIngredient.getCircuitConfiguration(stack, circuitItem));

        IntCircuitIngredient.adjustConfiguration(notCircuit, 5, circuitItem);
        assertEquals(0, IntCircuitIngredient.getCircuitConfiguration(notCircuit, circuitItem));
    }

    @Test
    void publicWrappersAndPlayerInventoryHolderDelegateToSeams() {
        IntCircuitIngredient c5 = new IntCircuitIngredient(5);
        ItemStack[] stacks = c5.getInputStacks();
        assertSame(stacks, c5.getInputStacks());
        assertEquals(1, stacks.length);
        assertTrue(c5.acceptsStack(stacks[0]));
        assertFalse(new IntCircuitIngredient(6).acceptsStack(stacks[0]));
        assertFalse(c5.acceptsStack(new ItemStack(Items.IRON_INGOT)));
        assertTrue(IntCircuitIngredient.isIntegratedCircuit(stacks[0]));
        assertEquals(5, IntCircuitIngredient.getCircuitConfiguration(stacks[0]));

        ItemStack created = IntCircuitIngredient.getIntegratedCircuit(7);
        assertEquals(7, IntCircuitIngredient.getCircuitConfiguration(created));
        IntCircuitIngredient.setCircuitConfiguration(created, 8);
        IntCircuitIngredient.adjustConfiguration(created, 2);
        assertEquals(10, IntCircuitIngredient.getCircuitConfiguration(created));

        PlayerInventoryHolder holder = Mockito.mock(PlayerInventoryHolder.class);
        when(holder.getCurrentItem()).thenReturn(created);
        IntCircuitIngredient.adjustConfiguration(holder, 3);
        assertEquals(13, IntCircuitIngredient.getCircuitConfiguration(created));
        verify(holder).markAsDirty();
    }
}
