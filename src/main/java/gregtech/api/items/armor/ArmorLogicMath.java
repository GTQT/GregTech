package gregtech.api.items.armor;

/**
 * Pure, {@code <clinit>}-free arithmetic and state-transition helpers for armor logic.
 * Contains no Minecraft, Forge, or client-only references so it is safe on dedicated servers and headless tests.
 */
public final class ArmorLogicMath {

    public static final float MAGIC_STEP_HEIGHT = 1.0023F;
    public static final float DEFAULT_STEP_HEIGHT = 0.6F;

    private ArmorLogicMath() {}

    public static long tieredCapacity(long base, int tier, int minTier) {
        if (base <= 0L) {
            return 0L;
        }
        long exp = (long) tier - (long) minTier;
        if (exp <= 0L) {
            return base;
        }
        long result = base;
        for (long i = 0L; i < exp; i++) {
            if (result > Long.MAX_VALUE / 4L) {
                return Long.MAX_VALUE;
            }
            result *= 4L;
        }
        return result;
    }

    public static int damageLimit(long charge, int energyPerUse, int scale, boolean hasContainer) {
        if (!hasContainer || charge <= 0L) {
            return 0;
        }
        if (energyPerUse <= 0 || scale <= 0) {
            return Integer.MAX_VALUE;
        }
        double denom = (double) energyPerUse * (double) scale;
        double raw = 25.0D * (double) charge / denom;
        if (raw >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) raw;
    }

    public static int armorDisplay(long charge, int energyPerUse, float slotAbsorption, double damageAbsorption) {
        int factor = charge >= energyPerUse ? 20 : 4;
        long rounded = Math.round((double) factor * (double) slotAbsorption * damageAbsorption);
        if (rounded <= 0L) {
            return 0;
        }
        return rounded >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) rounded;
    }

    public static int durabilityAfterDamage(int current, int delta, int max) {
        if (max <= 0) {
            return 0;
        }
        long next = (long) current + (long) delta;
        if (next <= 0L) {
            return 0;
        }
        if (next >= max) {
            return max;
        }
        return (int) next;
    }

    public static double durabilityForDisplay(int current, int max) {
        if (max <= 0) {
            return 1.0D;
        }
        double displayed = 1.0D - ((double) current / (double) max);
        if (displayed <= 0.0D) {
            return 0.0D;
        }
        return displayed >= 1.0D ? 1.0D : displayed;
    }

    public static double simpleGasMaskDamageAfterDelta(double current, double delta) {
        double safeCurrent = Double.isNaN(current) ? 0.0D : current;
        double next = Double.isNaN(delta) ? safeCurrent : safeCurrent + delta;
        if (next <= 0.0D) {
            return 0.0D;
        }
        return next >= 1.0D ? 1.0D : next;
    }

    public static double oxygenAfterDelta(double current, double delta, double max) {
        if (Double.isNaN(max) || max <= 0.0D) {
            return 0.0D;
        }
        double safeCurrent = Double.isNaN(current) ? 0.0D : current;
        double next = Double.isNaN(delta) ? safeCurrent : safeCurrent + delta;
        if (next <= 0.0D) {
            return 0.0D;
        }
        return next >= max ? max : next;
    }

    public static long potionRemovalCost(int baseCost, int amplifier) {
        if (baseCost <= 0 || amplifier < 0) {
            return 0L;
        }
        return (long) baseCost * ((long) amplifier + 1L);
    }

    public static boolean isPossibleToCharge(long charge, long maxCharge, long transferLimit, boolean chargeable) {
        if (!chargeable || maxCharge <= 0L || transferLimit <= 0L) {
            return false;
        }
        long effectiveCharge = charge < 0L ? 0L : charge;
        if (effectiveCharge >= maxCharge) {
            return false;
        }
        return (maxCharge - effectiveCharge) >= transferLimit;
    }

    public static long attemptedChargeAmount(long transferLimit) {
        if (transferLimit <= 0L) {
            return 0L;
        }
        if (transferLimit > Long.MAX_VALUE / 10L) {
            return Long.MAX_VALUE;
        }
        return transferLimit * 10L;
    }

    public static int jetpackSprintEnergy(int base, double mult) {
        if (base <= 0 || Double.isNaN(mult) || mult <= 0.0D) {
            return 0;
        }
        long rounded = Math.round((double) base * mult);
        if (rounded >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return rounded <= 0L ? 0 : (int) rounded;
    }

    public static double jetpackVerticalMotion(double motionY, double accel, double maxVerticalSpeed,
                                                 double hoverSpeed, double hoverSlowSpeed,
                                                 boolean flyKeyDown, boolean hover, boolean descendKeyDown) {
        double target;
        if (flyKeyDown) {
            if (!hover) {
                target = maxVerticalSpeed;
            } else {
                target = descendKeyDown ? hoverSlowSpeed : hoverSpeed;
            }
        } else {
            target = descendKeyDown ? -hoverSpeed : -hoverSlowSpeed;
        }
        return Math.min(motionY + accel, target);
    }

    public static int cooldownStep(int current) {
        return current > 0 ? current - 1 : 0;
    }

    public static int burnTimerAfterTick(int current, int recipeDuration) {
        if (current <= 0) {
            return recipeDuration > 0 ? recipeDuration - 1 : 0;
        }
        return current - 1;
    }

    public static boolean shouldApplyWaterVerticalBoost(boolean canUse, boolean inWater, boolean sneak, boolean jump) {
        return canUse && inWater && (sneak || jump);
    }

    public static float stepAssistHeight(boolean sneaking, float current) {
        if (!sneaking) {
            return current < MAGIC_STEP_HEIGHT ? MAGIC_STEP_HEIGHT : current;
        }
        return current == MAGIC_STEP_HEIGHT ? DEFAULT_STEP_HEIGHT : current;
    }
}
