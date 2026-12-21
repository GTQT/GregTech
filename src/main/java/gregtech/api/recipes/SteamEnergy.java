package gregtech.api.recipes;

import net.minecraftforge.fluids.Fluid;

import com.google.common.math.LongMath;
import org.jetbrains.annotations.Nullable;

public enum SteamEnergy {

    EXHAUST(1, 3, 10),
    STEAM(5, 3, 2),
    HIGH_PRESSURE(640, 200, 1),
    SUPERCRITICAL(20480, 6400, 1);

    private final int quarterEuPerLiter;
    private final int heatingEu;
    private final int heatingLiters;

    SteamEnergy(int quarterEuPerLiter, int heatingEu, int heatingLiters) {
        this.quarterEuPerLiter = quarterEuPerLiter;
        this.heatingEu = heatingEu;
        this.heatingLiters = heatingLiters;
    }

    public static @Nullable SteamEnergy forFluid(@Nullable Fluid fluid) {
        if (fluid == null) return null;
        switch (fluid.getName()) {
            case "steam_exhaust": return EXHAUST;
            case "steam": return STEAM;
            case "high_pressure_steam": return HIGH_PRESSURE;
            case "supercritical_steam": return SUPERCRITICAL;
            default: return null;
        }
    }

    public long maximumGeneration(int liters) {
        return (long) Math.max(0, liters) * quarterEuPerLiter / 4;
    }

    public long heatingCost(long liters) {
        if (liters <= 0) return 0;
        long whole = LongMath.saturatedMultiply(liters / heatingLiters, heatingEu);
        long remainder = liters % heatingLiters * heatingEu;
        return LongMath.saturatedAdd(whole, (remainder + heatingLiters - 1) / heatingLiters);
    }
}
