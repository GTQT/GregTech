package gregtech.api.fluids;

import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.fluids.store.FluidStorageKeys;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public enum FluidTemperature {

    HIGH,
    LOW,
    STANDARD;

    public @NotNull FluidStorageKey getStorageKey() {
        switch (this) {
            case HIGH:
                return FluidStorageKeys.HIGH_TEMPERATURE;
            case LOW:
                return FluidStorageKeys.LOW_TEMPERATURE;
            case STANDARD:
                return FluidStorageKeys.STANDARD_TEMPERATURE;
            default:
                throw new IllegalStateException("Unexpected FluidTemperature: " + this);
        }
    }

    public static boolean isTemperatureKey(@Nullable FluidStorageKey key) {
        return key != null && (key.equals(FluidStorageKeys.HIGH_TEMPERATURE) ||
                key.equals(FluidStorageKeys.LOW_TEMPERATURE) ||
                key.equals(FluidStorageKeys.STANDARD_TEMPERATURE));
    }
}
