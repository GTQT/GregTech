package gregtech.common.covers;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

final class CoverDigitalInterfaceHelper {

    private static final int MODE_FLUID = 0;
    private static final int MODE_ITEM = 1;
    private static final int MODE_ENERGY = 2;
    private static final int MODE_MACHINE = 3;
    private static final int MODE_PROXY = 4;

    private static final int COLOR_LOW_ENERGY = 0xFFFF2F39;
    private static final int COLOR_WORKING = 0xFF00FF00;
    private static final int COLOR_IDLE = 0xFFFF662E;

    private CoverDigitalInterfaceHelper() {}

    static long saturatePerSecondFromPerTick(long averagePerTick) {
        if (averagePerTick <= 0L) {
            return 0L;
        }
        if (averagePerTick > Long.MAX_VALUE / 20L) {
            return Long.MAX_VALUE;
        }
        return averagePerTick * 20L;
    }

    static boolean isSubscribableModeOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < MODE_PROXY;
    }

    static boolean shouldSyncMode(int modeOrdinal, int[] proxyMode, int targetOrdinal) {
        if (!isSubscribableModeOrdinal(targetOrdinal)) {
            return false;
        }
        return modeOrdinal == targetOrdinal || (modeOrdinal == MODE_PROXY && proxyMode[targetOrdinal] > 0);
    }

    static boolean shouldIgnoreModeUpdate(int curMode, int curSlot, int curSpin,
                                          int newMode, int newSlot, int newSpin) {
        return curMode == newMode && (curSlot == newSlot || newSlot < 0) && curSpin == newSpin;
    }

    static int resolveNextSlot(int currentSlot, int newSlot) {
        return newSlot < 0 ? currentSlot : newSlot;
    }

    static int resolveSlotArrowClick(int currentSlot, int maxSlotLimit, int sideOrdinal,
                                     double localX, double localY, double localZ) {
        double y = 1.0 - localY;
        if (y <= 1.0 / 16.0 || y >= 4.0 / 16.0) {
            return -1;
        }
        double x;
        switch (sideOrdinal) {
            case 5:
                x = 1.0 - localZ;
                break;
            case 3:
                x = localX;
                break;
            case 4:
                x = localZ;
                break;
            case 2:
                x = 1.0 - localX;
                break;
            default:
                return -1;
        }
        if (x > 1.0 / 16.0 && x < 4.0 / 16.0) {
            return currentSlot > 0 ? currentSlot - 1 : Math.max(0, maxSlotLimit - 1);
        }
        if (x > 12.0 / 16.0 && x < 15.0 / 16.0) {
            return (long) currentSlot + 1L >= maxSlotLimit ? 0 : currentSlot + 1;
        }
        return -1;
    }

    static void appendEnergyHistory(List<Long> inList, List<Long> outList,
                                    long inVal, long outVal, int maxSamples) {
        inList.add(inVal);
        outList.add(outVal);
        while (inList.size() > maxSamples) {
            inList.remove(0);
            if (!outList.isEmpty()) {
                outList.remove(0);
            }
        }
    }

    static int resolveMachineStatusColor(long energyStored, long energyCapability, boolean isWorkingEnabled) {
        boolean lowEnergy = energyCapability > 0L &&
                (energyStored < 0L || (energyStored <= Long.MAX_VALUE / 10L && energyCapability > 10L * energyStored));
        if (lowEnergy) {
            return COLOR_LOW_ENERGY;
        }
        return isWorkingEnabled ? COLOR_WORKING : COLOR_IDLE;
    }

    static float computeBarWidth(long current, long max, float minWidth) {
        if (max <= 0L) {
            return minWidth;
        }
        return Math.max(minWidth, (float) ((double) current * 14.0 / ((double) max * 16.0)));
    }

    static float computeFluidBarHeight(int amount, int capacity) {
        if (capacity <= 0) {
            return 0f;
        }
        return 10f / 16f * Math.max((float) amount / (float) capacity, 0.001f);
    }

    static int selectContrastTextColor(int rgb) {
        int avg = ((rgb & 0xFF) + ((rgb >> 8) & 0xFF) + ((rgb >> 16) & 0xFF)) / 3;
        return avg > 127 ? 0x0 : 0xFFFFFFFF;
    }

    static String formatDisplayAmount(long number, int modeOrdinal) {
        if (modeOrdinal == MODE_MACHINE) {
            return number + "%";
        }
        int unitCol = modeOrdinal == MODE_FLUID ? 1 :
                modeOrdinal == MODE_ITEM ? 2 :
                        modeOrdinal == MODE_ENERGY ? 3 : 0;
        if (number / 1000L == 0L) {
            return number + unitSuffix(0, unitCol);
        }
        int i = 1;
        while (number / 10_000_000L != 0L && i < 5) {
            number /= 1000L;
            i++;
        }
        DecimalFormat format = new DecimalFormat("#.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return format.format(number / 1000.0) + unitSuffix(i, unitCol);
    }

    static String unitSuffix(int row, int col) {
        if (col == 1) {
            switch (row) {
                case 0:
                    return "mB";
                case 1:
                    return "B";
                case 2:
                    return "KB";
                case 3:
                    return "MB";
                case 4:
                    return "GB";
                case 5:
                    return "TB";
                default:
                    return "";
            }
        }
        if (col == 2) {
            switch (row) {
                case 1:
                    return "K";
                case 2:
                    return "M";
                case 3:
                    return "G";
                case 4:
                    return "T";
                case 5:
                    return "P";
                default:
                    return "";
            }
        }
        if (col == 3) {
            switch (row) {
                case 0:
                    return "EU";
                case 1:
                    return "KEU";
                case 2:
                    return "MEU";
                case 3:
                    return "GEU";
                case 4:
                    return "TEU";
                case 5:
                    return "PEU";
                default:
                    return "";
            }
        }
        return "";
    }
}
