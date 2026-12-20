package gregtech.api.util;

import gregtech.api.capability.IHeatable;
import gregtech.api.heat.HeatAllocation;
import gregtech.api.heat.HeatAllocation.EndpointSnapshot;
import gregtech.api.heat.IThermalEndpoint;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 在一组热仓（{@link IHeatable}）之间分摊一次热量变化量的工具类。
 *
 * <p>
 * 多热源多方块统一使用“总量守恒的公平分摊”：先把变化量尽量平均地分给所有仍可接受/仍可提供的热仓，
 * 当某个热仓已满（或已空）时把它从本轮分摊中剔除，并把剩余的量重新平摊给其余热仓，
 * 直到变化量分配完毕或没有热仓还能继续变化为止。
 *
 * <p>
 * 这样保证了：扣除热量时，实际扣除的总量等于 {@code min(需要扣除量, 所有热仓存量之和)}；
 * 注入热量时，实际注入的总量等于 {@code min(需要注入量, 所有热仓剩余容量之和)}。
 * 不会出现“对已经为 0 HU 的热仓也扣一份，结果总共少扣”的情况。
 */
public final class HeatHatchUtil {

    private HeatHatchUtil() {}

    public static long getUsableHeat(@Nullable List<IHeatable> hatches, int requiredTemperature) {
        if (hatches == null) return 0;
        long total = 0;
        for (IHeatable hatch : hatches) {
            if (hatch == null || hatch.getTemperature() < requiredTemperature) continue;
            long usable = usableHeat(hatch, requiredTemperature);
            if (Long.MAX_VALUE - total < usable) return Long.MAX_VALUE;
            total += usable;
        }
        return total;
    }

    private static long usableHeat(IHeatable hatch, int requiredTemperature) {
        return Math.max(0L, hatch instanceof IThermalEndpoint ?
                ((IThermalEndpoint) hatch).getUsableHeat(requiredTemperature) : hatch.getHeatStored());
    }

    private static EndpointSnapshot[] snapshots(List<IHeatable> hatches, int requiredTemperature) {
        EndpointSnapshot[] endpoints = new EndpointSnapshot[hatches.size()];
        for (int i = 0; i < endpoints.length; i++) {
            IHeatable hatch = hatches.get(i);
            int temperature = hatch == null ? 0 : hatch.getTemperature();
            long usable = hatch == null || temperature < requiredTemperature ? 0 :
                    usableHeat(hatch, requiredTemperature);
            // A receiver's zero pipe output rate does not restrict its own multiblock.
            endpoints[i] = new EndpointSnapshot(usable, temperature, Long.MAX_VALUE);
        }
        return endpoints;
    }

    public static int getQualifiedOperatingTemperature(@Nullable List<IHeatable> hatches, int requiredTemperature,
                                                       long requestedHeat) {
        if (hatches == null || hatches.isEmpty() || requestedHeat <= 0) return 0;
        return HeatAllocation.qualifiedOperatingTempK(snapshots(hatches, requiredTemperature),
                requiredTemperature, requestedHeat);
    }

    public static boolean consumeQualifiedHeat(@Nullable List<IHeatable> hatches, long amount,
                                                int requiredTemperature, boolean simulate) {
        if (amount == 0) return true;
        if (amount < 0 || hatches == null || hatches.isEmpty()) return false;
        if (hatches.size() == 1) {
            IHeatable hatch = hatches.get(0);
            if (hatch == null || hatch.getTemperature() < requiredTemperature) return false;
            if (hatch instanceof IThermalEndpoint) {
                return ((IThermalEndpoint) hatch).tryConsumeHeat(amount, requiredTemperature, simulate) == amount;
            }
            if (hatch.getHeatStored() < amount) return false;
            if (!simulate) debit(hatch, amount, requiredTemperature);
            return true;
        }
        EndpointSnapshot[] endpoints = snapshots(hatches, requiredTemperature);
        int operating = HeatAllocation.qualifiedOperatingTempK(endpoints, requiredTemperature, amount);
        if (operating == 0) return false;
        long[] debits = HeatAllocation.allocateDebit(endpoints, operating, amount);
        for (int i = 0; i < debits.length; i++) {
            if (debits[i] == 0) continue;
            IHeatable hatch = hatches.get(i);
            if (hatch instanceof IThermalEndpoint &&
                    ((IThermalEndpoint) hatch).tryConsumeHeat(debits[i], operating, true) != debits[i]) return false;
        }
        if (simulate) return true;
        for (int i = 0; i < debits.length; i++) {
            if (debits[i] > 0) debit(hatches.get(i), debits[i], operating);
        }
        return true;
    }

    private static void debit(IHeatable hatch, long amount, int operating) {
        long consumed = hatch instanceof IThermalEndpoint ?
                ((IThermalEndpoint) hatch).tryConsumeHeat(amount, operating, false) : -hatch.changeHeat(-amount);
        if (consumed != amount) {
            throw new IllegalStateException("Heat hatch did not honor its simulated debit");
        }
    }

    /**
     * 将一次热量变化量分摊到多个热仓上，返回实际变化的总量（带符号，负数表示净扣除）。
     *
     * @param hatches 参与分摊的热仓列表，允许为 null 或空
     * @param amount  热量变化量，正数为注入，负数为扣除
     * @return 所有热仓实际变化量的总和；正数表示实际注入量，负数表示实际扣除量
     */
    public static long distribute(@Nullable List<IHeatable> hatches, long amount) {
        if (hatches == null || hatches.isEmpty() || amount == 0L) return 0L;
        if (amount > 0L) return addHeat(hatches, amount);
        if (amount == Long.MIN_VALUE) return -removeHeat(hatches, Long.MAX_VALUE);
        return -removeHeat(hatches, -amount);
    }

    /**
     * 向多个热仓注入热量，返回实际注入的总量。
     */
    public static long addHeat(List<IHeatable> hatches, long amount) {
        if (hatches == null || hatches.isEmpty() || amount <= 0L) return 0L;
        long remaining = amount;
        long accepted = 0L;
        List<IHeatable> active = new ArrayList<>(hatches.size());
        for (IHeatable hatch : hatches) {
            if (hatch != null && hatch.getHeatCapacity() > hatch.getHeatStored()) active.add(hatch);
        }
        while (remaining > 0L && !active.isEmpty()) {
            long share = Math.max(1L, remaining / active.size());
            boolean progressed = false;
            for (Iterator<IHeatable> iterator = active.iterator(); iterator.hasNext() && remaining > 0L;) {
                IHeatable hatch = iterator.next();
                long space = hatch.getHeatCapacity() - hatch.getHeatStored();
                if (space <= 0L) {
                    iterator.remove();
                    continue;
                }
                long actual = hatch.changeHeat(Math.min(Math.min(share, space), remaining));
                if (actual <= 0L) {
                    iterator.remove();
                    continue;
                }
                remaining -= actual;
                accepted += actual;
                progressed = true;
                if (hatch.getHeatCapacity() - hatch.getHeatStored() <= 0L) iterator.remove();
            }
            if (!progressed) break;
        }
        return accepted;
    }

    /**
     * 从多个热仓中扣除热量，返回实际扣除的总量（正数）。
     */
    public static long removeHeat(List<IHeatable> hatches, long amount) {
        if (hatches == null || hatches.isEmpty() || amount <= 0L) return 0L;
        long remaining = amount;
        long removed = 0L;
        List<IHeatable> active = new ArrayList<>(hatches.size());
        long totalStored = 0L;
        for (IHeatable hatch : hatches) {
            if (hatch == null) continue;
            long stored = hatch.getHeatStored();
            if (stored > 0L) {
                active.add(hatch);
                if (Long.MAX_VALUE - totalStored < stored) {
                    totalStored = Long.MAX_VALUE;
                } else {
                    totalStored += stored;
                }
            }
        }
        if (totalStored <= 0L) return 0L;
        remaining = Math.min(remaining, totalStored);
        while (remaining > 0L && !active.isEmpty()) {
            long share = Math.max(1L, remaining / active.size());
            boolean progressed = false;
            for (Iterator<IHeatable> iterator = active.iterator(); iterator.hasNext() && remaining > 0L;) {
                IHeatable hatch = iterator.next();
                long stored = hatch.getHeatStored();
                if (stored <= 0L) {
                    iterator.remove();
                    continue;
                }
                long actual = -hatch.changeHeat(-Math.min(Math.min(share, stored), remaining));
                if (actual <= 0L) {
                    iterator.remove();
                    continue;
                }
                remaining -= actual;
                removed += actual;
                progressed = true;
                if (hatch.getHeatStored() <= 0L) iterator.remove();
            }
            if (!progressed) break;
        }
        return removed;
    }
}
