package gregtech.api.heat;

public interface IHeatRegulatorCover {

    enum ThermalStatus {
        IDLE, PASSING, FLUX_CAPPED, TEMP_CEILING, SOURCE_OVERHEAT, REDSTONE_OFF, MANUAL_OFF
    }

    default boolean isPassAllowed() {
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
