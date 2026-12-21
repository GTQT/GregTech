package gregtech.api.heat;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public final class HeatAllocation {

    public static final int DEFAULT_RESERVE_TICKS = 3;

    private HeatAllocation() {}

    public static int minimumOperatingTempK(int requiredK, int qualifiedK, int overclockTier,
                                            int durationBeforeBonus, int durationAfterBonus) {
        int minimum = overclockTier > 0 ? Math.max(requiredK, 473 + 200 * overclockTier) : requiredK;
        if (durationAfterBonus < durationBeforeBonus) {
            int steps = (qualifiedK - requiredK) / 200;
            for (int step = 1; step <= steps; step++) {
                int ticks = Math.max(1, (int) (durationBeforeBonus * Math.pow(0.9, step)));
                if (ticks <= durationAfterBonus) {
                    minimum = Math.max(minimum, requiredK + 200 * step);
                    break;
                }
            }
        }
        return minimum;
    }

    public static int restoredOperatingTempK(int requiredK, int savedK) {
        if (savedK <= requiredK) return requiredK;
        // Old saves recorded the exact reading. Only full bonus steps and MV+ OCs can depend on it.
        int bonusK = requiredK + (savedK - requiredK) / 200 * 200;
        int ocK = savedK < 873 ? 0 : 473 + (savedK - 473) / 200 * 200;
        return Math.max(bonusK, ocK);
    }

    public static final class EndpointSnapshot {

        public final long storedHu;
        public final int temperatureK;
        public final long maxInputOrOutputFlow;
        @Nullable
        private final HeatBodySpec spec;
        @Nullable
        private final HeatBodyState state;

        public EndpointSnapshot(long storedHu, int temperatureK, long maxInputOrOutputFlow) {
            if (temperatureK < 0 || maxInputOrOutputFlow < 0) {
                throw new IllegalArgumentException("Temperature and flow must be non-negative");
            }
            this.storedHu = storedHu;
            this.temperatureK = temperatureK;
            this.maxInputOrOutputFlow = maxInputOrOutputFlow;
            this.spec = null;
            this.state = null;
        }

        public EndpointSnapshot(HeatBodySpec spec, HeatBodyState state, long maxInputOrOutputFlow) {
            if (maxInputOrOutputFlow < 0) throw new IllegalArgumentException("Flow must be non-negative");
            this.storedHu = (long) state.enthalpyHu;
            this.temperatureK = (int) state.temperatureK(spec);
            this.maxInputOrOutputFlow = maxInputOrOutputFlow;
            this.spec = spec;
            this.state = state;
        }

        public long usableHeatHu(int requiredTempK) {
            if (temperatureK < requiredTempK) return 0L;
            if (state == null) return Math.max(0L, storedHu);
            return (long) state.usableHeatHu(spec, requiredTempK);
        }

        private long deliverableHu(int requiredTempK) {
            return Math.min(maxInputOrOutputFlow, usableHeatHu(requiredTempK));
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof EndpointSnapshot)) return false;
            EndpointSnapshot other = (EndpointSnapshot) obj;
            return storedHu == other.storedHu && temperatureK == other.temperatureK &&
                    maxInputOrOutputFlow == other.maxInputOrOutputFlow &&
                    Objects.equals(spec, other.spec) && Objects.equals(state, other.state);
        }

        @Override
        public int hashCode() {
            return Objects.hash(storedHu, temperatureK, maxInputOrOutputFlow, spec, state);
        }
    }

    public static long totalUsableHu(EndpointSnapshot[] endpoints, int requiredTempK) {
        long total = 0;
        for (EndpointSnapshot endpoint : endpoints) {
            long usable = endpoint.usableHeatHu(requiredTempK);
            if (Long.MAX_VALUE - total < usable) return Long.MAX_VALUE;
            total += usable;
        }
        return total;
    }

    public static int qualifiedOperatingTempK(EndpointSnapshot[] endpoints, int requiredTempK, long requestedHu) {
        if (requiredTempK < 0 || requestedHu < 0) {
            throw new IllegalArgumentException("Required temperature and heat must be non-negative");
        }
        if (requestedHu == 0) return 0;
        int lower = requiredTempK;
        int upper = lower;
        long remaining = requestedHu;
        for (EndpointSnapshot endpoint : endpoints) {
            long available = endpoint.deliverableHu(requiredTempK);
            if (available == 0) continue;
            remaining = Math.max(0L, remaining - available);
            upper = Math.max(upper, endpoint.temperatureK);
        }
        if (remaining > 0) return 0;
        // A sensible body may only sustain a temperature strictly below its initial reading.
        while (lower < upper) {
            int mid = lower + (int) (((long) upper - lower + 1) / 2);
            if (canSupply(endpoints, mid, requestedHu)) {
                lower = mid;
            } else {
                upper = mid - 1;
            }
        }
        return lower;
    }

    private static boolean canSupply(EndpointSnapshot[] endpoints, int thresholdK, long requestedHu) {
        for (EndpointSnapshot endpoint : endpoints) {
            long available = endpoint.deliverableHu(thresholdK);
            if (available >= requestedHu) return true;
            requestedHu -= available;
        }
        return false;
    }

    public static boolean hasStartupReserve(long totalUsableHu, long perTickHeat, int durationTicks) {
        return hasStartupReserve(totalUsableHu, perTickHeat, durationTicks, DEFAULT_RESERVE_TICKS);
    }

    public static boolean hasStartupReserve(long totalUsableHu, long perTickHeat, int durationTicks, int reserveTicks) {
        int ticks = Math.min(Math.max(1, durationTicks), Math.max(1, reserveTicks));
        return totalUsableHu >= 0 && perTickHeat >= 0 && perTickHeat <= totalUsableHu / ticks;
    }

    public static long[] allocateDebit(EndpointSnapshot[] endpoints, int requiredTempK, long requestedHu) {
        int operatingK = qualifiedOperatingTempK(endpoints, requiredTempK, requestedHu);
        long[] debits = new long[endpoints.length];
        if (requestedHu == 0) return debits;
        int active = 0;
        if (operatingK >= requiredTempK) {
            for (EndpointSnapshot endpoint : endpoints) {
                if (endpoint.deliverableHu(operatingK) > 0) active++;
            }
        }
        long remaining = requestedHu;
        while (remaining > 0) {
            if (active == 0) throw new IllegalArgumentException("Insufficient qualified heat or flow");
            long share = Math.max(1L, remaining / active);
            for (int i = 0; i < endpoints.length && remaining > 0; i++) {
                long available = endpoints[i].deliverableHu(operatingK) - debits[i];
                if (available == 0) continue;
                long debit = Math.min(available, share);
                debits[i] += debit;
                remaining -= debit;
                if (debit == available) active--;
            }
        }
        return debits;
    }
}
