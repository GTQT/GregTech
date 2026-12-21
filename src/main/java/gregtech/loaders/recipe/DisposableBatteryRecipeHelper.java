package gregtech.loaders.recipe;

import gregtech.api.GTValues;

import org.jetbrains.annotations.Nullable;

final class DisposableBatteryRecipeHelper {

    static final double DISPLAY_LOSS_RATIO = 0.10D;

    private DisposableBatteryRecipeHelper() {}

    static int tierForMappingName(@Nullable String mappingName) {
        if ("ZINC_MANGANESE".equals(mappingName)) return GTValues.LV;
        if ("LITHIUM_MANGANESE".equals(mappingName)) return GTValues.MV;
        if ("NICKEL_CADMIUM".equals(mappingName)) return GTValues.HV;
        if ("LEAD_ACID".equals(mappingName)) return GTValues.EV;
        if ("VANADIUM_FLOW".equals(mappingName)) return GTValues.IV;
        if ("LFP".equals(mappingName)) return GTValues.LuV;
        if ("LCO".equals(mappingName)) return GTValues.ZPM;
        if ("NMC".equals(mappingName)) return GTValues.UV;
        throw new IllegalArgumentException("Unknown battery accumulator mapping: " + mappingName);
    }

    static long computeChargeEuCost(long euPerBucket, double lossRatio) {
        validateEuAndLoss(euPerBucket, lossRatio);
        double cost = (double) euPerBucket / (1.0D - lossRatio);
        return cost >= Long.MAX_VALUE ? Long.MAX_VALUE : (long) cost;
    }

    static long computeDischargeEuOutput(long euPerBucket, double lossRatio) {
        validateEuAndLoss(euPerBucket, lossRatio);
        return (long) ((double) euPerBucket * (1.0D - lossRatio));
    }

    static int computeDuration(long totalEu, long eut) {
        if (eut <= 0L) {
            throw new IllegalArgumentException("EUt must be positive: " + eut);
        }
        if (totalEu <= 0L) {
            return 1;
        }
        long ticks = totalEu / eut;
        if (ticks >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) ticks);
    }

    private static void validateEuAndLoss(long euPerBucket, double lossRatio) {
        if (euPerBucket <= 0L) {
            throw new IllegalArgumentException("euPerBucket must be positive: " + euPerBucket);
        }
        if (!Double.isFinite(lossRatio) || lossRatio < 0.0D || lossRatio >= 1.0D) {
            throw new IllegalArgumentException("lossRatio must be in [0.0, 1.0): " + lossRatio);
        }
    }
}
