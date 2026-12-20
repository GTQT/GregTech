package gregtech.api.util;

import gregtech.api.GTValues;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map.Entry;
import java.util.Random;
import java.util.function.Function;

/**
 * Pure math, color-packing, geometry, sizing, and string helpers extracted from {@link GTUtility},
 * {@link GTStringUtils}, and {@link KeyUtil}.
 */
public final class GTUtilityMath {

    private GTUtilityMath() {}

    public static <T> String[] mapToString(T[] array, Function<T, String> mapper) {
        String[] result = new String[array.length];
        for (int i = 0; i < array.length; i++) {
            result[i] = mapper.apply(array[i]);
        }
        return result;
    }

    public static int convertRGBtoOpaqueRGBA_CL(int colorValue) {
        return convertRGBtoRGBA_CL(colorValue, 255);
    }

    public static int convertRGBtoRGBA_CL(int colorValue, int opacity) {
        return colorValue << 8 | (opacity & 0xFF);
    }

    public static int convertOpaqueRGBA_CLtoRGB(int colorAlpha) {
        return colorAlpha >>> 8;
    }

    public static int convertRGBtoOpaqueRGBA_MC(int colorValue) {
        return convertRGBtoOpaqueRGBA_MC(colorValue, 255);
    }

    public static int convertRGBtoOpaqueRGBA_MC(int colorValue, int opacity) {
        return opacity << 24 | colorValue;
    }

    public static int convertRGBtoARGB(int colorValue) {
        return convertRGBtoARGB(colorValue, 0xFF);
    }

    public static int convertRGBtoARGB(int colorValue, int opacity) {
        if (((colorValue >> 24) & 0xFF) != 0) return colorValue;
        return opacity << 24 | colorValue;
    }

    public static int nearestLesserOrEqual(@NotNull long[] array, long value) {
        int low = 0;
        int high = array.length;
        while (low < high) {
            int middle = low + ((high - low) >>> 1);
            if (array[middle] <= value) low = middle + 1;
            else high = middle;
        }
        return low - 1;
    }

    public static int nearestLesser(@NotNull long[] array, long value) {
        int low = 0;
        int high = array.length;
        while (low < high) {
            int middle = low + ((high - low) >>> 1);
            if (array[middle] < value) low = middle + 1;
            else high = middle;
        }
        return low - 1;
    }

    public static byte getTierByVoltage(long voltage) {
        if (voltage >= GTValues.V[GTValues.MAX]) {
            return GTValues.MAX;
        }
        return getOCTierByVoltage(voltage);
    }

    public static byte getOCTierByVoltage(long voltage) {
        if (voltage <= GTValues.V[GTValues.ULV]) {
            return GTValues.ULV;
        }
        return (byte) ((62 - Long.numberOfLeadingZeros(voltage - 1)) >> 1);
    }

    public static byte getFloorTierByVoltage(long voltage) {
        if (voltage < GTValues.V[GTValues.LV]) {
            return GTValues.ULV;
        }
        if (voltage == GTValues.VOC[GTValues.MAX_TRUE]) {
            return GTValues.MAX_TRUE;
        }
        return (byte) ((60 - Long.numberOfLeadingZeros(voltage)) >> 1);
    }

    public static int getExplosionPower(long voltage) {
        return getTierByVoltage(voltage) + 1;
    }

    public static long scaleVoltage(long voltage, int workingTier) {
        if (workingTier == GTValues.LV) {
            return voltage;
        }
        int tierLower = Math.max(0, workingTier - 1);
        if (voltage > GTValues.V[tierLower]) {
            return voltage;
        }
        if (voltage <= 16) {
            return GTValues.VHA[workingTier];
        }
        while (voltage <= GTValues.V[workingTier - 1]) {
            voltage *= 4;
        }
        return Math.min(voltage, GTValues.VA[workingTier]);
    }

    public static <T> int getRandomItem(Random random, List<? extends Entry<Integer, T>> randomList, int size) {
        if (size < 0 || size > randomList.size()) throw new IllegalArgumentException("Invalid pool size: " + size);
        if (size == 0) return -1;
        long total = 0;
        for (int i = 0; i < size; i++) {
            int weight = randomList.get(i).getKey();
            if (weight <= 0) throw new IllegalArgumentException("Invalid weight: " + weight);
            total += weight;
        }
        long ticket = total <= Integer.MAX_VALUE ? random.nextInt((int) total) : nextWeight(random, total);
        for (int i = 0; i < size; i++) {
            ticket -= randomList.get(i).getKey();
            if (ticket < 0) return i;
        }
        throw new IllegalStateException("Weight table changed during selection");
    }

    private static long nextWeight(Random random, long bound) {
        long bits;
        long result;
        do {
            bits = random.nextLong() >>> 1;
            result = bits % bound;
        } while (bits - result + (bound - 1) < 0);
        return result;
    }

    @Nullable
    public static EnumFacing determineWrenchingSide(EnumFacing facing, float x, float y, float z) {
        if (facing == EnumFacing.DOWN || facing == EnumFacing.UP) {
            EnumFacing opposite = facing.getOpposite();
            if (x < 0.25) {
                return (z < 0.25 || z > 0.75) ? opposite : EnumFacing.WEST;
            }
            if (x > 0.75) {
                return (z < 0.25 || z > 0.75) ? opposite : EnumFacing.EAST;
            }
            if (z < 0.25) return EnumFacing.NORTH;
            if (z > 0.75) return EnumFacing.SOUTH;
            return facing;
        } else if (facing == EnumFacing.NORTH || facing == EnumFacing.SOUTH) {
            EnumFacing opposite = facing.getOpposite();
            if (x < 0.25) {
                return (y < 0.25 || y > 0.75) ? opposite : EnumFacing.WEST;
            }
            if (x > 0.75) {
                return (y < 0.25 || y > 0.75) ? opposite : EnumFacing.EAST;
            }
            if (y < 0.25) return EnumFacing.DOWN;
            if (y > 0.75) return EnumFacing.UP;
            return facing;
        } else if (facing == EnumFacing.WEST || facing == EnumFacing.EAST) {
            EnumFacing opposite = facing.getOpposite();
            if (z < 0.25) {
                return (y < 0.25 || y > 0.75) ? opposite : EnumFacing.NORTH;
            }
            if (z > 0.75) {
                return (y < 0.25 || y > 0.75) ? opposite : EnumFacing.SOUTH;
            }
            if (y < 0.25) return EnumFacing.DOWN;
            if (y > 0.75) return EnumFacing.UP;
            return facing;
        }
        return null;
    }

    @Nullable
    public static EnumFacing getFacingToNeighbor(@NotNull BlockPos main, @NotNull BlockPos neighbor) {
        int difX = neighbor.getX() - main.getX();
        int difY = neighbor.getY() - main.getY();
        int difZ = neighbor.getZ() - main.getZ();
        if (difX != 0) {
            if (difY != 0 || difZ != 0 || (difX != 1 && difX != -1)) return null;
            return difX > 0 ? EnumFacing.EAST : EnumFacing.WEST;
        }
        if (difY != 0) {
            if (difZ != 0 || (difY != 1 && difY != -1)) return null;
            return difY > 0 ? EnumFacing.UP : EnumFacing.DOWN;
        }
        if (difZ != 0) {
            if (difZ != 1 && difZ != -1) return null;
            return difZ > 0 ? EnumFacing.SOUTH : EnumFacing.NORTH;
        }
        return null;
    }

    public static boolean arePosEqual(BlockPos pos1, BlockPos pos2) {
        return pos1.getX() == pos2.getX() && pos1.getY() == pos2.getY() && pos1.getZ() == pos2.getZ();
    }

    public static int defaultTankSize(int tier) {
        if (tier <= GTValues.LV) return 8000;
        if (tier == GTValues.MV) return 12000;
        if (tier == GTValues.HV) return 16000;
        if (tier == GTValues.EV) return 32000;
        return 64000;
    }

    public static int hvCappedTankSize(int tier) {
        if (tier <= GTValues.LV) return 8000;
        if (tier == GTValues.MV) return 12000;
        return 16000;
    }

    public static int largeTankSize(int tier) {
        if (tier <= GTValues.LV) return 32000;
        if (tier == GTValues.MV) return 48000;
        return 64000;
    }

    public static int steamGeneratorTankSize(int tier) {
        if (tier <= GTValues.LV) return 16000;
        if (tier == GTValues.MV) return 32000;
        return 64000;
    }

    public static int genericGeneratorTankSize(int tier) {
        if (tier <= GTValues.LV) return 4000;
        if (tier == GTValues.MV) return 8000;
        return 16000;
    }

    public static double genericGeneratorEfficiency(int tier) {
        switch (tier) {
            case 0:
                return 1.00;
            case 1:
                return 0.95;
            case 2:
                return 0.90;
            case 3:
                return 0.85;
            case 4:
                return 0.80;
            case 5:
                return 0.60;
            default:
                return 1.0;
        }
    }

    public static double genericGeneratorEfficiencyWithOffset(int tier, int offset) {
        return genericGeneratorEfficiency(tier - offset);
    }

    public static String toLowerCaseUnderscore(String string) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < string.length(); i++) {
            if (i != 0 && (Character.isUpperCase(string.charAt(i)) ||
                    (Character.isDigit(string.charAt(i - 1)) ^ Character.isDigit(string.charAt(i))))) {
                result.append('_');
            }
            result.append(Character.toLowerCase(string.charAt(i)));
        }
        return result.toString();
    }

    public static String lowerUnderscoreToUpperCamel(String string) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < string.length(); i++) {
            if (string.charAt(i) == '_') continue;
            if (i == 0 || string.charAt(i - 1) == '_') {
                result.append(Character.toUpperCase(string.charAt(i)));
            } else {
                result.append(string.charAt(i));
            }
        }
        return result.toString();
    }

    public static String replace(String str, int index, char replace) {
        if (str == null) {
            return null;
        } else if (index < 0 || index >= str.length()) {
            return str;
        }
        char[] chars = str.toCharArray();
        chars[index] = replace;
        return String.valueOf(chars);
    }

    public static int safeCastLongToInt(long num) {
        if (num > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        } else if (num < Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        return (int) num;
    }

    public static int multiplySaturated(int a, int b) {
        return safeCastLongToInt((long) a * b);
    }

    public static long multiplySaturated(long a, long b) {
        if (a > 0 && b > 0 && a > Long.MAX_VALUE / b) return Long.MAX_VALUE;
        if (a < 0 && b < 0 && a < Long.MAX_VALUE / b) return Long.MAX_VALUE;
        if (a > 0 && b < 0 && b < Long.MIN_VALUE / a) return Long.MIN_VALUE;
        if (a < 0 && b > 0 && a < Long.MIN_VALUE / b) return Long.MIN_VALUE;
        return a * b;
    }

    public static double calculateDurabilityFromDamageTaken(int damageTaken, int maxDurability) {
        return (double) damageTaken / maxDurability;
    }

    public static double calculateDurabilityFromRemaining(int remainingDurability, int maxDurability) {
        return (double) (maxDurability - remainingDurability) / maxDurability;
    }

    public static int computeButtonIncrement(boolean shift, boolean ctrl, boolean alt) {
        int adjust = 1;
        if (shift) adjust *= 4;
        if (ctrl) adjust *= 16;
        if (alt) adjust *= 64;
        return adjust;
    }

    public static float computeAdjustOverlayScale(int textLength) {
        if (textLength == 3) return 0.9f;
        if (textLength == 4) return 0.8f;
        if (textLength > 4) return 0.7f;
        return 1.0f;
    }

    public static float computeMultiplierKeyScale(int multiplier) {
        if (multiplier < 10) return 1.0f;
        if (multiplier < 100) return 0.8f;
        if (multiplier < 1000) return 0.6f;
        return 0.5f;
    }

    public static boolean rectanglesCollide(@NotNull Rectangle2D a, @NotNull Rectangle2D b) {
        return (a.getX() <= b.getX() + b.getWidth()) &&
                (a.getX() + a.getWidth() >= b.getX()) &&
                (a.getY() <= b.getY() + b.getHeight()) &&
                (a.getY() + a.getHeight() >= b.getY());
    }

    @NotNull
    public static String ticksToElapsedTime(int ticks) {
        int seconds = ticks / 20;
        int minutes = seconds / 60;
        seconds = seconds % 60;
        return seconds < 10 ? minutes + ":0" + seconds : minutes + ":" + seconds;
    }
}
