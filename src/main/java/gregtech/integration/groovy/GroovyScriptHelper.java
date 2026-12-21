package gregtech.integration.groovy;

import gregtech.api.GTValues;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.store.FluidStorageKey;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.unification.Element;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;

final class GroovyScriptHelper {

    private GroovyScriptHelper() {}

    static String @NotNull [] splitObjectName(@Nullable String toSplit) {
        if (toSplit == null) {
            throw new IllegalArgumentException("Object name must not be null");
        }
        String[] resultSplit = { GTValues.MODID, toSplit };
        int colon = toSplit.indexOf(':');
        if (colon >= 0) {
            resultSplit[1] = toSplit.substring(colon + 1);
            if (colon > 0) {
                resultSplit[0] = toSplit.substring(0, colon);
            }
        }
        return resultSplit;
    }

    static String @NotNull [] splitMaterialResource(@Nullable String input, @Nullable String defaultDomain) {
        if (input == null) {
            throw new IllegalArgumentException("Material resource string must not be null");
        }
        String fallback = defaultDomain == null ? GTValues.MODID : defaultDomain;
        int colon = input.indexOf(':');
        if (colon >= 0) {
            String domain = colon > 0 ? input.substring(0, colon) : fallback;
            return new String[] { domain, input.substring(colon + 1) };
        }
        return new String[] { fallback, input };
    }

    static int normalizeOverride(int value) {
        return value == 0 ? -1 : value;
    }

    static int normalizeDustHarvestLevel(int harvestLevel) {
        return harvestLevel == 0 ? 2 : harvestLevel;
    }

    static int normalizeToolHarvestLevel(int harvestLevel) {
        return harvestLevel == 0 ? 2 : harvestLevel;
    }

    static int normalizeToolEnchantability(int enchantability) {
        return enchantability == 0 ? 10 : enchantability;
    }

    static int normalizeOreMultiplier(int multiplier) {
        return multiplier == 0 ? 1 : multiplier;
    }

    static int normalizeDurabilityMultiplier(int multiplier) {
        return multiplier <= 0 ? 1 : multiplier;
    }

    @NotNull
    static FluidStorageKey toFluidStorageKey(@Nullable FluidState state) {
        if (state == FluidState.LIQUID) return FluidStorageKeys.LIQUID;
        if (state == FluidState.GAS) return FluidStorageKeys.GAS;
        if (state == FluidState.PLASMA) return FluidStorageKeys.PLASMA;
        throw new IllegalArgumentException("Unsupported fluid state: " + state);
    }

    @Nullable
    static Element findElementByNameOrSymbol(@Nullable String query, @Nullable Element directMatch,
                                             @NotNull Collection<Element> allElements) {
        if (directMatch != null) {
            return directMatch;
        }
        if (query != null && query.length() <= 6) {
            for (Element candidate : allElements) {
                if (candidate != null && query.equals(candidate.symbol)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    @NotNull
    static String formatGroovyItemExpression(@Nullable String metaItemId, @Nullable String fallbackCode,
                                             @Nullable String nbtGroovyCode, int amount) {
        StringBuilder builder = new StringBuilder();
        if (metaItemId != null) {
            builder.append("metaitem('").append(metaItemId).append("')");
        } else if (fallbackCode != null) {
            builder.append(fallbackCode);
        }
        if (builder.length() > 0 && nbtGroovyCode != null) {
            builder.append(".withNbt(").append(nbtGroovyCode).append(")");
        }
        if (builder.length() > 0 && amount > 1) {
            builder.append(" * ").append(amount);
        }
        return builder.toString();
    }

    @NotNull
    static String formatRecipeRemoveLine(@NotNull String mapUnlocalizedName, long eut,
                                         @NotNull List<String> itemExpressions,
                                         @NotNull List<String> fluidExpressions) {
        StringBuilder builder = new StringBuilder();
        builder.append("mods.gregtech.")
                .append(mapUnlocalizedName)
                .append(".removeByInput(")
                .append(eut)
                .append(", ");
        appendListOrNull(builder, itemExpressions);
        builder.append(", ");
        appendListOrNull(builder, fluidExpressions);
        builder.append(")");
        return builder.toString();
    }

    private static void appendListOrNull(@NotNull StringBuilder builder, @NotNull List<String> entries) {
        if (entries.isEmpty()) {
            builder.append("null");
            return;
        }
        builder.append("[");
        for (int i = 0; i < entries.size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(entries.get(i));
        }
        builder.append("]");
    }
}
