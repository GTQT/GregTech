package gregtech.api.capability;

public interface ISlotModifiableHandler {

    boolean isSlotModifiable(int slot);

    default boolean isSlotInsertReversible(int slot) {
        return isSlotModifiable(slot);
    }
}
