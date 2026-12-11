package gregtech.common.inventory.handlers;

import gregtech.api.capability.ISlotModifiableHandler;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

public class SingleItemStackHandler extends ItemStackHandler implements ISlotModifiableHandler {

    public SingleItemStackHandler(int size) {
        super(size);
    }

    public SingleItemStackHandler(ItemStack itemStack) {
        super(1);
        setStackInSlot(0, itemStack);
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        return slot >= 0 && slot < getSlots();
    }

    @Override
    public boolean hasReadOnlyItemValidity(int slot) {
        return getClass() == SingleItemStackHandler.class && isSlotModifiable(slot);
    }
}
