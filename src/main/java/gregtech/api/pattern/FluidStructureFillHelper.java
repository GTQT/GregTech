package gregtech.api.pattern;

/**
 * Pure, bootstrap-free status classification helpers extracted from {@link FluidStructureElements}.
 * Contains zero static initializers and zero enum {@code switch} tables.
 */
public final class FluidStructureFillHelper {

    public static final int CELL_STILL_MATCH = 0;
    public static final int CELL_NEEDS_FILL = 1;
    public static final int CELL_MISMATCH = 2;

    public static final int FILL_SKIP_ALREADY_STILL = 0;
    public static final int FILL_WAIT_RETRY = 1;
    public static final int FILL_PLACE = 2;
    public static final int FILL_DROP_INVALID = 3;

    private FluidStructureFillHelper() {}

    public static int classifyFluidCell(boolean matchesStillState, boolean isAir, boolean isSameFluidBlock) {
        if (matchesStillState) {
            return CELL_STILL_MATCH;
        }
        if (isAir || isSameFluidBlock) {
            return CELL_NEEDS_FILL;
        }
        return CELL_MISMATCH;
    }

    public static boolean hasFullBucket(int availableAmount, int bucketVolume) {
        return bucketVolume > 0 && availableAmount >= bucketVolume;
    }

    public static int classifyFillTarget(boolean blockLoaded,
                                         boolean alreadyStill,
                                         boolean isAir,
                                         boolean isSameFluidBlock) {
        if (!blockLoaded) {
            return FILL_WAIT_RETRY;
        }
        if (alreadyStill) {
            return FILL_SKIP_ALREADY_STILL;
        }
        if (isAir || isSameFluidBlock) {
            return FILL_PLACE;
        }
        return FILL_DROP_INVALID;
    }

    public static boolean shouldCommitRemoval(boolean placed, boolean drainedFullBucket) {
        return placed && drainedFullBucket;
    }
}
