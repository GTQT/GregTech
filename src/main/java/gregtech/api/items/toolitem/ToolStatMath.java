package gregtech.api.items.toolitem;

import net.minecraft.util.math.BlockPos;

import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Pure, {@code <clinit>}-free math and traversal helpers for tools and AoE state.
 */
public final class ToolStatMath {

    private ToolStatMath() {}

    @FunctionalInterface
    public interface IntCoordPredicate {
        boolean test(int x, int y, int z);
    }

    public static int saturatingMultiply(int a, int b) {
        if (a == 0 || b == 0) return 0;
        long prod = (long) a * (long) b;
        if (prod >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
        if (prod <= Integer.MIN_VALUE) return Integer.MIN_VALUE;
        return (int) prod;
    }

    public static int computeMaxDurability(int matDurability, int baseDurability, float multiplier) {
        if (Float.isNaN(multiplier) || multiplier <= 0.0F) {
            return Math.max(0, baseDurability == 0 ? 0 : Math.max(0, matDurability) - 1);
        }
        double mat = Math.max(0, matDurability);
        double base = Math.max(0, baseDurability);
        double total = base == 0.0D ? mat * multiplier : mat + base * multiplier;
        total -= 1.0D;
        if (total <= 0.0D) return 0;
        if (total >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) total;
    }

    public static int addDamageSaturated(int current, int delta) {
        long sum = (long) current + (long) delta;
        if (sum <= 0L) return 0;
        if (sum >= Integer.MAX_VALUE) return Integer.MAX_VALUE;
        return (int) sum;
    }

    public static double durabilityRatio(int damage, int maxDamage) {
        if (maxDamage <= 0 || damage <= 0) return 0.0D;
        if (damage >= maxDamage) return 1.0D;
        return (double) damage / (double) maxDamage;
    }

    public static int electricDamageCost(int damage, int energyPerUnit) {
        if (damage <= 0 || energyPerUnit <= 0) return 0;
        long prod = (long) damage * (long) energyPerUnit;
        return prod >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) prod;
    }

    public static int clampAoE(int value, int max) {
        if (max <= 0 || value <= 0) return 0;
        return Math.min(value, max);
    }

    public static int increaseAoE(int current, int delta, int max) {
        if (max <= 0) return 0;
        long sum = (long) current + (long) delta;
        if (sum <= 0L) return 0;
        if (sum >= max) return max;
        return (int) sum;
    }

    public static int hammerFortuneBonus(int fortune, int roll) {
        if (fortune <= 0 || roll <= 0) return 0;
        return Math.min(roll, fortune - 1);
    }

    public static int clampSelectedSlot(int slot, int size) {
        if (size <= 0 || slot <= 0) return 0;
        return Math.min(slot, size - 1);
    }

    public static int cycleToolIndex(int current, int size) {
        if (size <= 0) return 0;
        return (int) Math.floorMod((long) current + 1L, (long) size);
    }

    public static boolean isValidCachedSlot(boolean hasKey, int slot, int invSize) {
        return hasKey && slot >= 0 && slot < invSize;
    }

    public static boolean shouldPlayCraftingSound(int nowMillisInt, int lastMillisInt, int cooldownMillis) {
        if (cooldownMillis < 0) return true;
        long diff = Math.abs((long) (nowMillisInt - lastMillisInt));
        return diff > cooldownMillis;
    }

    public static List<BlockPos> collectTreeOffsets(int sx, int sy, int sz, IntCoordPredicate isLog, int limit) {
        if (isLog == null || limit <= 0) {
            return Collections.emptyList();
        }
        Queue<BlockPos> checking = new ArrayDeque<>();
        Set<BlockPos> seen = new ObjectOpenHashSet<>();
        List<BlockPos> found = new ArrayList<>();
        BlockPos start = new BlockPos(sx, sy, sz);
        seen.add(start);
        checking.add(start);

        while (!checking.isEmpty() && found.size() < limit) {
            BlockPos check = checking.remove();
            for (int y = 0; y <= 1 && found.size() < limit; y++) {
                for (int x = -1; x <= 1 && found.size() < limit; x++) {
                    for (int z = -1; z <= 1 && found.size() < limit; z++) {
                        if (x == 0 && y == 0 && z == 0) continue;
                        int nx = check.getX() + x;
                        int ny = check.getY() + y;
                        int nz = check.getZ() + z;
                        BlockPos next = new BlockPos(nx, ny, nz);
                        if (seen.add(next) && isLog.test(nx, ny, nz)) {
                            found.add(next);
                            checking.add(next);
                        }
                    }
                }
            }
        }

        found.sort(Comparator.comparingInt(BlockPos::getY).reversed());
        return found;
    }
}
