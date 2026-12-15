package gregtech.api.util;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.util.virtualregistry.VirtualContainerRegistry;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;


public class ItemContainerSwitchShim implements IItemHandlerModifiable, ISlotModifiableHandler {

    IItemHandlerModifiable container;
    public ItemContainerSwitchShim(IItemHandlerModifiable container) {
        changeInventory(container);
    }

    public void changeInventory(IItemHandlerModifiable container) {
        this.container = container;
    }

    public @Nullable Object getInventoryIdentity() {
        Object virtualId = VirtualContainerRegistry.getContainerIdentity(this.container);
        return virtualId != null ? virtualId : this.container;
    }

    @ApiStatus.Internal
    public @Nullable IItemHandlerModifiable getBackingContainer() {
        return this.container;
    }

    @Override
    public int getSlots() {
        return this.container.getSlots();
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        return this.container.getStackInSlot(slot);
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack itemStack, boolean simulate) {
        return this.container.insertItem(slot, itemStack, simulate);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return this.container.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return this.container.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return this.container.isItemValid(slot, stack);
    }

    @Override
    public void setStackInSlot(int i, @NotNull ItemStack itemStack) {
        this.container.setStackInSlot(i, itemStack);
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        return ItemHandlerList.isSlotModifiable(this.container, slot);
    }

    @Override
    public boolean hasReadOnlyItemValidity(int slot) {
        return ItemHandlerList.hasReadOnlyItemValidity(this.container, slot);
    }

    @Override
    public int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
        return ItemHandlerList.checkEmptiedSlotValidity(this.container, slot, stack);
    }
}
