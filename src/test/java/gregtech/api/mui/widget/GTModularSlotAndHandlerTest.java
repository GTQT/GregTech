package gregtech.api.mui.widget;

import gregtech.api.items.itemhandlers.GTItemStackHandler;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTModularSlotAndHandlerTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void emptyHandPickupOnGTItemStackHandlerNormalizesToEmptyAndNotifiesOnce() {
        int[] notifications = { 0 };
        GTItemStackHandler handler = new GTItemStackHandler(null, 1) {
            @Override
            public void onContentsChanged(int slot) {
                super.onContentsChanged(slot);
                notifications[0]++;
            }
        };
        handler.setStackInSlot(0, new ItemStack(Items.PAPER, 1));
        notifications[0] = 0;

        GTModularSlot slot = new GTModularSlot(handler, 0);
        ItemStack pickedUp = slot.getStack().splitStack(1);
        slot.putStack(ItemStack.EMPTY);

        assertEquals(1, pickedUp.getCount());
        assertEquals(1, notifications[0]);
        assertTrue(handler.getStackInSlot(0).isEmpty());
        assertSame(ItemStack.EMPTY, handler.getStackInSlot(0));

        slot.putStack(ItemStack.EMPTY);
        assertEquals(1, notifications[0]);
    }

    @Test
    void gtItemStackHandlerSuppressesRedundantEmptyAndEqualWrites() {
        int[] notifications = { 0 };
        GTItemStackHandler handler = new GTItemStackHandler(null, 1) {
            @Override
            public void onContentsChanged(int slot) {
                super.onContentsChanged(slot);
                notifications[0]++;
            }
        };

        handler.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(0, notifications[0]);

        handler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        assertEquals(1, notifications[0]);

        handler.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 2));
        assertEquals(1, notifications[0]);

        handler.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(2, notifications[0]);
        assertSame(ItemStack.EMPTY, handler.getStackInSlot(0));

        handler.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(2, notifications[0]);
    }
}
