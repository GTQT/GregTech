package gregtech.api.util;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.heat.SensibleHeatLedger;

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
        double fractions = 0;
        for (int i = 0; i < hatches.size(); i++) {
            IHeatable hatch = hatches.get(i);
            SensibleHeatLedger ledger = ledger(hatch);
            long usable;
            if (ledger != null) {
                double heat = ledger.usableHeatHu(requiredTemperature);
                usable = (long) heat;
                fractions += heat - usable;
            } else {
                usable = legacyHeat(hatch, requiredTemperature);
            }
            if (Long.MAX_VALUE - total < usable) return Long.MAX_VALUE;
            total += usable;
        }
        return total + Math.min(Long.MAX_VALUE - total, (long) fractions);
    }

    private static @Nullable SensibleHeatLedger ledger(@Nullable IHeatable hatch) {
        return hatch instanceof IThermalEndpoint ? ((IThermalEndpoint) hatch).getSensibleHeatLedger() : null;
    }

    private static long legacyHeat(@Nullable IHeatable hatch, int requiredK) {
        if (hatch == null || hatch.getTemperature() < requiredK) return 0;
        return Math.max(0L, hatch instanceof IThermalEndpoint ?
                ((IThermalEndpoint) hatch).getUsableHeat(requiredK) : hatch.getHeatStored());
    }

    public static int getQualifiedOperatingTemperature(@Nullable List<IHeatable> hatches, int requiredTemperature,
                                                       long requestedHeat) {
        if (hatches == null || hatches.isEmpty() || requestedHeat <= 0) return 0;
        if (getUsableHeat(hatches, requiredTemperature) < requestedHeat) return 0;
        int lo = requiredTemperature;
        int hi = lo;
        for (int i = 0; i < hatches.size(); i++) {
            IHeatable hatch = hatches.get(i);
            if (hatch != null) hi = Math.max(hi, hatch.getTemperature());
        }
        while (lo < hi) {
            int mid = lo + (int) (((long) hi - lo + 1) / 2);
            if (getUsableHeat(hatches, mid) >= requestedHeat) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    public static boolean consumeQualifiedHeat(@Nullable List<IHeatable> hatches, long amount,
                                                int requiredTemperature, boolean simulate) {
        if (amount == 0) return true;
        if (amount < 0 || hatches == null || hatches.isEmpty()) return false;
        if (hatches.size() == 1) {
            return debit(hatches.get(0), amount, requiredTemperature, simulate);
        }
        int operating = getQualifiedOperatingTemperature(hatches, requiredTemperature, amount);
        if (operating == 0) return false;

        // Find the largest equal whole-HU share. Redistribute capped shares without per-tick scratch arrays.
        long share = amount / hatches.size();
        long extra;
        int active;
        while (true) {
            extra = amount;
            active = 0;
            for (int i = 0; i < hatches.size(); i++) {
                IHeatable hatch = hatches.get(i);
                SensibleHeatLedger ledger = ledger(hatch);
                long available = ledger == null ? legacyHeat(hatch, operating) : (long) ledger.usableHeatHu(operating);
                if (available > share) active++;
                extra -= Math.min(available, share);
            }
            if (active == 0 || extra < active) break;
            share += extra / active;
        }
        if (!applyDebits(hatches, operating, share, extra, active == 0, true)) return false;
        if (!simulate && !applyDebits(hatches, operating, share, extra, active == 0, false)) {
            throw new IllegalStateException("Heat hatch did not honor its simulated debit");
        }
        return true;
    }

    private static boolean applyDebits(List<IHeatable> hatches, int operating, long share, long extra,
                                       boolean needFractions, boolean simulate) {
        double paidFractions = 0;
        for (int i = 0; i < hatches.size(); i++) {
            IHeatable hatch = hatches.get(i);
            SensibleHeatLedger ledger = ledger(hatch);
            double exact = ledger == null ? 0 : ledger.usableHeatHu(operating);
            long available = ledger == null ? legacyHeat(hatch, operating) : (long) exact;
            long whole = Math.min(available, share);
            if (available > share && extra > 0) {
                whole++;
                extra--;
            }
            if (needFractions && ledger != null && paidFractions < extra) {
                double fraction = Math.min(exact - whole, extra - paidFractions);
                double payment = whole + fraction;
                if (payment - whole != fraction) {
                    // Preserve a last payment smaller than one ulp of this hatch's whole-HU share.
                    if (!debit(hatch, whole, operating, simulate)) return false;
                    payment = fraction;
                }
                paidFractions += fraction;
                IThermalEndpoint endpoint = (IThermalEndpoint) hatch;
                if (payment > 0 && endpoint.tryConsumeHeatExact(payment, operating, simulate) != payment) return false;
            } else if (whole > 0 && !debit(hatch, whole, operating, simulate)) {
                return false;
            }
        }
        return paidFractions == extra;
    }

    private static boolean debit(@Nullable IHeatable hatch, long amount, int operating, boolean simulate) {
        if (hatch == null || hatch.getTemperature() < operating) return false;
        if (hatch instanceof IThermalEndpoint) {
            return ((IThermalEndpoint) hatch).tryConsumeHeat(amount, operating, simulate) == amount;
        }
        if (hatch.getHeatStored() < amount) return false;
        if (!simulate && hatch.changeHeat(-amount) != -amount) {
            throw new IllegalStateException("Heat hatch did not honor its simulated debit");
        }
        return true;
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

    public static long packActiveOverheat(@Nullable List<IHeatable> hatches, long worldTick) {
        if (hatches == null || hatches.isEmpty()) return 0L;
        OverheatWarning selected = null;
        int worstMargin = Integer.MAX_VALUE;
        for (IHeatable hatch : hatches) {
            if (!(hatch instanceof IThermalEndpoint endpoint)) continue;
            OverheatWarning warning = endpoint.getOverheatWarning();
            if (warning == null || !warning.isActive(worldTick)) continue;
            int margin = warning.getLimitTemperature() - warning.getSourceTemperature();
            if (selected == null || margin < worstMargin ||
                    (margin == worstMargin && warning.getTriggerTick() > selected.getTriggerTick())) {
                selected = warning;
                worstMargin = margin;
            }
        }
        return selected == null ? 0L : ((long) selected.getSourceTemperature() << 32) |
                (selected.getLimitTemperature() & 0xFFFFFFFFL);
    }

    public static int getTrendMaxTemperatureK(@Nullable List<IHeatable> hatches, long worldTick) {
        if (hatches == null || hatches.isEmpty()) return HeatContainerHandler.AMBIENT_TEMPERATURE;
        long packed = packActiveOverheat(hatches, worldTick);
        if (packed != 0L) {
            return (int) packed;
        }
        int maxTemp = HeatContainerHandler.AMBIENT_TEMPERATURE;
        for (IHeatable hatch : hatches) {
            if (hatch != null) {
                maxTemp = Math.max(maxTemp, hatch.getMaxTemperature());
            }
        }
        return maxTemp;
    }

    public static int getTrendOverheatAttemptK(@Nullable List<IHeatable> hatches, long worldTick) {
        long packed = packActiveOverheat(hatches, worldTick);
        return packed == 0L ? 0 : (int) (packed >>> 32);
    }
}
