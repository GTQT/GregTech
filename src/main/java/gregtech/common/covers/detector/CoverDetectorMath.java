package gregtech.common.covers.detector;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.function.Predicate;

final class CoverDetectorMath {

    private CoverDetectorMath() {}

    static final class Totals {

        final long stored;
        final long capacity;

        Totals(long stored, long capacity) {
            this.stored = stored;
            this.capacity = capacity;
        }
    }

    static final class Range {

        final long min;
        final long max;

        Range(long min, long max) {
            this.min = min;
            this.max = max;
        }
    }

    static long clampLong(long value, long min, long max) {
        return Math.min(Math.max(value, min), max);
    }

    static long clampMin(long value, long currentMax) {
        long upper = currentMax <= 0L ? 0L : currentMax - 1L;
        return clampLong(value, 0L, upper);
    }

    static long clampMax(long value, long currentMin, long upperBound) {
        long lower = currentMin >= upperBound ? upperBound : currentMin + 1L;
        return clampLong(value, lower, upperBound);
    }

    static Range convertEnergyThresholds(long min, long max, long capacity, boolean toPercent,
                                         long defaultMinEu, long defaultMaxEu) {
        long upper = toPercent ? 100L : Long.MAX_VALUE;
        if (capacity <= 0L) {
            return new Range(defaultMinEu, toPercent ? 100L : defaultMaxEu);
        }
        long rawMin;
        long rawMax;
        if (toPercent) {
            rawMin = (long) Math.ceil(((double) min / (double) capacity) * 100d);
            rawMax = (long) Math.ceil(((double) max / (double) capacity) * 100d);
        } else {
            rawMin = (long) Math.floor((min / 100d) * (double) capacity);
            rawMax = (long) Math.floor((max / 100d) * (double) capacity);
        }
        long maxMinusOne = rawMax <= 0L ? 0L : rawMax - 1L;
        long newMin = clampLong(rawMin, 0L, Math.min(upper - 1L, maxMinusOne));
        long newMax = clampLong(rawMax, newMin + 1L, upper);
        return new Range(newMin, newMax);
    }

    static int computeRatioSignal(long current, long max, boolean inverted) {
        if (max <= 0L) {
            throw new IllegalArgumentException("max must be positive: " + max);
        }
        int raw;
        if (current <= 0L) {
            raw = 0;
        } else if (current >= max) {
            raw = 15;
        } else if (current <= Long.MAX_VALUE / 15L) {
            raw = (int) ((15L * current) / max);
        } else {
            raw = BigInteger.valueOf(current)
                    .multiply(BigInteger.valueOf(15L))
                    .divide(BigInteger.valueOf(max))
                    .intValue();
        }
        return inverted ? 15 - raw : raw;
    }

    static int computeContinuousSignal(long value, long max, long min, boolean inverted) {
        if (value >= max) {
            return inverted ? 0 : 15;
        }
        if (value <= min) {
            return inverted ? 15 : 0;
        }
        double span = (double) max - (double) min;
        double num = inverted ? (double) max - (double) value : (double) value - (double) min;
        return (int) Math.min(15L, Math.max(0L, Math.round(15.0 * num / span)));
    }

    static int computeLatchedSignal(double value, double max, double min, boolean inverted, int previous) {
        if (value >= max) {
            return inverted ? 15 : 0;
        }
        if (value <= min) {
            return inverted ? 0 : 15;
        }
        return previous;
    }

    static int computeLatchedSignalLong(long value, long max, long min, boolean inverted, int previous) {
        if (value >= max) {
            return inverted ? 15 : 0;
        }
        if (value <= min) {
            return inverted ? 0 : 15;
        }
        return previous;
    }

    static Totals sumFluids(@Nullable IFluidTankProperties[] props) {
        if (props == null) {
            return new Totals(0L, 0L);
        }
        long stored = 0L;
        long capacity = 0L;
        for (IFluidTankProperties prop : props) {
            if (prop == null) {
                continue;
            }
            FluidStack contents = prop.getContents();
            if (contents != null) {
                stored = saturatingAddNonNegative(stored, contents.amount);
            }
            capacity = saturatingAddNonNegative(capacity, prop.getCapacity());
        }
        return new Totals(stored, capacity);
    }

    static long sumFluidsFiltered(@Nullable IFluidTankProperties[] props, Predicate<FluidStack> filter) {
        if (props == null) {
            return 0L;
        }
        long stored = 0L;
        for (IFluidTankProperties prop : props) {
            if (prop == null) {
                continue;
            }
            FluidStack contents = prop.getContents();
            if (contents != null && contents.amount > 0 && filter.test(contents)) {
                stored = saturatingAddNonNegative(stored, contents.amount);
            }
        }
        return stored;
    }

    static Totals sumItems(IItemHandler handler) {
        long stored = 0L;
        long capacity = 0L;
        int slots = handler.getSlots();
        for (int i = 0; i < slots; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                stored = saturatingAddNonNegative(stored, stack.getCount());
            }
            capacity = saturatingAddNonNegative(capacity, handler.getSlotLimit(i));
        }
        return new Totals(stored, capacity);
    }

    static long sumItemsFiltered(IItemHandler handler, Predicate<ItemStack> filter) {
        long stored = 0L;
        int slots = handler.getSlots();
        for (int i = 0; i < slots; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && filter.test(stack)) {
                stored = saturatingAddNonNegative(stored, stack.getCount());
            }
        }
        return stored;
    }

    private static long saturatingAddNonNegative(long sum, int amount) {
        if (amount <= 0) {
            return sum;
        }
        return sum > Long.MAX_VALUE - amount ? Long.MAX_VALUE : sum + amount;
    }
}
