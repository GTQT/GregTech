package gregtech.api.capability;

import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;

public interface ISlotModifiableHandler {

    boolean isSlotModifiable(int slot);

    default boolean hasReadOnlyItemValidity(int slot) {
        return false;
    }

    default int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
        return hasReadOnlyItemValidity(slot) ? 1 : -1;
    }

    default boolean isSlotInsertReversible(int slot) {
        return isSlotModifiable(slot);
    }

    /** Whether this slot can store rollback overflow. Actual insertion must still use the original handler. */
    default boolean hasReturnStorage(int slot) {
        return isSlotInsertReversible(slot);
    }
}
