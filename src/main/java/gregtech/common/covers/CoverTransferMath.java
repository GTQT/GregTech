package gregtech.common.covers;

final class CoverTransferMath {

    private CoverTransferMath() {}

    static int clampRate(long value, int maxRate) {
        int upper = Math.max(1, maxRate);
        if (value <= 1L) {
            return 1;
        }
        if (value >= upper) {
            return upper;
        }
        return (int) value;
    }

    static int adjustRate(int current, int delta, int maxRate) {
        return clampRate((long) current + delta, maxRate);
    }

    static int saturatingAddInt(int current, int delta) {
        return delta <= 0 ? current : (int) Math.min(Integer.MAX_VALUE, (long) current + delta);
    }

    static int normalizeUpdateTime(int raw, int fallback) {
        return raw <= 0 ? fallback : Math.min(raw, 100);
    }

    static int toRawPumpRateMb(int input, boolean bucketMode, int maxRate) {
        long raw = bucketMode ? (long) input * 1000L : input;
        return clampRate(raw, maxRate);
    }

    static int fromRawPumpRateMb(int rawMb, boolean bucketMode) {
        return bucketMode ? rawMb / 1000 : rawMb;
    }

    static int adjustRawPumpRateMb(int currentMb, int delta, boolean bucketMode, int maxRate) {
        long step = bucketMode ? (long) delta * 1000L : delta;
        return clampRate((long) currentMb + step, maxRate);
    }

    static int alignPumpRateToBucketMb(int currentMb, int maxRate) {
        return clampRate((currentMb / 1000L) * 1000L, maxRate);
    }

    static int parseFilterFluidRate(String raw, boolean bucketMode) {
        long value = Long.parseLong(raw);
        if (value <= 0L) {
            return 1;
        }
        if (bucketMode) {
            return value > Integer.MAX_VALUE / 1000L ? Integer.MAX_VALUE : (int) (value * 1000L);
        }
        return value >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }

    static String formatFilterFluidRate(int mb, boolean bucketMode) {
        return String.valueOf(bucketMode ? mb / 1000 : mb);
    }

    static int computeOverflowToVoid(int currentAmount, int keepLimit) {
        int safeKeep = Math.max(0, keepLimit);
        return currentAmount <= safeKeep ? 0 : currentAmount - safeKeep;
    }

    static boolean allowsManualInsert(boolean isExport, boolean disabled, boolean filtered, boolean matches) {
        return !(isExport && disabled) && (!filtered || matches);
    }

    static boolean allowsManualExtract(boolean isImport, boolean disabled, boolean filtered, boolean matches) {
        return !(isImport && disabled) && (!filtered || matches);
    }

    static boolean allowsFilteredInsert(boolean isExtractOnly, boolean allowFlow, boolean matches) {
        return isExtractOnly ? allowFlow : matches;
    }

    static boolean allowsFilteredExtract(boolean isInsertOnly, boolean allowFlow, boolean matches) {
        return isInsertOnly ? allowFlow : matches;
    }
}
