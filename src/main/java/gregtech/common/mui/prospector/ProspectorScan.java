package gregtech.common.mui.prospector;

import gregtech.api.GTValues;
import gregtech.api.capability.IElectricItem;
import gregtech.common.items.behaviors.ItemBehaviorMath;

import org.jetbrains.annotations.Nullable;

import java.util.function.IntConsumer;

public final class ProspectorScan {

    private final int chunks;
    private final long cost;
    private final IntConsumer scan;
    private int next;
    private boolean exhausted;
    private long lastTick = Long.MIN_VALUE;

    ProspectorScan(ProspectorGrid grid, int tier, IntConsumer scan) {
        this.chunks = grid.side * grid.side;
        this.cost = cost(tier);
        this.scan = scan;
    }

    public static long cost(int tier) {
        return GTValues.V[ItemBehaviorMath.clampModeIndex(tier, GTValues.V.length)] / 16L;
    }

    public static boolean canPay(@Nullable IElectricItem battery, long cost) {
        return battery != null && battery.discharge(cost, Integer.MAX_VALUE, true, false, true) >= cost;
    }

    boolean tick(long tick, boolean creative, @Nullable IElectricItem battery) {
        if (exhausted) return false;
        if (lastTick == tick) return true;
        lastTick = tick;
        if (!creative) {
            if (!canPay(battery, cost)) {
                exhausted = true;
                return false;
            }
            if (battery.discharge(cost, Integer.MAX_VALUE, true, false, false) != cost) {
                throw new IllegalStateException("Prospector discharge differed from simulation");
            }
        }
        if (next < chunks) scan.accept(next++);
        return true;
    }
}
