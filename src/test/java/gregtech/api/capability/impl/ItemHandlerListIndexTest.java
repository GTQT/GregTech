package gregtech.api.capability.impl;

import net.minecraft.inventory.IInventory;
import net.minecraftforge.items.wrapper.InvWrapper;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ItemHandlerListIndexTest {

    @ParameterizedTest
    @ValueSource(ints = { 16, 17, 33 })
    void resolvesSlotRangesForOriginalAndEquivalentWrappers(int size) {
        InvWrapper[] handlers = new InvWrapper[size];
        for (int i = 0; i < size; i++) {
            handlers[i] = wrapper(i % 3 + 1);
        }
        ItemHandlerList list = new ItemHandlerList(handlers);
        int offset = 0;
        for (InvWrapper handler : handlers) {
            InvWrapper equivalent = new InvWrapper(handler.getInv());
            assertEquals(offset, list.getIndexOffset(handler));
            assertEquals(offset, list.getIndexOffset(equivalent));
            assertEquals(handler.getSlots(), list.getSlotCount(handler));
            assertEquals(handler.getSlots(), list.getSlotCount(equivalent));
            offset += handler.getSlots();
        }
        assertEquals(offset, list.getSlots());
        InvWrapper unknown = wrapper(1);
        assertEquals(-1, list.getIndexOffset(unknown));
        assertEquals(0, list.getSlotCount(unknown));
    }

    @ParameterizedTest
    @ValueSource(ints = { 16, 17, 33 })
    void rejectsRepeatedAndEquivalentWrappers(int size) {
        InvWrapper[] handlers = new InvWrapper[size];
        for (int i = 0; i < size - 1; i++) {
            handlers[i] = wrapper(1);
        }
        handlers[size - 1] = handlers[0];
        assertThrows(IllegalArgumentException.class, () -> new ItemHandlerList(handlers));

        handlers[size - 1] = new InvWrapper(handlers[0].getInv());
        assertThrows(IllegalArgumentException.class, () -> new ItemHandlerList(handlers));
    }

    private static InvWrapper wrapper(int slots) {
        IInventory inventory = mock(IInventory.class);
        when(inventory.getSizeInventory()).thenReturn(slots);
        return new InvWrapper(inventory);
    }
}
