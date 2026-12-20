package gregtech.api.unification;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTUtility;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

final class OreDictUnifierHelper {

    static final int FORM_NONE = 0;
    static final int FORM_DUST = 1;
    static final int FORM_DUST_SMALL = 2;
    static final int FORM_DUST_TINY = 3;
    static final int FORM_BLOCK = 4;
    static final int FORM_INGOT = 5;
    static final int FORM_NUGGET = 6;

    private OreDictUnifierHelper() {}

    static @NotNull List<String> splitCamelCase(@NotNull String oreName) {
        List<String> splits = new ArrayList<>();
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < oreName.length(); i++) {
            char character = oreName.charAt(i);
            if (Character.isUpperCase(character)) {
                if (builder.length() > 0) {
                    splits.add(builder.toString());
                    builder.setLength(0);
                    builder.append(character);
                } else {
                    splits.add(Character.toString(character));
                }
            } else {
                builder.append(character);
            }
        }
        if (builder.length() > 0) {
            splits.add(builder.toString());
        }
        return splits;
    }

    static @Nullable UnificationEntry resolveOreName(@NotNull String oreName,
                                                     @NotNull Function<String, OrePrefix> prefixLookup,
                                                     @NotNull Function<String, Material> materialLookup) {
        OrePrefix directPrefix = prefixLookup.apply(oreName);
        if (directPrefix != null) {
            return new UnificationEntry(directPrefix, null);
        }
        List<String> splits = splitCamelCase(oreName);
        StringBuilder prefixBuffer = new StringBuilder();
        StringBuilder suffixBuffer = new StringBuilder();
        for (int i = 0; i < splits.size() - 1; i++) {
            prefixBuffer.append(splits.get(i));
            OrePrefix maybePrefix = prefixLookup.apply(prefixBuffer.toString());
            if (maybePrefix == null) {
                continue;
            }
            suffixBuffer.setLength(0);
            for (int j = i + 1; j < splits.size(); j++) {
                suffixBuffer.append(splits.get(j));
            }
            String underscoreName = GTUtility.toLowerCaseUnderscore(suffixBuffer.toString());
            Material possibleMaterial = materialLookup.apply(underscoreName);
            if (possibleMaterial != null) {
                return new UnificationEntry(maybePrefix, possibleMaterial);
            }
        }
        return null;
    }

    static int selectDustForm(long materialAmount, long unitM) {
        if (materialAmount <= 0L || unitM <= 0L) {
            return FORM_NONE;
        }
        if (materialAmount % unitM == 0L || materialAmount / unitM >= 16L) {
            return FORM_DUST;
        }
        if (isScaledMultiple(materialAmount, 4, unitM) || materialAmount / unitM >= 8L) {
            return FORM_DUST_SMALL;
        }
        if (materialAmount >= ceilDiv(unitM, 9)) {
            return FORM_DUST_TINY;
        }
        return FORM_NONE;
    }

    static int computeDustCount(int form, long materialAmount, long unitM) {
        if (materialAmount <= 0L || unitM <= 0L) {
            return 0;
        }
        if (form == FORM_DUST) {
            return clampStackSize(materialAmount / unitM);
        }
        if (form == FORM_DUST_SMALL) {
            return scaleAndDivideToInt(materialAmount, 4, unitM);
        }
        if (form == FORM_DUST_TINY) {
            return scaleAndDivideToInt(materialAmount, 9, unitM);
        }
        return 0;
    }

    static int selectIngotForm(long materialAmount, long unitM) {
        if (materialAmount <= 0L || unitM <= 0L) {
            return FORM_NONE;
        }
        if (unitM <= Long.MAX_VALUE / 9L && materialAmount % (unitM * 9L) == 0L) {
            return FORM_BLOCK;
        }
        if (materialAmount % unitM == 0L || materialAmount / unitM >= 16L) {
            return FORM_INGOT;
        }
        if (materialAmount >= ceilDiv(unitM, 9)) {
            return FORM_NUGGET;
        }
        return FORM_NONE;
    }

    static int computeIngotCount(int form, long materialAmount, long unitM) {
        if (materialAmount <= 0L || unitM <= 0L) {
            return 0;
        }
        if (form == FORM_BLOCK) {
            if (unitM > Long.MAX_VALUE / 9L) {
                return 0;
            }
            return clampStackSize(materialAmount / (unitM * 9L));
        }
        if (form == FORM_INGOT) {
            return clampStackSize(materialAmount / unitM);
        }
        if (form == FORM_NUGGET) {
            return scaleAndDivideToInt(materialAmount, 9, unitM);
        }
        return 0;
    }

    static int clampStackSize(long count) {
        if (count <= 0L) {
            return 0;
        }
        return count > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) count;
    }

    static int compareByModNamespace(@Nullable ResourceLocation first, @Nullable ResourceLocation second) {
        String firstNs = first == null ? "" : first.getNamespace();
        String secondNs = second == null ? "" : second.getNamespace();
        return firstNs.compareTo(secondNs);
    }

    private static boolean isScaledMultiple(long amount, int factor, long unitM) {
        long divisor = unitM / gcd(factor, unitM);
        return amount % divisor == 0L;
    }

    private static long gcd(long a, long b) {
        while (b != 0L) {
            long tmp = a % b;
            a = b;
            b = tmp;
        }
        return a;
    }

    private static long ceilDiv(long value, int divisor) {
        long q = value / divisor;
        return value % divisor == 0L ? q : q + 1L;
    }

    private static int scaleAndDivideToInt(long amount, int factor, long unitM) {
        long q = amount / unitM;
        if (q > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        long r = amount % unitM;
        long rScaled;
        if (r <= Long.MAX_VALUE / factor) {
            rScaled = (r * factor) / unitM;
        } else {
            rScaled = 0L;
            long acc = 0L;
            long threshold = unitM - r;
            for (int i = 0; i < factor; i++) {
                if (acc >= threshold) {
                    rScaled++;
                    acc -= threshold;
                } else {
                    acc += r;
                }
            }
        }
        return clampStackSize(q * factor + rScaled);
    }
}
