package gregtech.common.metatileentities.electric;

import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.common.items.behaviors.ProgrammableCircuit;
import gregtech.common.metatileentities.electric.MetaTileEntityProgrammingProvider.ConfigSlotHandler;
import gregtech.common.metatileentities.electric.MetaTileEntityProgrammingProvider.VirtualInfiniteItemHandler;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgrammingProviderHandlersTest {

    private static IModuleManager previousModuleManager;
    private static ItemStack circuitStack;

    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        StandardMetaItem metaItem = new StandardMetaItem((short) 0);
        circuitStack = metaItem.addItem(1, "test_prog_circuit_provider")
                .addComponents(new ProgrammableCircuit())
                .getStackForm(1);
    }

    @AfterAll
    static void tearDown() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void configSlotHandlerInitializesWithMinimumOneAndSlotLimitOne() {
        ConfigSlotHandler zero = new ConfigSlotHandler(null, 0);
        ConfigSlotHandler sized = new ConfigSlotHandler(null, 3);
        assertEquals(1, zero.getSlots());
        assertEquals(3, sized.getSlots());
        assertEquals(1, sized.getSlotLimit(0));
    }

    @Test
    void configSlotHandlerExpandsAndShrinksAroundLastNonEmptySlot() {
        ConfigSlotHandler handler = new ConfigSlotHandler(null, 1);
        handler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 1));
        assertEquals(9, handler.getSlots());

        handler.setStackInSlot(4, new ItemStack(Items.GOLD_INGOT, 1));
        assertEquals(13, handler.getSlots());

        handler.setStackInSlot(4, ItemStack.EMPTY);
        assertEquals(9, handler.getSlots());

        handler.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(8, handler.getSlots());
    }

    @Test
    void virtualHandlerHandlesEmptyListAndBounds() {
        VirtualInfiniteItemHandler handler = new VirtualInfiniteItemHandler(Collections.emptyList());
        assertTrue(handler.isEmpty());
        assertEquals(0, handler.getSlots());
        assertEquals(Integer.MAX_VALUE, handler.getSlotLimit(0));
        assertTrue(handler.getStackInSlot(-1).isEmpty());
        assertTrue(handler.getStackInSlot(0).isEmpty());
        assertTrue(handler.extractItem(-1, 1, false).isEmpty());
        assertTrue(handler.extractItem(0, 1, false).isEmpty());
    }

    @Test
    void virtualHandlerReturnsCopiesWithInfiniteCountAndGuardsEmptyTemplate() {
        ItemStack template = new ItemStack(Items.IRON_INGOT, 1);
        VirtualInfiniteItemHandler handler = new VirtualInfiniteItemHandler(
                Arrays.asList(template, ItemStack.EMPTY));

        assertFalse(handler.isEmpty());
        assertEquals(2, handler.getSlots());
        ItemStack viewed = handler.getStackInSlot(0);
        assertEquals(Integer.MAX_VALUE, viewed.getCount());
        assertEquals(1, template.getCount());
        assertTrue(handler.getStackInSlot(1).isEmpty());
        assertTrue(handler.getStackInSlot(2).isEmpty());
    }

    @Test
    void virtualHandlerExtractRejectsNonPositiveAndEmptyAndPreservesTemplate() {
        ItemStack template = new ItemStack(Items.GOLD_INGOT, 1);
        VirtualInfiniteItemHandler handler = new VirtualInfiniteItemHandler(
                Arrays.asList(template, ItemStack.EMPTY));

        assertTrue(handler.extractItem(0, 0, false).isEmpty());
        assertTrue(handler.extractItem(0, -5, false).isEmpty());
        assertTrue(handler.extractItem(1, 4, false).isEmpty());
        assertTrue(handler.extractItem(2, 4, false).isEmpty());
        ItemStack extracted = handler.extractItem(0, 17, false);
        assertEquals(17, extracted.getCount());
        assertEquals(Items.GOLD_INGOT, extracted.getItem());
        assertEquals(1, template.getCount());
    }

    @Test
    void virtualHandlerInsertConsumesCircuitsAndRejectsOtherItems() {
        VirtualInfiniteItemHandler handler = new VirtualInfiniteItemHandler(Collections.emptyList());
        ItemStack other = new ItemStack(Items.DIAMOND, 3);

        assertTrue(handler.insertItem(0, circuitStack.copy(), false).isEmpty());
        assertEquals(3, handler.insertItem(0, other, false).getCount());

        handler.updateCircuits(Collections.singletonList(circuitStack.copy()));
        assertFalse(handler.isEmpty());
        assertEquals(1, handler.getSlots());
    }
}
