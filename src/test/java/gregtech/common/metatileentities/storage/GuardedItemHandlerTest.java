package gregtech.common.metatileentities.storage;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GuardedItemHandlerTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void inactiveHandlerReturnsSafeDefaultsForEveryMethod() {
        IItemHandler delegate = new ItemStackHandler(2);
        GuardedItemHandler guarded = new GuardedItemHandler(() -> false, () -> delegate);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 5);

        assertEquals(0, guarded.getSlots());
        assertTrue(guarded.getStackInSlot(0).isEmpty());
        assertSame(iron, guarded.insertItem(0, iron, false));
        assertTrue(guarded.extractItem(0, 1, false).isEmpty());
        assertEquals(0, guarded.getSlotLimit(0));
        assertFalse(guarded.isItemValid(0, iron));
        assertFalse(guarded.isSlotModifiable(0));
        assertFalse(guarded.isSlotInsertReversible(0));
    }

    @Test
    void activeHandlerRejectsOutOfBoundsAndNegativeSlots() {
        IItemHandler delegate = new ItemStackHandler(2);
        GuardedItemHandler guarded = new GuardedItemHandler(() -> true, () -> delegate);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT, 3);

        assertEquals(2, guarded.getSlots());
        for (int badSlot : new int[] { -1, 2, 10 }) {
            assertTrue(guarded.getStackInSlot(badSlot).isEmpty());
            assertSame(gold, guarded.insertItem(badSlot, gold, false));
            assertTrue(guarded.extractItem(badSlot, 1, false).isEmpty());
            assertEquals(0, guarded.getSlotLimit(badSlot));
            assertFalse(guarded.isItemValid(badSlot, gold));
            assertFalse(guarded.isSlotInsertReversible(badSlot));
        }
    }

    @Test
    void activeHandlerDelegatesValidSlotsAndChecksReversibility() {
        ItemStackHandler delegate = new ItemStackHandler(2);
        GuardedItemHandler guarded = new GuardedItemHandler(() -> true, () -> delegate);
        ItemStack iron = new ItemStack(Items.IRON_INGOT, 4);

        assertEquals(64, guarded.getSlotLimit(0));
        assertTrue(guarded.isItemValid(0, iron));
        assertTrue(guarded.insertItem(0, iron, false).isEmpty());
        assertEquals(4, guarded.getStackInSlot(0).getCount());
        assertEquals(3, guarded.extractItem(0, 3, true).getCount());
        assertEquals(4, guarded.getStackInSlot(0).getCount());
        assertEquals(3, guarded.extractItem(0, 3, false).getCount());
        assertEquals(1, guarded.getStackInSlot(0).getCount());
        assertFalse(guarded.isSlotModifiable(0));
        assertTrue(guarded.isSlotInsertReversible(0));
        assertTrue(guarded.isSlotInsertReversible(1));
    }

    @Test
    void isSlotInsertReversibleAndIsItemValidRespectDelegate() {
        IItemHandler nonModifiable = mock(IItemHandler.class);
        when(nonModifiable.getSlots()).thenReturn(1);
        when(nonModifiable.isItemValid(anyInt(), any(ItemStack.class))).thenReturn(false);
        GuardedItemHandler guarded = new GuardedItemHandler(() -> true, () -> nonModifiable);

        assertFalse(guarded.isItemValid(0, new ItemStack(Items.APPLE, 1)));
        assertFalse(guarded.isSlotInsertReversible(0));
        assertFalse(guarded.isSlotInsertReversible(-1));
        assertFalse(guarded.isSlotInsertReversible(1));
        assertFalse(guarded.isSlotModifiable(0));
        when(nonModifiable.isItemValid(anyInt(), any(ItemStack.class))).thenReturn(true);
        assertTrue(guarded.isItemValid(0, new ItemStack(Items.APPLE, 1)));
    }
}
