package gregtech.api.heat;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

public final class HeatDispatchPlan {

    private static final ThermalPriority[] TIERS = ThermalPriority.values();
    private final List<Budget> budgets = new ArrayList<>();
    private final List<Route> routes = new ArrayList<>();
    private final IdentityHashMap<Object, Budget> byOwner = new IdentityHashMap<>();
    private int count;
    private int activeTierMask;
    private boolean hasBodyPair;

    public static final class Budget {

        private double capacity;
        private double used;
        private double compensation;
        private double prepaid;
        private double demand;
        private double ratio;
        private double step;
        private double scale;
        private int incoming;
        private HeatBodySpec body;
        private double initial;

        private Budget() {}

        public double remaining() {
            return Math.max(0.0, (capacity - used) - compensation);
        }

        public double used() {
            return used;
        }

        public double prepaidHu() {
            return prepaid;
        }

        // The cover ABI meters whole HU. Branches sharing it also share each partially used unit.
        public long chargeWholeHu(double delivered) {
            if (!Double.isFinite(delivered) || delivered < 0) throw new IllegalArgumentException("Invalid heat flow");
            double unpaid = delivered - prepaid;
            long charge = Math.max(0L, (long) Math.ceil(unpaid));
            prepaid = charge - unpaid;
            return charge;
        }

        private void resetUsage() {
            used = 0;
            compensation = 0;
        }

        private boolean canAdvance(double amount) {
            // When the high part rounds back to used, the TwoSum error is exactly amount.
            return amount > 0 && (used + amount > used || compensation + amount > compensation);
        }

        private double lowPart(double sum, double amount) {
            double part = sum - used;
            return ((used - (sum - part)) + (amount - part)) + compensation;
        }

        private double projected(double scale) {
            double amount = step * scale;
            double sum = used + amount;
            return sum + lowPart(sum, amount);
        }

        private void add(double amount) {
            double sum = used + amount;
            double low = lowPart(sum, amount);
            double next = sum + low;
            double tail = low - (next - sum);
            if (next > capacity || (next == capacity && tail > 0)) {
                next = capacity;
                tail = 0;
            }
            used = next;
            compensation = tail;
        }

        private void constrain(double scale) {
            this.scale = Math.min(this.scale, scale);
        }
    }

    public static final class Route {

        private Budget source;
        private Budget target;
        private Budget[] constraints = new Budget[4];
        private double[] factors = new double[4];
        private int size;
        private double efficiency;
        private double limit;
        private double weight;
        private double rate;
        private double candidate;
        private double spent;
        private ThermalPriority priority;

        private Route() {}

        public void limitBy(Budget budget, double inputFraction) {
            if (!(inputFraction > 0 && inputFraction <= 1)) throw new IllegalArgumentException("Invalid flow fraction");
            if (size == constraints.length) {
                constraints = java.util.Arrays.copyOf(constraints, size * 2);
                factors = java.util.Arrays.copyOf(factors, size * 2);
            }
            constraints[size] = budget;
            factors[size++] = inputFraction;
        }

        public double spentHu() {
            return spent;
        }

        public double gainedHu() {
            return spent * efficiency;
        }

        public double pipeLossHu() {
            return spent - gainedHu();
        }

        private static boolean canSpend(double spent, double room, double fraction) {
            // Fractions are at most one, so only sub-ulp room needs conversion to source HU.
            return spent + room > spent || (room > 0 && spent + room / fraction > spent);
        }

        private boolean available() {
            double current = spent;
            if (current >= limit || !(current + source.remaining() > current)) return false;
            Budget[] c = constraints;
            int n = size;
            double targetRoom = target.remaining();
            if (current == 0) {
                if (!(targetRoom > 0)) return false;
                for (int i = 0; i < n; i++) {
                    if (!(c[i].remaining() > 0)) return false;
                }
                return true;
            }
            if (!canSpend(current, targetRoom, efficiency)) return false;
            double[] f = factors;
            for (int i = 0; i < n; i++) {
                if (!canSpend(current, c[i].remaining(), f[i])) return false;
            }
            return true;
        }

        private void propose() {
            // Each sink has one vote even if several inlets reach it.
            rate = target.capacity * weight / target.incoming / efficiency;
            source.demand += rate;
            target.demand += rate * efficiency;
            Budget[] c = constraints;
            double[] f = factors;
            int n = size;
            for (int i = 0; i < n; i++) c[i].demand += rate * f[i];
        }

        private boolean inverted(double scale) {
            double debit = source.projected(scale);
            double credit = target.projected(scale);
            double targetK = HeatBodyState.temperatureAt(target.body, target.initial + credit);
            if (source.body.hasPhaseChange && source.initial > source.body.meltEndHu &&
                    targetK == source.body.meltingTemperature && target.body.hasPhaseChange &&
                    targetK == target.body.meltingTemperature && credit > target.body.meltStartHu - target.initial) {
                // All branches drawing from the liquid ramp share the same superheat.
                return debit > source.initial - source.body.meltEndHu;
            }
            if (targetK == source.body.maxTemperature && source.body.workingReserveHu > 0) {
                return debit > source.initial - HeatBodyState.minEnthalpyForTemperature(source.body, targetK);
            }
            return HeatBodyState.temperatureAt(source.body, source.initial - debit) < targetK;
        }

        private void limitJointTemperature() {
            if (source.body == null || target.body == null || (rate == 0 && spent == 0)) return;
            // Higher-priority deliveries still constrain the final temperatures of both bodies.
            double upper = 1;
            if (!inverted(upper)) return;
            double lower = 0;
            for (int i = 0; i < 60; i++) {
                double mid = (lower + upper) * 0.5;
                if (mid == upper || mid == lower) break;
                if (inverted(mid)) upper = mid;
                else lower = mid;
            }
            source.constrain(lower);
            target.constrain(lower);
        }

        private void project() {
            double ratio = Math.min(source.ratio, target.ratio);
            Budget[] c = constraints;
            int n = size;
            for (int i = 0; i < n; i++) ratio = Math.min(ratio, c[i].ratio);
            candidate = Math.min(limit - spent, rate * ratio);
            source.step += candidate;
            target.step += candidate * efficiency;
        }

        private boolean allocate() {
            double delta = candidate * Math.min(source.scale, target.scale);
            delta = Math.min(delta, source.remaining());
            double targetRoom = target.remaining();
            // A rounded product can equal the budget even when division rounds below delta.
            if (delta * efficiency >= targetRoom) delta = Math.min(delta, targetRoom / efficiency);
            Budget[] c = constraints;
            double[] f = factors;
            int n = size;
            for (int i = 0; i < n; i++) {
                double factor = f[i];
                double room = c[i].remaining();
                if (delta * factor >= room) delta = Math.min(delta, room / factor);
            }
            if (!(delta > 0 && spent + delta > spent)) return false;
            double gained = delta * efficiency;
            if (!source.canAdvance(delta) || !target.canAdvance(gained)) return false;
            for (int i = 0; i < n; i++) {
                if (!c[i].canAdvance(delta * f[i])) return false;
            }

            spent += delta;
            source.add(delta);
            target.add(gained);
            for (int i = 0; i < n; i++) c[i].add(delta * f[i]);
            return true;
        }
    }

    public Budget budget(Object owner, double capacity, SensibleHeatLedger body) {
        Budget budget = byOwner.get(owner);
        if (budget != null) return budget;
        if (!Double.isFinite(capacity) || capacity < 0) throw new IllegalArgumentException("Invalid heat budget");
        int slot = byOwner.size();
        if (slot == budgets.size()) budgets.add(new Budget());
        budget = budgets.get(slot);
        budget.capacity = capacity;
        budget.resetUsage();
        budget.prepaid = 0;
        budget.body = body == null ? null : body.spec();
        budget.initial = body == null ? 0 : body.storedHu();
        byOwner.put(owner, budget);
        return budget;
    }

    public Route offer(Budget source, Budget target, ThermalPriority priority, int weight,
                       double efficiency, double maxSpend) {
        if (source == target || priority == null || weight <= 0 || !(efficiency > 0 && efficiency <= 1) ||
                !(maxSpend >= 0)) throw new IllegalArgumentException("Invalid heat route");
        if (count == routes.size()) routes.add(new Route());
        Route route = routes.get(count++);
        route.source = source;
        route.target = target;
        route.priority = priority;
        activeTierMask |= 1 << priority.ordinal();
        if (source.body != null && target.body != null) hasBodyPair = true;
        route.weight = weight;
        route.limit = maxSpend;
        route.efficiency = efficiency;
        route.spent = 0;
        route.size = 0;
        if (source.body != null && target.body != null && (source.body.hasPhaseChange || target.body.hasPhaseChange)) {
            double sourceK = HeatBodyState.temperatureAt(source.body, source.initial);
            if (sourceK <= HeatBodyState.temperatureAt(target.body, target.initial)) {
                route.limit = 0;
            } else if ((target.body.hasPhaseChange && sourceK == target.body.meltingTemperature) ||
                    (target.body.workingReserveHu > 0 && sourceK == target.body.maxTemperature)) {
                // Only first-contact routes share this cap. Hotter routes can still melt the receiver.
                double room = SensibleHeatLedger.minimumHu(target.body, sourceK) - target.initial;
                route.limitBy(budget(target, Math.max(0.0, room), null), efficiency);
            }
        }
        return route;
    }

    public void solve() {
        if (count == 0) return;
        for (ThermalPriority tier : TIERS) {
            if ((activeTierMask & (1 << tier.ordinal())) == 0) continue;
            for (int pass = 0; pass <= count; pass++) {
                for (int i = 0; i < byOwner.size(); i++) {
                    Budget b = budgets.get(i);
                    b.demand = 0;
                    b.incoming = 0;
                    b.step = 0;
                    b.scale = 1;
                }
                boolean any = false;
                for (int i = 0; i < count; i++) {
                    Route route = routes.get(i);
                    route.rate = 0;
                    if (route.priority == tier && route.available()) {
                        route.target.incoming++;
                        route.rate = 1;
                        any = true;
                    }
                }
                if (!any) break;
                for (int i = 0; i < count; i++) {
                    Route route = routes.get(i);
                    if (route.rate > 0) route.propose();
                }
                for (int i = 0; i < byOwner.size(); i++) {
                    Budget b = budgets.get(i);
                    b.ratio = b.demand > 0 ? b.remaining() / b.demand : 0;
                }
                for (int i = 0; i < count; i++) {
                    Route route = routes.get(i);
                    if (route.rate > 0) route.project();
                }
                if (hasBodyPair) {
                    for (int i = 0; i < count; i++) routes.get(i).limitJointTemperature();
                }
                boolean progressed = false;
                for (int i = 0; i < count; i++) {
                    Route route = routes.get(i);
                    if (route.rate > 0) progressed |= route.allocate();
                }
                if (!progressed) break;
            }
        }
    }

    public static int rotatedIndex(long tick, int offset, int count) {
        return (int) Math.floorMod(Math.floorMod(tick, (long) count) + offset, (long) count);
    }

    public void clear() {
        for (int i = 0; i < byOwner.size(); i++) budgets.get(i).resetUsage();
        byOwner.clear();
        count = 0;
        activeTierMask = 0;
        hasBodyPair = false;
    }
}
