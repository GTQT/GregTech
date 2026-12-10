package gregtech.api.capability;

public interface ISlotModifiableHandler {

    boolean isSlotModifiable(int slot);

    default boolean hasReadOnlyItemValidity(int slot) {
        return false;
    }
}
