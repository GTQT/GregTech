package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.GTValues;

final class RotorAndMaintenanceMath {

    static final int SPEED_INCREMENT = 1;
    static final int SPEED_DECREMENT = 3;
    static final double MIN_DURATION_MULTIPLIER = 0.9d;
    static final double MAX_DURATION_MULTIPLIER = 1.1d;

    private RotorAndMaintenanceMath() {}

    static int maxRotorSpeed(int tier) {
        return 2000 + 1000 * tier;
    }

    static int nextRotorSpeed(int currentSpeed, int maxSpeed, boolean controllerActive, boolean hasRotor) {
        if (controllerActive) {
            return currentSpeed < maxSpeed ? currentSpeed + SPEED_INCREMENT : currentSpeed;
        }
        if (!hasRotor || currentSpeed <= 0) {
            return 0;
        }
        return Math.max(0, currentSpeed - SPEED_DECREMENT);
    }

    static float rotorContactDamage(int currentSpeed) {
        return Math.min(1f, Math.max(0, currentSpeed) / 1000f);
    }

    static int holderPowerMultiplier(int tierDifference) {
        if (tierDifference < 0) {
            return -1;
        }
        return 1 << Math.min(30, tierDifference);
    }

    static int holderEfficiency(int tierDifference) {
        if (tierDifference < 0) {
            return -1;
        }
        return 100 + 10 * tierDifference;
    }

    static double sanitizeDurationMultiplier(boolean configurable, double currentMultiplier,
                                             double requestedMultiplier) {
        if (!configurable) {
            return 1.0d;
        }
        if (!Double.isFinite(requestedMultiplier)) {
            return currentMultiplier;
        }
        if (requestedMultiplier < MIN_DURATION_MULTIPLIER) {
            return MIN_DURATION_MULTIPLIER;
        }
        if (requestedMultiplier > MAX_DURATION_MULTIPLIER) {
            return MAX_DURATION_MULTIPLIER;
        }
        return requestedMultiplier;
    }

    static double timeMultiplier(double durationMultiplier) {
        if (durationMultiplier < 1.0d) {
            return -20.0d * durationMultiplier + 21.0d;
        }
        return -8.0d * durationMultiplier + 9.0d;
    }

    static int recoveryChance(int tier) {
        if (tier <= 1) {
            return 0;
        }
        if (tier >= 11) {
            return 100;
        }
        return (tier - 1) * 10;
    }

    static boolean shouldRecover(int recoveryChance, int roll0to99) {
        return recoveryChance >= 100 || recoveryChance > roll0to99;
    }

    static double pollutionReduction(int tier) {
        if (tier < 2) {
            return 1.0d;
        }
        return Math.max(0.0d, 1.0d - 0.125d * (tier - 1));
    }

    static int scaledRecoveryCount(int baseCount, int parallel) {
        if (baseCount <= 0 || parallel <= 0) {
            return 0;
        }
        long product = (long) baseCount * (long) parallel;
        return product > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) product;
    }

    static int mufflerInventorySize(int tier) {
        int clampedTier = Math.max(0, Math.min(GTValues.UHV, tier));
        int sizeRoot = 1 + clampedTier;
        return sizeRoot * sizeRoot;
    }
}
