package gregtech.api.util;

/**
 * Pure contract-validation and transfer-accounting helpers extracted from {@link GTTransferUtils}.
 */
public final class GTTransferValidation {

    private GTTransferValidation() {}

    public static boolean isOutOfRangeFill(int rawFilled, int maxAmount) {
        return rawFilled < 0 || rawFilled > maxAmount;
    }

    public static int clampFilledAmount(int rawFilled, int maxAmount) {
        return Math.max(0, Math.min(rawFilled, maxAmount));
    }

    public static int computeTransferAmount(int simDrain, int simFill, int limit) {
        return Math.min(simFill, Math.min(simDrain, limit));
    }

    public static boolean isRemainderContractViolated(int requested, boolean canStack, int remainderCount) {
        return !canStack || remainderCount > requested;
    }

    public static boolean validateSingleTankDelta(int beforeAmt, int afterAmt, boolean beforeMatchesAfter,
                                                  boolean filledMatchesAfter, int clampedFilled) {
        int delta;
        if (beforeAmt > 0) {
            if (!beforeMatchesAfter || afterAmt < beforeAmt) {
                return false;
            }
            if (afterAmt > beforeAmt && !filledMatchesAfter) {
                return false;
            }
            delta = afterAmt - beforeAmt;
        } else if (afterAmt > 0) {
            if (!filledMatchesAfter) {
                return false;
            }
            delta = afterAmt;
        } else {
            delta = 0;
        }
        return delta == clampedFilled && delta > 0;
    }
}
