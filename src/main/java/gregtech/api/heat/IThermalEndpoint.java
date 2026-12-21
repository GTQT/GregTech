package gregtech.api.heat;

import gregtech.api.capability.impl.RecipeFailureCode;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public interface IThermalEndpoint {

    long getUsableHeat(int requiredTemperature);

    long tryConsumeHeat(long amount, int requiredTemperature, boolean simulate);

    @Nullable
    default SensibleHeatLedger getSensibleHeatLedger() {
        return null;
    }

    default double tryConsumeHeatExact(double amount, int requiredTemperature, boolean simulate) {
        if (amount <= 0 || amount >= 0x1p63 || amount != (long) amount) return 0;
        return tryConsumeHeat((long) amount, requiredTemperature, simulate);
    }

    @NotNull
    RecipeFailureCode getLastThermalFailure();

    @Nullable
    default OverheatWarning getOverheatWarning() {
        return null;
    }
}
