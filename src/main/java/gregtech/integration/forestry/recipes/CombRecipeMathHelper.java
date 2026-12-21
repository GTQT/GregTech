package gregtech.integration.forestry.recipes;

import gregtech.api.GTValues;
import gregtech.api.unification.ore.OrePrefix;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

final class CombRecipeMathHelper {

    private CombRecipeMathHelper() {}

    static boolean isGuaranteedChance(float chance) {
        return chance >= 1.0f;
    }

    static int centrifugeChanceFromFloat(float chance) {
        return Math.max(1, Math.round(chance * 10000.0f));
    }

    @NotNull
    static OrePrefix resolveDustPrefix(int rawStackSize) {
        int clamped = Math.max(1, rawStackSize);
        if (clamped % 9 == 0) return OrePrefix.dust;
        if (clamped % 4 == 0) return OrePrefix.dustSmall;
        return OrePrefix.dustTiny;
    }

    static int resolveDustCount(int rawStackSize) {
        int clamped = Math.max(1, rawStackSize);
        if (clamped % 9 == 0) return clamped / 9;
        if (clamped % 4 == 0) return clamped / 4;
        return clamped;
    }

    static int @NotNull [] normalizeStackSizes(int @Nullable [] stackSize, int materialCount) {
        if (materialCount < 0) {
            throw new IllegalArgumentException("materialCount must be non-negative: " + materialCount);
        }
        if (stackSize == null) {
            return new int[materialCount];
        }
        return Arrays.copyOf(stackSize, materialCount);
    }

    static int boostedDuration(int baseDuration, int divisor) {
        return Math.max(1, baseDuration / Math.max(1, divisor));
    }

    static int combProductDuration(int tierOrdinal) {
        validateTier(tierOrdinal);
        return 200 * (tierOrdinal + 1);
    }

    static boolean useBasicHoneycombExtract(int tierOrdinal) {
        validateTier(tierOrdinal);
        return tierOrdinal < 4;
    }

    static int voltageForTier(int tierOrdinal) {
        validateTier(tierOrdinal);
        return (int) Math.min(Integer.MAX_VALUE, GTValues.V[tierOrdinal]);
    }

    static int chemicalEnergy(int tierOrdinal) {
        validateTier(tierOrdinal);
        return (int) (GTValues.V[tierOrdinal] * 3L / 4L);
    }

    static int autoclaveEnergy(int tierOrdinal) {
        validateTier(tierOrdinal);
        long base = GTValues.V[tierOrdinal] * 3L / 4L;
        long mult = tierOrdinal < 5 ? (1L << (5 - tierOrdinal)) : 1L;
        long scaled = base * mult;
        return (int) Math.min(Integer.MAX_VALUE, scaled);
    }

    static int centrifugeEnergy(int tierOrdinal) {
        validateTier(tierOrdinal);
        if (tierOrdinal == 0) {
            return 5;
        }
        return (int) ((GTValues.V[tierOrdinal] / 16L) * 15L);
    }

    static int chemicalTime(int tierOrdinal) {
        validateTier(tierOrdinal);
        return 64 + tierOrdinal * 32;
    }

    static int centrifugeTime(int tierOrdinal) {
        validateTier(tierOrdinal);
        return 128 * Math.max(1, tierOrdinal);
    }

    static int mutagenAmount(int tierOrdinal) {
        validateTier(tierOrdinal);
        return 9 * (tierOrdinal < 2 ? 10 : 10 * (tierOrdinal - 2));
    }

    static int chemicalFluidAmount(int tierOrdinal) {
        validateTier(tierOrdinal);
        if (tierOrdinal == 0) return 500;
        if (tierOrdinal <= 2) return 1000;
        if (tierOrdinal <= 4) return 125;
        if (tierOrdinal == 5) return 500;
        return 125 << (tierOrdinal - 6);
    }

    private static void validateTier(int tierOrdinal) {
        if (tierOrdinal < 0 || tierOrdinal >= GTValues.V.length) {
            throw new IllegalArgumentException("Invalid voltage tier ordinal: " + tierOrdinal);
        }
    }
}
