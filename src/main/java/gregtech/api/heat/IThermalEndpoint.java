package gregtech.api.heat;

import gregtech.api.capability.impl.RecipeFailureCode;

import org.jetbrains.annotations.NotNull;

public interface IThermalEndpoint {

    long getUsableHeat(int requiredTemperature);

    long tryConsumeHeat(long amount, int requiredTemperature, boolean simulate);

    @NotNull
    RecipeFailureCode getLastThermalFailure();
}
