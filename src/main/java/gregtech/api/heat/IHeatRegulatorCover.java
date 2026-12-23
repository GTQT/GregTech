package gregtech.api.heat;

import gregtech.api.capability.IHeatable;

public interface IHeatRegulatorCover {

    enum ThermalStatus {
        IDLE, PASSING, FLUX_CAPPED, TEMP_CEILING, SOURCE_OVERHEAT, REDSTONE_OFF, MANUAL_OFF, HYSTERESIS_HOLD
    }

    default boolean isPassAllowed() {
        return true;
    }

    /**
     * Observe the receiver before and after a real delivery. Only the receiver's own inlet has a
     * persistent latch. Upstream covers can serve multiple receivers with one shared quota.
     */
    default boolean allowsHeatTarget(IHeatable target, boolean receiverFace, long worldTick, boolean simulate) {
        return allowsHeatTarget(target, receiverFace, worldTick, simulate, 0.0);
    }

    default boolean allowsHeatTarget(IHeatable target, boolean receiverFace, long worldTick, boolean simulate,
                                     double minStepHu) {
        return true;
    }

    default void recordThermalFeedback(long worldTick, ThermalStatus status) {}

    default double getPassedHuThisTick(long worldTick) {
        return 0;
    }

    default void recordPassedHu(long worldTick, double totalHu) {}

    // Fractional deliveries can spend a previous whole-HU charge without a new debit.
    default void commitHeatOffer(long chargeHu, double passedHu, int sourceTempK, long worldTick) {
        if (chargeHu > 0 && filterHeatOffer(chargeHu, sourceTempK, worldTick, false) != chargeHu) {
            throw new IllegalStateException("Regulator violated simulated quota");
        }
    }

    long filterHeatOffer(long offeredHu, int sourceTempK, long worldTick, boolean simulate);

    int getMaxAllowedTargetTempK();
}
