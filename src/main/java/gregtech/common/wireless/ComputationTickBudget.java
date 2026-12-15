package gregtech.common.wireless;

import gregtech.api.capability.IOpticalComputationProvider;

import net.minecraft.world.World;

import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Collection;

public final class ComputationTickBudget {

    private long lastBudgetTick = Long.MIN_VALUE;
    private int allocatedThisTick;
    @Nullable
    private WeakReference<Collection<IOpticalComputationProvider>> lastSimulateSeen;
    private long lastSimulateTick = Long.MIN_VALUE;
    private int simulatedThisSeen;

    public static long currentTick(@Nullable World world) {
        WirelessComputationServiceImpl service = WirelessComputationServiceImpl.getInstance();
        if (service != null) {
            return service.getServerTick();
        }
        return world != null ? world.getTotalWorldTime() : 0L;
    }

    public int remaining(int capacity, boolean simulate, Collection<IOpticalComputationProvider> seen, long tick) {
        if (tick != lastBudgetTick) {
            lastBudgetTick = tick;
            allocatedThisTick = 0;
        }
        if (simulate) {
            if (lastSimulateSeen == null || lastSimulateSeen.get() != seen || tick != lastSimulateTick) {
                lastSimulateSeen = new WeakReference<>(seen);
                lastSimulateTick = tick;
                simulatedThisSeen = 0;
            }
            return Math.max(0, capacity - allocatedThisTick - simulatedThisSeen);
        }
        return Math.max(0, capacity - allocatedThisTick);
    }

    public int remainingFromAvailable(int available, boolean simulate, Collection<IOpticalComputationProvider> seen,
                                      long tick) {
        if (!simulate) {
            return Math.max(0, available);
        }
        if (lastSimulateSeen == null || lastSimulateSeen.get() != seen || tick != lastSimulateTick) {
            lastSimulateSeen = new WeakReference<>(seen);
            lastSimulateTick = tick;
            simulatedThisSeen = 0;
        }
        return Math.max(0, available - simulatedThisSeen);
    }

    public void record(int amount, boolean simulate) {
        if (amount <= 0) return;
        if (simulate) {
            simulatedThisSeen += amount;
        } else {
            allocatedThisTick += amount;
        }
    }

    public void clearSimulate() {
        lastSimulateSeen = null;
        simulatedThisSeen = 0;
    }
}
