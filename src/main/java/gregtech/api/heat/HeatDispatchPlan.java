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

    public static final class Budget {

        private double capacity;
        private double used;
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
            return Math.max(0, capacity - used);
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

        private boolean available() {
            if (spent >= limit || source.remaining() <= 0 || target.remaining() <= 0) return false;
            for (int i = 0; i < size; i++) {
                if (constraints[i].remaining() <= 0) return false;
            }
            return true;
        }

        private void propose() {
            // Each sink has one vote even if several inlets reach it.
            rate = target.capacity * weight / target.incoming / efficiency;
            source.demand += rate;
            target.demand += rate * efficiency;
            for (int i = 0; i < size; i++) constraints[i].demand += rate * factors[i];
        }

        private boolean inverted(double scale) {
            double debit = source.used + source.step * scale;
            double credit = target.used + target.step * scale;
            double targetK = HeatBodyState.temperatureAt(target.body, target.initial + credit);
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
            for (int i = 0; i < size; i++) ratio = Math.min(ratio, constraints[i].ratio);
            candidate = Math.min(limit - spent, rate * ratio);
            source.step += candidate;
            target.step += candidate * efficiency;
        }

        private boolean allocate() {
            double delta = candidate * Math.min(source.scale, target.scale);
            delta = Math.min(delta, Math.min(source.remaining(), target.remaining() / efficiency));
            for (int i = 0; i < size; i++) {
                delta = Math.min(delta, constraints[i].remaining() / factors[i]);
            }
            if (!(delta > 0) || spent + delta == spent) return false;
            spent += delta;
            source.used += delta;
            target.used += delta * efficiency;
            for (int i = 0; i < size; i++) constraints[i].used += delta * factors[i];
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
        budget.used = 0;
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
        route.weight = weight;
        route.limit = maxSpend;
        route.efficiency = efficiency;
        route.spent = 0;
        route.size = 0;
        return route;
    }

    public void solve() {
        for (ThermalPriority tier : TIERS) {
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
                for (int i = 0; i < count; i++) routes.get(i).limitJointTemperature();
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
        byOwner.clear();
        count = 0;
    }
}
