package gregtech.api.capability;

public enum CircuitQuote {
    ACCEPTED,
    UNAVAILABLE,
    INVALID_ORDER,
    CUSTOM_SLOT,
    BUSY,
    RECIPE_LOCKED,
    NO_CAPACITY;

    public boolean isAccepted() {
        return this == ACCEPTED;
    }
}
