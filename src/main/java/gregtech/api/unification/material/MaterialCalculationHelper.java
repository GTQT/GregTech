package gregtech.api.unification.material;

import gregtech.api.GTValues;
import gregtech.api.unification.Element;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.stack.MaterialStack;
import gregtech.api.util.GTUtility;
import gregtech.api.util.SmallDigits;

import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.ToLongFunction;

final class MaterialCalculationHelper {

    static final int DEFAULT_RGB = 0xFFFFFF;

    private MaterialCalculationHelper() {}

    static long calculateWeightedAverage(@Nullable List<MaterialStack> components,
                                         @NotNull ToLongFunction<Material> extractor,
                                         long emptyFallback) {
        if (components == null || components.isEmpty()) {
            return emptyFallback;
        }
        long totalAmount = 0L;
        long weightedSum = 0L;
        long minValue = Long.MAX_VALUE;
        long maxValue = Long.MIN_VALUE;
        boolean hasValid = false;
        boolean overflow = false;

        for (MaterialStack stack : components) {
            if (stack == null || stack.material == null || stack.amount <= 0L) {
                continue;
            }
            long value = extractor.applyAsLong(stack.material);
            if (!hasValid) {
                minValue = value;
                maxValue = value;
                hasValid = true;
            } else {
                if (value < minValue) minValue = value;
                if (value > maxValue) maxValue = value;
            }
            if (!overflow) {
                try {
                    long term = Math.multiplyExact(stack.amount, value);
                    weightedSum = Math.addExact(weightedSum, term);
                    totalAmount = Math.addExact(totalAmount, stack.amount);
                } catch (ArithmeticException ex) {
                    overflow = true;
                }
            }
        }
        if (!hasValid) {
            return emptyFallback;
        }
        if (!overflow) {
            return weightedSum / totalAmount;
        }
        if (minValue == maxValue) {
            return minValue;
        }
        double dSum = 0.0D;
        double dTotal = 0.0D;
        for (MaterialStack stack : components) {
            if (stack == null || stack.material == null || stack.amount <= 0L) {
                continue;
            }
            dSum += (double) stack.amount * (double) extractor.applyAsLong(stack.material);
            dTotal += (double) stack.amount;
        }
        long approx = (long) (dSum / dTotal);
        if (approx < minValue) return minValue;
        if (approx > maxValue) return maxValue;
        return approx;
    }

    static int calculateAverageRGB(@Nullable List<MaterialStack> components) {
        if (components == null || components.isEmpty()) {
            return DEFAULT_RGB;
        }
        double rSum = 0.0D;
        double gSum = 0.0D;
        double bSum = 0.0D;
        double totalAmount = 0.0D;
        int minR = 255, maxR = 0;
        int minG = 255, maxG = 0;
        int minB = 255, maxB = 0;
        boolean hasValid = false;

        for (MaterialStack stack : components) {
            if (stack == null || stack.material == null || stack.amount <= 0L) {
                continue;
            }
            int rgb = stack.material.getMaterialRGB();
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;
            if (!hasValid) {
                minR = maxR = r;
                minG = maxG = g;
                minB = maxB = b;
                hasValid = true;
            } else {
                if (r < minR) minR = r;
                if (r > maxR) maxR = r;
                if (g < minG) minG = g;
                if (g > maxG) maxG = g;
                if (b < minB) minB = b;
                if (b > maxB) maxB = b;
            }
            double w = stack.amount;
            rSum += r * w;
            gSum += g * w;
            bSum += b * w;
            totalAmount += w;
        }
        if (!hasValid) {
            return DEFAULT_RGB;
        }
        int avgR = minR == maxR ? minR : clampChannel((int) (rSum / totalAmount), minR, maxR);
        int avgG = minG == maxG ? minG : clampChannel((int) (gSum / totalAmount), minG, maxG);
        int avgB = minB == maxB ? minB : clampChannel((int) (bSum / totalAmount), minB, maxB);
        return (avgR << 16) | (avgG << 8) | avgB;
    }

    static @NotNull String calculateChemicalFormula(@Nullable String existingFormula,
                                                    @Nullable Element element,
                                                    @Nullable List<MaterialStack> components) {
        if (existingFormula != null) {
            return existingFormula;
        }
        if (element != null) {
            return element.getSymbol();
        }
        if (components != null && !components.isEmpty()) {
            if (components.size() == 1) {
                MaterialStack stack = components.get(0);
                if (stack.amount == 1L) {
                    String singleFormula = stack.material.getChemicalFormula();
                    return singleFormula == null ? "" : singleFormula;
                }
            }
            StringBuilder builder = new StringBuilder();
            for (MaterialStack component : components) {
                builder.append(component.toFormatted());
            }
            return builder.toString();
        }
        return "";
    }

    static @Nullable String formatFormula(@Nullable String formula, boolean withFormatting) {
        if (formula == null) {
            return null;
        }
        return withFormatting ? SmallDigits.toSmallDownNumbers(formula) : formula;
    }

    static double calculateElementDecaysPerSecond(double halfLifeSeconds) {
        if (Double.isNaN(halfLifeSeconds) || halfLifeSeconds < 0.0D) {
            return 0.0D;
        }
        if (halfLifeSeconds == 0.0D) {
            return Double.POSITIVE_INFINITY;
        }
        return 6e23 * (Math.log(2.0D) * Math.exp(-Math.log(2.0D) / halfLifeSeconds));
    }

    static double calculateCompoundDecaysPerSecond(@Nullable List<MaterialStack> components) {
        if (components == null || components.isEmpty()) {
            return 0.0D;
        }
        double decaysPerSecond = 0.0D;
        for (MaterialStack stack : components) {
            if (stack != null && stack.material != null && stack.amount > 0L) {
                decaysPerSecond += stack.amount * stack.material.getDecaysPerSecond();
            }
        }
        return decaysPerSecond;
    }

    static void validateWorkingTier(int tier, @NotNull ResourceLocation resourceLocation) {
        if (tier < 0) {
            throw new IllegalArgumentException(
                    "Cannot set working tier for material " + resourceLocation + " to less than 0 (ULV)!");
        }
        if (tier > GTValues.MAX) {
            throw new IllegalArgumentException(
                    "Cannot set working tier for material " + resourceLocation + " to greater than 14 (MAX)!");
        }
    }

    static void validateMaterialName(@NotNull ResourceLocation resourceLocation) {
        String name = resourceLocation.getPath();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Material name cannot be empty!");
        }
        if (name.charAt(name.length() - 1) == '_') {
            throw new IllegalArgumentException("Material name cannot end with a '_'!");
        }
        if (!GTUtility.toLowerCaseUnderscore(GTUtility.lowerUnderscoreToUpperCamel(name)).equals(name)) {
            throw new IllegalArgumentException(
                    "Cannot add materials with names like 'materialnumber'! Use 'material_number' instead.");
        }
    }

    static boolean isAllIngotComponents(@NotNull List<MaterialStack> components) {
        if (components.isEmpty()) {
            return false;
        }
        for (MaterialStack materialStack : components) {
            if (!materialStack.material.hasProperty(PropertyKey.INGOT)) {
                return false;
            }
        }
        return true;
    }

    private static int clampChannel(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }
}
