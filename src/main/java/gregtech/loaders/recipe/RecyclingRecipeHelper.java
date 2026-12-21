package gregtech.loaders.recipe;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.stack.MaterialStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

public final class RecyclingRecipeHelper {

    static final int ARC_NONE = 0;
    static final int ARC_ASH_DIV_16 = 1;
    static final int ARC_ASH_DIV_8 = 2;
    static final int ARC_CARBON_DIV_8 = 3;
    static final int ARC_DARK_ASH_DIV_8 = 4;
    static final int ARC_TARGET = 5;
    static final int ARC_SELF = 6;

    static final int MAX_STACK_SIZE = 64;

    private RecyclingRecipeHelper() {}

    public static boolean isCrushingPrefixName(@Nullable String name) {
        if (name == null || name.isEmpty()) {
            return false;
        }
        if (name.startsWith("toolHead") || name.startsWith("gem") || name.startsWith("cableGt") ||
                name.startsWith("wireGt") || name.startsWith("pipe")) {
            return true;
        }
        return "ingot".equals(name) || "ingotDouble".equals(name) || "ingotTriple".equals(name) ||
                "ingotQuadruple".equals(name) || "ingotQuintuple".equals(name) || "stick".equals(name) ||
                "plateCurved".equals(name) || "plate".equals(name) || "plateDouble".equals(name) ||
                "plateTriple".equals(name) || "plateQuadruple".equals(name) || "plateQuintuple".equals(name) ||
                "plateDense".equals(name) || "plank".equals(name) || "ring".equals(name) ||
                "stickLong".equals(name) || "foil".equals(name) || "bolt".equals(name) ||
                "screw".equals(name) || "nugget".equals(name) || "gearSmall".equals(name) ||
                "gear".equals(name) || "frameGt".equals(name) || "spring".equals(name) ||
                "springSmall".equals(name) || "block".equals(name) || "wireFine".equals(name) ||
                "rotor".equals(name) || "lens".equals(name) || "turbineBlade".equals(name) ||
                "round".equals(name) || "dust".equals(name);
    }

    public static boolean shouldIgnoreArcSmelting(@Nullable String prefixName, boolean hasIngot,
                                                  boolean arcSmeltsIntoDifferentMaterial) {
        boolean blacklisted = "ingot".equals(prefixName) || "gem".equals(prefixName) || "nugget".equals(prefixName);
        if (!blacklisted) {
            return false;
        }
        return !(hasIngot && arcSmeltsIntoDifferentMaterial);
    }

    static boolean shouldSkipSingleComponentArc(boolean hasIngot, boolean isIngotPrefixSmeltingIntoSelf,
                                                boolean isDustPrefixAndMagnetic) {
        return !hasIngot || isIngotPrefixSmeltingIntoSelf || isDustPrefixAndMagnetic;
    }

    static int selectArcSmeltRule(boolean explosive, boolean flammable, boolean hasGem,
                                  boolean gemHasOxygen, boolean gemHasCarbon,
                                  boolean noSmelting, boolean hasIngotArcTarget) {
        if (explosive) return ARC_ASH_DIV_16;
        if (flammable) return ARC_ASH_DIV_8;
        if (hasGem) {
            if (gemHasOxygen) return ARC_ASH_DIV_8;
            if (gemHasCarbon) return ARC_CARBON_DIV_8;
            return ARC_DARK_ASH_DIV_8;
        }
        if (noSmelting) return ARC_NONE;
        if (hasIngotArcTarget) return ARC_TARGET;
        return ARC_SELF;
    }

    static long computeArcSmeltAmount(int rule, long amount) {
        if (amount <= 0L || rule == ARC_NONE) {
            return 0L;
        }
        if (rule == ARC_ASH_DIV_16) {
            return amount / 16L;
        }
        if (rule == ARC_ASH_DIV_8 || rule == ARC_CARBON_DIV_8 || rule == ARC_DARK_ASH_DIV_8) {
            return amount / 8L;
        }
        return amount;
    }

    static int computeVoltageMultiplier(int highestBlastTemp) {
        if (highestBlastTemp <= 0) return 1;
        if (highestBlastTemp < 2000) return 4;
        return 16;
    }

    static int computeRecyclingDuration(long totalWeightedAmount, long unitM) {
        if (totalWeightedAmount <= 0L || unitM <= 0L) {
            return 1;
        }
        long ticks = totalWeightedAmount / unitM;
        if (ticks >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return Math.max(1, (int) ticks);
    }

    static long accumulateWeightedDuration(long current, long amount, long mass, int count) {
        if (amount <= 0L || mass <= 0L || count <= 0) {
            return current;
        }
        if (amount > Long.MAX_VALUE / mass) {
            return Long.MAX_VALUE;
        }
        long single = amount * mass;
        if (single > Long.MAX_VALUE / count) {
            return Long.MAX_VALUE;
        }
        long term = single * count;
        if (current > Long.MAX_VALUE - term) {
            return Long.MAX_VALUE;
        }
        return current + term;
    }

    static int computeExtractorFluidAmount(long materialAmount, long unitL, long unitM) {
        if (materialAmount <= 0L || unitL <= 0L || unitM <= 0L) {
            return 0;
        }
        long whole = materialAmount / unitM;
        long rem = materialAmount % unitM;
        if (whole > Integer.MAX_VALUE / unitL) {
            return Integer.MAX_VALUE;
        }
        long remFluid = rem <= Long.MAX_VALUE / unitL ? (rem * unitL) / unitM : (long) ((double) rem * unitL / unitM);
        long total = whole * unitL + remFluid;
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    static @NotNull List<MaterialStack> filterAndSortRecyclable(@Nullable List<MaterialStack> components,
                                                                long minAmount,
                                                                @NotNull Predicate<Material> hasDust) {
        if (components == null || components.isEmpty()) {
            return Collections.emptyList();
        }
        List<MaterialStack> result = new ArrayList<>();
        for (MaterialStack stack : components) {
            if (stack != null && stack.material != null && stack.amount >= minAmount && hasDust.test(stack.material)) {
                result.add(stack);
            }
        }
        result.sort((a, b) -> Long.compare(b.amount, a.amount));
        return result;
    }

    static @NotNull List<MaterialStack> combineMaterialAmounts(@Nullable List<MaterialStack> rawList) {
        if (rawList == null || rawList.isEmpty()) {
            return Collections.emptyList();
        }
        Map<Material, Long> combined = new LinkedHashMap<>();
        for (MaterialStack ms : rawList) {
            if (ms == null || ms.material == null || ms.amount <= 0L) {
                continue;
            }
            Long existing = combined.get(ms.material);
            if (existing == null) {
                combined.put(ms.material, ms.amount);
            } else {
                long sum = existing > Long.MAX_VALUE - ms.amount ? Long.MAX_VALUE : existing + ms.amount;
                combined.put(ms.material, sum);
            }
        }
        List<MaterialStack> result = new ArrayList<>(combined.size());
        for (Map.Entry<Material, Long> entry : combined.entrySet()) {
            result.add(new MaterialStack(entry.getKey(), entry.getValue()));
        }
        return result;
    }

    static int @NotNull [] splitCountChunks(int count) {
        if (count <= 0) {
            return new int[0];
        }
        int full = count / MAX_STACK_SIZE;
        int rem = count % MAX_STACK_SIZE;
        int[] chunks = new int[rem > 0 ? full + 1 : full];
        for (int i = 0; i < full; i++) {
            chunks[i] = MAX_STACK_SIZE;
        }
        if (rem > 0) {
            chunks[full] = rem;
        }
        return chunks;
    }

    static int @NotNull [] computeShrunkTierCounts(long totalMaterialAmount, long largeUnit,
                                                   long mediumUnit, long smallUnit) {
        if (totalMaterialAmount <= 0L || largeUnit <= 0L || mediumUnit <= 0L || smallUnit <= 0L) {
            return new int[] { 0, 0, 0 };
        }
        long largeCount = totalMaterialAmount / largeUnit;
        long rem = totalMaterialAmount % largeUnit;
        long mediumCount = rem / mediumUnit;
        rem %= mediumUnit;
        long smallCount = rem / smallUnit;

        if (mediumCount > 0L && smallCount > 0L) {
            long combinedAmount = mediumCount * mediumUnit + smallCount * smallUnit;
            long compactedSmall = combinedAmount / smallUnit;
            if (compactedSmall <= MAX_STACK_SIZE) {
                mediumCount = 0L;
                smallCount = compactedSmall;
            }
        }
        return new int[] { clampToInt(largeCount), clampToInt(mediumCount), clampToInt(smallCount) };
    }

    static <T> @NotNull List<T> prioritizeAndLimitOutputs(@Nullable List<T> entries,
                                                          @NotNull Function<T, Material> materialOf,
                                                          @NotNull ToLongFunction<T> amountOf,
                                                          @NotNull Predicate<Material> isAsh,
                                                          int maxOutputs) {
        if (entries == null || entries.isEmpty() || maxOutputs <= 0) {
            return Collections.emptyList();
        }
        List<T> sorted = new ArrayList<>(entries);
        sorted.sort((a, b) -> Long.compare(amountOf.applyAsLong(b), amountOf.applyAsLong(a)));

        List<T> primaryNonAsh = new ArrayList<>();
        List<T> duplicateNonAsh = new ArrayList<>();
        List<T> ashEntries = new ArrayList<>();
        Set<Material> seenNonAsh = new HashSet<>();

        for (T entry : sorted) {
            Material material = materialOf.apply(entry);
            if (isAsh.test(material)) {
                ashEntries.add(entry);
            } else if (seenNonAsh.add(material)) {
                primaryNonAsh.add(entry);
            } else {
                duplicateNonAsh.add(entry);
            }
        }

        List<T> result = new ArrayList<>(Math.min(maxOutputs, sorted.size()));
        appendUpToLimit(result, primaryNonAsh, maxOutputs);
        appendUpToLimit(result, duplicateNonAsh, maxOutputs);
        appendUpToLimit(result, ashEntries, maxOutputs);
        return result;
    }

    private static <T> void appendUpToLimit(List<T> target, List<T> source, int maxOutputs) {
        for (int i = 0; i < source.size() && target.size() < maxOutputs; i++) {
            target.add(source.get(i));
        }
    }

    private static int clampToInt(long value) {
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }
}
