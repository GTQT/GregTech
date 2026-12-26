package gregtech.api.fluids;

import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.fluids.store.FluidStorageKeys;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public enum FluidPressure {

    HIGH,
    LOW,
    STANDARD;

    public @NotNull FluidStorageKey getStorageKey() {
        switch (this) {
            case HIGH:
                return FluidStorageKeys.HIGH_PRESSURE;
            case LOW:
                return FluidStorageKeys.LOW_PRESSURE;
            case STANDARD:
                return FluidStorageKeys.STANDARD_PRESSURE;
            default:
                throw new IllegalStateException("Unexpected FluidPressure: " + this);
        }
    }

    public static boolean isPressureKey(@Nullable FluidStorageKey key) {
        return key != null && (key.equals(FluidStorageKeys.HIGH_PRESSURE) ||
                key.equals(FluidStorageKeys.LOW_PRESSURE) ||
                key.equals(FluidStorageKeys.STANDARD_PRESSURE));
    }
}
