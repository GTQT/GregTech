package gregtech.common.metatileentities.multi.electric.centralmonitor;

import net.minecraft.util.EnumFacing;

public final class CentralMonitorHelper {

    private static final int MIN_HEIGHT = 2;
    private static final int MAX_HEIGHT = 9;
    private static final float MIN_SCALE = 1.0f;
    private static final float MAX_SCALE = 8.0f;
    private static final double SLOT_BUTTON_Y_MIN = 1.0 / 16.0;
    private static final double SLOT_BUTTON_Y_MAX = 4.0 / 16.0;
    private static final double SLOT_DEC_X_MIN = 1.0 / 16.0;
    private static final double SLOT_DEC_X_MAX = 4.0 / 16.0;
    private static final double SLOT_INC_X_MIN = 12.0 / 16.0;
    private static final double SLOT_INC_X_MAX = 15.0 / 16.0;

    private CentralMonitorHelper() {}

    public static int computeScreenX(EnumFacing frontFacing, EnumFacing spin,
                                     int controllerX, int controllerY, int controllerZ,
                                     int screenX, int screenY, int screenZ) {
        EnumFacing.Axis frontAxis = frontFacing.getAxis();
        EnumFacing.Axis spinAxis = spin.getAxis();
        if (frontAxis == EnumFacing.Axis.Y) {
            if (spinAxis == EnumFacing.Axis.X) {
                return Math.abs(controllerZ - screenZ) - 1;
            }
            return Math.abs(controllerX - screenX) - 1;
        }
        if (frontAxis == EnumFacing.Axis.X) {
            if (spinAxis == EnumFacing.Axis.Z) {
                return Math.abs(controllerZ - screenZ) - 1;
            }
            return Math.abs(controllerY - screenY) - 1;
        }
        if (spinAxis == EnumFacing.Axis.Z) {
            return Math.abs(controllerX - screenX) - 1;
        }
        return Math.abs(controllerY - screenY) - 1;
    }

    public static int computeScreenY(EnumFacing frontFacing, EnumFacing spin, int height,
                                     int controllerX, int controllerY, int controllerZ,
                                     int screenX, int screenY, int screenZ) {
        EnumFacing.Axis frontAxis = frontFacing.getAxis();
        EnumFacing.Axis spinAxis = spin.getAxis();
        int dist;
        if (frontAxis == EnumFacing.Axis.Y) {
            if (spinAxis == EnumFacing.Axis.X) {
                dist = Math.abs(controllerX - spin.getXOffset() - screenX);
            } else {
                dist = Math.abs(controllerZ - spin.getZOffset() - screenZ);
            }
        } else if (frontAxis == EnumFacing.Axis.X) {
            if (spinAxis == EnumFacing.Axis.Z) {
                dist = Math.abs(controllerY + spin.getZOffset() - screenY);
            } else {
                dist = Math.abs(controllerZ + spin.getXOffset() * frontFacing.rotateY().getZOffset() - screenZ);
            }
        } else if (spinAxis == EnumFacing.Axis.Z) {
            dist = Math.abs(controllerY + spin.getZOffset() - screenY);
        } else {
            dist = Math.abs(controllerX + spin.getXOffset() * frontFacing.rotateY().getXOffset() - screenX);
        }
        return height - dist - 1;
    }

    public static boolean isScreenCoordInBounds(int x, int y, int width, int height) {
        return x >= 0 && x < width && y >= 0 && y < height;
    }

    public static double[] computeHitLocalCoords(EnumFacing sideHit,
                                                 double hitX, double hitY, double hitZ,
                                                 int blockX, int blockY, int blockZ) {
        double dX = sideHit.getAxis() == EnumFacing.Axis.X ? hitZ - blockZ : hitX - blockX;
        double dY = sideHit.getAxis() == EnumFacing.Axis.Y ? hitZ - blockZ : hitY - blockY;
        dX = 1.0 - dX;
        dY = 1.0 - dY;
        if (sideHit.getYOffset() < 0) {
            dY = 1.0 - dY;
        }
        if (sideHit == EnumFacing.WEST || sideHit == EnumFacing.SOUTH) {
            dX = 1.0 - dX;
        } else if (sideHit == EnumFacing.UP) {
            dX = 1.0 - dX;
            dY = 1.0 - dY;
        }
        return new double[] { dX, dY };
    }

    public static double computeScaledHitX(double localX, int columnOffset, float scale) {
        if (!Float.isFinite(scale) || scale <= 0.0f) {
            return Double.NaN;
        }
        return (localX + columnOffset) / scale;
    }

    public static double computeScaledHitY(double localY, int rowOffset, float scale) {
        if (!Float.isFinite(scale) || scale <= 0.0f) {
            return Double.NaN;
        }
        return (localY + rowOffset) / scale;
    }

    public static boolean isWithinNormalizedBounds(double x, double y) {
        return x >= 0.0 && x <= 1.0 && y >= 0.0 && y <= 1.0;
    }

    public static int resolveSneakSlotDelta(double x, double y) {
        if (y > SLOT_BUTTON_Y_MIN && y < SLOT_BUTTON_Y_MAX) {
            if (x > SLOT_DEC_X_MIN && x < SLOT_DEC_X_MAX) {
                return -1;
            }
            if (x > SLOT_INC_X_MIN && x < SLOT_INC_X_MAX) {
                return 1;
            }
        }
        return 0;
    }

    public static int sanitizeConfigSlot(int requestedSlot, int currentSlot) {
        if (requestedSlot >= 0) {
            return requestedSlot;
        }
        return currentSlot >= 0 ? currentSlot : 0;
    }

    public static float sanitizeConfigScale(float requestedScale, float currentScale) {
        if (Float.isFinite(requestedScale) && requestedScale >= MIN_SCALE && requestedScale <= MAX_SCALE) {
            return requestedScale;
        }
        if (Float.isFinite(currentScale) && currentScale >= MIN_SCALE && currentScale <= MAX_SCALE) {
            return currentScale;
        }
        return MIN_SCALE;
    }

    public static int clampModeOrdinal(int rawOrdinal, int modeCount) {
        if (modeCount <= 0) {
            throw new IllegalArgumentException("modeCount must be positive, got " + modeCount);
        }
        if (rawOrdinal < 0) {
            return 0;
        }
        if (rawOrdinal >= modeCount) {
            return modeCount - 1;
        }
        return rawOrdinal;
    }

    public static int resolvePreviewHeight(int requestedHeight, int fallbackHeight) {
        if (requestedHeight >= MIN_HEIGHT && requestedHeight <= MAX_HEIGHT) {
            return requestedHeight;
        }
        return fallbackHeight;
    }

    public static long computeMonitorEnergyCost(long energyCostPerPart, int partCount) {
        if (energyCostPerPart <= 0L || partCount <= 0) {
            return 0L;
        }
        if (energyCostPerPart > Long.MAX_VALUE / partCount) {
            return Long.MAX_VALUE;
        }
        return energyCostPerPart * partCount;
    }
}
