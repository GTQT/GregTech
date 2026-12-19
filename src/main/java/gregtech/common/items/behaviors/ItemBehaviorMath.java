package gregtech.common.items.behaviors;

/**
 * Pure, class-initializer-free arithmetic and validation helpers shared by item behaviors.
 */
public final class ItemBehaviorMath {

    private ItemBehaviorMath() {}

    public static int clampPage(int current, int delta, int maxPages) {
        if (maxPages <= 0) {
            return 0;
        }
        long target = (long) current + (long) delta;
        if (target <= 0L) {
            return 0;
        }
        long maxIndex = (long) maxPages - 1L;
        return target >= maxIndex ? (int) maxIndex : (int) target;
    }

    public static short setButtonBits(short bits, int pos, int state) {
        if (pos < 0 || pos >= 8) {
            return bits;
        }
        int shift = pos * 2;
        int cleared = (bits & 0xFFFF) & ~(3 << shift);
        return (short) (cleared | ((state & 3) << shift));
    }

    public static int getButtonBits(short bits, int pos) {
        if (pos < 0 || pos >= 8) {
            return 0;
        }
        return (bits >> (pos * 2)) & 3;
    }

    public static int clampModeIndex(int raw, int count) {
        if (count <= 0) {
            return 0;
        }
        return raw >= 0 && raw < count ? raw : 0;
    }

    public static int nextMode(int current, int count) {
        if (count <= 0) {
            return 0;
        }
        int normalized = Math.floorMod(current, count);
        return normalized + 1 == count ? 0 : normalized + 1;
    }

    public static int usesLeftAfterConsume(int usesLeft, int consumed) {
        if (usesLeft <= 0) {
            return 0;
        }
        if (consumed <= 0) {
            return usesLeft;
        }
        long remaining = (long) usesLeft - (long) consumed;
        return remaining <= 0L ? 0 : (int) remaining;
    }

    public static int clampRemainingDurability(int maxDurability, int currentDamage) {
        if (maxDurability <= 0 || currentDamage >= maxDurability) {
            return 0;
        }
        long remaining = (long) maxDurability - (long) Math.max(0, currentDamage);
        return remaining <= 0L ? 0 : (int) remaining;
    }

    public static boolean isMostlyHorizontal(double normalizedY) {
        return Double.isFinite(normalizedY) && Math.abs(normalizedY) < 1.0D / Math.sqrt(2.0D);
    }

    public static float miningLaserPitch(int mode) {
        switch (mode) {
            case 1:
                return 1.8F;
            case 2:
                return 0.8F;
            case 6:
                return 0.6F;
            case 5:
            case 7:
                return 1.2F;
            default:
                return 1.0F;
        }
    }

    public static boolean doorIsRightHinge(int dx, int dz, float hitX, float hitZ) {
        return (dx < 0 && hitZ < 0.5F) || (dx > 0 && hitZ > 0.5F) || (dz < 0 && hitX > 0.5F) || (dz > 0 && hitX < 0.5F);
    }

    public static int chunkCoordFromBlock(int coord) {
        return coord >> 4;
    }

    public static int rotorMaxDurability(int durability) {
        if (durability <= 0) {
            return 0;
        }
        long base = (long) Math.pow(durability, 0.65D);
        return (int) Math.max(0L, 800L * base);
    }

    public static int rotorEfficiency(float speed) {
        if (!Float.isFinite(speed)) {
            return 0;
        }
        double raw = 60.0D + speed * 8.0D;
        long scaled = (long) Math.min(Integer.MAX_VALUE, Math.max(Integer.MIN_VALUE, raw));
        return (int) (scaled / 5L * 5L);
    }

    public static int rotorPower(float damage) {
        if (!Float.isFinite(damage)) {
            return 0;
        }
        double raw = 40.0D + damage * 30.0D;
        return (int) Math.min(Integer.MAX_VALUE, Math.max(Integer.MIN_VALUE, raw));
    }

    public static int rotorDurabilityPercent(int damage, int maxDurability) {
        if (maxDurability <= 0) {
            return 0;
        }
        int clampedDamage = Math.max(0, Math.min(damage, maxDurability));
        int usedPercent = (int) ((100L * clampedDamage) / maxDurability);
        return 100 - usedPercent;
    }

    public static int applyPartDamage(int current, int delta, int max) {
        if (max <= 0) {
            return 0;
        }
        long next = (long) Math.max(0, current) + (long) delta;
        if (next <= 0L) {
            return 0;
        }
        return next >= max ? max : (int) next;
    }

    public static boolean isDamageExhausted(int current, int delta, int max) {
        return max <= 0 || (long) Math.max(0, current) + (long) delta >= (long) max;
    }

    public static int advanceExposure(int current, int flux, int required) {
        if (required <= 0) {
            return 0;
        }
        long next = (long) Math.max(0, current) + (long) Math.max(0, flux);
        return next >= required ? required : (int) next;
    }

    public static float clampUnitFloat(float value) {
        if (!Float.isFinite(value) || value <= 0.0F) {
            return 0.0F;
        }
        return Math.min(1.0F, value);
    }

    public static int vajraIntervalStep(boolean shift, boolean ctrl) {
        int step = 1;
        if (shift) {
            step *= 10;
        }
        if (ctrl) {
            step *= 50;
        }
        return step;
    }

    public static int relocatorParticleCount(int blockCount) {
        int clamped = Math.max(1, blockCount);
        return Math.min(64, 16 + (int) Math.ceil(Math.sqrt(clamped) * 2.0D));
    }

    public static int resolvePreferredSprayMode(boolean preferDye, boolean supportsDye, boolean supportsArgb) {
        if (preferDye) {
            if (supportsDye) {
                return 0;
            }
            return supportsArgb ? 1 : -1;
        }
        if (supportsArgb) {
            return 1;
        }
        return supportsDye ? 0 : -1;
    }

    public static double durabilityFromRemaining(int remaining, int max) {
        if (max <= 0) {
            return 0.0D;
        }
        int clamped = Math.max(0, Math.min(remaining, max));
        return (double) (max - clamped) / (double) max;
    }
}
