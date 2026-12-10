package gregtech.api.items.itemhandlers;

import gregtech.api.capability.IMultipleNotifiableHandler;
import gregtech.api.capability.INotifiableHandler;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.common.covers.filter.ItemFilterContainer;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.Collections;

/**
 * 输出物品过滤包装 Handler —— 在 insertItem 时检查过滤器，不匹配的物品将被拒绝。
 * extractItem / getStackInSlot 不受过滤影响，玩家可正常取出所有已放入的物品。
 */
public class FilteredExportItemHandler implements IItemHandlerModifiable,
                                          IMultipleNotifiableHandler, INotifiableHandler, ISlotModifiableHandler {

    private final IItemHandlerModifiable delegate;
    private final ItemFilterContainer filter;

    public FilteredExportItemHandler(IItemHandlerModifiable delegate, ItemFilterContainer filter) {
        this.delegate = delegate;
        this.filter = filter;
    }

    @Override
    public int getSlots() {
        return delegate.getSlots();
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        return delegate.getStackInSlot(slot);
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (!filter.test(stack)) return stack;
        return delegate.insertItem(slot, stack, simulate);
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        return delegate.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return delegate.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        return (filter == null || filter.test(stack)) && delegate.isItemValid(slot, stack);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        delegate.setStackInSlot(slot, stack);
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        return ItemHandlerList.isSlotModifiable(delegate, slot);
    }

    @Override
    public boolean hasReadOnlyItemValidity(int slot) {
        return filter != null && ItemHandlerList.hasReadOnlyItemValidity(delegate, slot);
    }

    @Override
    public int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
        if (filter == null) return -1;
        return filter.test(stack) ? ItemHandlerList.checkEmptiedSlotValidity(delegate, slot, stack) : 0;
    }

    @Override
    public @NotNull Collection<INotifiableHandler> getBackingNotifiers() {
        if (delegate instanceof IMultipleNotifiableHandler multi) {
            return multi.getBackingNotifiers();
        }
        if (delegate instanceof INotifiableHandler notifiable) {
            return Collections.singletonList(notifiable);
        }
        return Collections.emptyList();
    }

    @Override
    public void addNotifiableMetaTileEntity(MetaTileEntity metaTileEntity) {
        for (INotifiableHandler notifier : getBackingNotifiers()) {
            notifier.addNotifiableMetaTileEntity(metaTileEntity);
        }
    }

    @Override
    public void removeNotifiableMetaTileEntity(MetaTileEntity metaTileEntity) {
        for (INotifiableHandler notifier : getBackingNotifiers()) {
            notifier.removeNotifiableMetaTileEntity(metaTileEntity);
        }
    }
}
