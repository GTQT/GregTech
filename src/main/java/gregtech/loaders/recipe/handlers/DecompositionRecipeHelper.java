package gregtech.loaders.recipe.handlers;

import org.jetbrains.annotations.Nullable;

import java.util.List;

final class DecompositionRecipeHelper {

    static final int MAX_DECOMPOSITION_COMPONENTS = 6;
    static final int FLUID_UNIT_MB = 1000;

    private DecompositionRecipeHelper() {}

    static boolean canDecompose(int componentCount, boolean byElectrolyzing, boolean byCentrifuging,
                                boolean disabled, boolean hasDust, boolean hasFluid) {
        if (componentCount <= 0 || componentCount > MAX_DECOMPOSITION_COMPONENTS) {
            return false;
        }
        if (!byElectrolyzing && !byCentrifuging) {
            return false;
        }
        if (disabled) {
            return false;
        }
        return hasDust || hasFluid;
    }

    static int accumulateAmount(int currentTotal, long componentAmount) {
        if (componentAmount <= 0L) {
            return currentTotal;
        }
        long sum = (long) currentTotal + componentAmount;
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    static int clampComponentCount(long componentAmount) {
        if (componentAmount <= 0L) {
            return 0;
        }
        return componentAmount > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) componentAmount;
    }

    static int computeFluidAmountMb(long componentAmount) {
        if (componentAmount <= 0L) {
            return 0;
        }
        if (componentAmount > Integer.MAX_VALUE / FLUID_UNIT_MB) {
            return Integer.MAX_VALUE;
        }
        return (int) (componentAmount * FLUID_UNIT_MB);
    }

    static int computeReductionDivisor(int totalInputAmount, @Nullable List<Integer> outputAmounts) {
        if (totalInputAmount <= 1 || outputAmounts == null || outputAmounts.isEmpty()) {
            return 1;
        }
        int divisor = totalInputAmount;
        for (Integer amount : outputAmounts) {
            if (amount == null || amount <= 0) {
                return 1;
            }
            divisor = gcd(divisor, amount);
            if (divisor == 1) {
                return 1;
            }
        }
        return divisor;
    }

    static int computeElectrolyzerDuration(long protons, int totalInputAmount) {
        if (protons <= 0L || totalInputAmount <= 0) {
            return 1;
        }
        long maxBeforeMultiply = Integer.MAX_VALUE / 2L;
        if (protons > maxBeforeMultiply / totalInputAmount) {
            return Integer.MAX_VALUE;
        }
        return (int) (protons * totalInputAmount * 2L);
    }

    static long computeElectrolyzerEUt(int componentCount, long lvVoltage) {
        return componentCount <= 2 ? lvVoltage : lvVoltage * 2L;
    }

    static int computeCentrifugeDuration(long mass, int totalInputAmount) {
        if (mass <= 0L || totalInputAmount <= 0) {
            return 1;
        }
        double raw = Math.ceil((double) mass * (double) totalInputAmount * 1.5D);
        if (raw >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) raw;
    }

    private static int gcd(int a, int b) {
        int x = a;
        int y = b;
        while (y != 0) {
            int rem = x % y;
            x = y;
            y = rem;
        }
        return x;
    }
}
