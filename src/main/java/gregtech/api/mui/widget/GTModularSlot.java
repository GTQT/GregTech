package gregtech.api.mui.widget;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;

/**
 * {@link ModularSlot} normalizing in-place depleted item references ({@code count <= 0} but not
 * {@link ItemStack#EMPTY}) when {@link #putStack(ItemStack)} writes an empty stack back.
 *
 * <p>ModularUI 3.1.x mutates single-item slot stacks in-place via {@code splitStack(1)} during
 * empty-hand pickup and shift-transfer before calling {@code putStack(ItemStack.EMPTY)}. Without
 * normalization, {@code ItemStack.areItemStacksEqual(EMPTY, 0xItem)} returns {@code true} and skips
 * {@link IItemHandlerModifiable#setStackInSlot(int, ItemStack)} and dirty notifications.
 */
public class GTModularSlot extends ModularSlot {

    public GTModularSlot(IItemHandler itemHandler, int index) {
        super(itemHandler, index);
    }

    @Override
    public void putStack(@NotNull ItemStack stack) {
        if (stack.isEmpty() && getStack() != ItemStack.EMPTY &&
                getItemHandler() instanceof IItemHandlerModifiable modifiable) {
            modifiable.setStackInSlot(getSlotIndex(), ItemStack.EMPTY);
            onSlotChanged();
            if (isInitialized()) {
                getSyncHandler().checkUpdate();
            }
            return;
        }
        super.putStack(stack);
    }
}
