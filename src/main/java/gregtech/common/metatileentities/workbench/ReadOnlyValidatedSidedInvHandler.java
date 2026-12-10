package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerDelegate;

import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.wrapper.SidedInvWrapper;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class ReadOnlyValidatedSidedInvHandler extends ItemHandlerDelegate
        implements IItemHandlerModifiable, ISlotModifiableHandler {

    private final ISidedInventory sided;
    private final SidedInvWrapper sidedWrapper;
    @Nullable
    private final EnumFacing side;

    ReadOnlyValidatedSidedInvHandler(@NotNull ISidedInventory sided,
                                     @NotNull SidedInvWrapper sidedWrapper,
                                     @Nullable EnumFacing side) {
        super(sidedWrapper);
        this.sided = sided;
        this.sidedWrapper = sidedWrapper;
        this.side = side;
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        sidedWrapper.setStackInSlot(slot, stack);
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        return slot >= 0 && slot < sidedWrapper.getSlots();
    }

    @Override
    public boolean hasReadOnlyItemValidity(int slot) {
        return isSlotModifiable(slot);
    }

    @Override
    public int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
        return isSlotModifiable(slot) && isItemValid(slot, stack) && getSlotLimit(slot) > 0 ? 1 : 0;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        if (slot < 0) {
            return false;
        }
        int invSlot = SidedInvWrapper.getSlot(sided, slot, side);
        return invSlot != -1
                && sided.isItemValidForSlot(invSlot, stack)
                && sided.canInsertItem(invSlot, stack, side);
    }
}
