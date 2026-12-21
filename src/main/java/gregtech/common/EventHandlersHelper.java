package gregtech.common;

import net.minecraft.entity.ai.attributes.AttributeModifier;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Pure Java 8 decision and calculation helper for {@link EventHandlers} with zero static initialization.
 */
public final class EventHandlersHelper {

    public static final float NANO_SABER_ZOMBIE_CHANCE = 0.03f;
    public static final float PICKAXE_SPEED_FACTOR = 0.75f;
    public static final float FALL_DAMAGE_THRESHOLD = 3.2f;
    public static final float FALL_DAMAGE_OFFSET = 1.2f;
    public static final float DEFAULT_STEP_HEIGHT = 0.6f;
    public static final int CREOSOTE_BUCKET_BURN_TIME = 6400;

    public static final int WALK_ACTION_NONE = 0;
    public static final int WALK_ACTION_REMOVE = 1;
    public static final int WALK_ACTION_APPLY = 2;
    public static final int WALK_ACTION_REPLACE = 3;

    private EventHandlersHelper() {}

    public static boolean shouldCancelEndermanTeleport(boolean isEnderman, boolean hasWeakness) {
        return isEnderman && hasWeakness;
    }

    public static boolean canSpawnZombieWithNanoSaber(boolean isHardDifficulty, boolean isZombie,
                                                      boolean configEnabled) {
        return isHardDifficulty && isZombie && configEnabled;
    }

    public static boolean passesNanoSaberSpawnRoll(float rngRoll) {
        return rngRoll <= NANO_SABER_ZOMBIE_CHANCE;
    }

    public static boolean shouldRollFlintAndSteel(boolean isRemote, boolean isCreative) {
        return !isRemote && !isCreative;
    }

    public static boolean flintAndSteelFailed(int rngRoll, int flintChance) {
        return rngRoll >= flintChance;
    }

    public static boolean shouldDenyHarvestForGTToolsOnly(boolean requireGTTools) {
        return requireGTTools;
    }

    public static boolean isHarvestLevelInsufficient(int blockHarvestLevel, int itemHarvestLevel) {
        return blockHarvestLevel > itemHarvestLevel;
    }

    public static float adjustBreakSpeed(float currentSpeed, boolean hasToolTag, boolean hasHeldItem,
                                         boolean canMineWithPick, boolean isPickaxe) {
        if (hasToolTag && hasHeldItem && canMineWithPick && isPickaxe) {
            return currentSpeed * PICKAXE_SPEED_FACTOR;
        }
        return currentSpeed;
    }

    public static int calculateFallArmorDamage(float fallDistance) {
        if (Float.isNaN(fallDistance) || fallDistance < FALL_DAMAGE_THRESHOLD) {
            return -1;
        }
        return (int) (fallDistance - FALL_DAMAGE_OFFSET);
    }

    public static boolean shouldIgnoreEquipmentChange(boolean fromEmpty, boolean isMainHand, boolean isOffHand) {
        return fromEmpty || isMainHand || isOffHand;
    }

    public static boolean isArmorTypeChanged(boolean fromEmpty, boolean toEmpty,
                                             boolean sameItem, int fromMeta, int toMeta) {
        if (fromEmpty != toEmpty) {
            return true;
        }
        if (fromEmpty) {
            return false;
        }
        return !sameItem || fromMeta != toMeta;
    }

    public static double effectiveWalkingSpeedBonus(boolean onGround, boolean inWater,
                                                    boolean sneaking, double blockBonus) {
        return (!onGround || inWater || sneaking) ? 0.0D : blockBonus;
    }

    public static int resolveWalkingSpeedAction(boolean hasModifier, double currentModifierAmount,
                                                double targetBonus) {
        if (hasModifier) {
            if (targetBonus == currentModifierAmount) {
                return WALK_ACTION_NONE;
            }
            return targetBonus == 0.0D ? WALK_ACTION_REMOVE : WALK_ACTION_REPLACE;
        }
        return targetBonus == 0.0D ? WALK_ACTION_NONE : WALK_ACTION_APPLY;
    }

    public static double computeAttributeValueWithoutModifier(double baseValue,
                                                              @NotNull Iterable<AttributeModifier> op0,
                                                              @NotNull Iterable<AttributeModifier> op1,
                                                              @NotNull Iterable<AttributeModifier> op2,
                                                              @Nullable UUID excludedId) {
        double base = baseValue;
        for (AttributeModifier m : op0) {
            base += m.getAmount();
        }
        double applied = base;
        for (AttributeModifier m : op1) {
            applied += base * m.getAmount();
        }
        for (AttributeModifier m : op2) {
            if (excludedId != null && excludedId.equals(m.getID())) {
                continue;
            }
            applied *= 1.0D + m.getAmount();
        }
        return applied;
    }

    public static float computeAdjustedFov(boolean isFlying, double currentSpeed, double speedWithoutBonus,
                                           float walkSpeed, float currentFov) {
        if (walkSpeed == 0.0f || Float.isNaN(walkSpeed) || Float.isInfinite(walkSpeed)) {
            return Float.NaN;
        }
        float flightScale = isFlying ? 1.1f : 1.0f;
        float originalFov = (float) (flightScale * ((currentSpeed / walkSpeed + 1.0D) / 2.0D));
        if (originalFov == 0.0f || Float.isNaN(originalFov) || Float.isInfinite(originalFov)) {
            return Float.NaN;
        }
        float newFov = (float) (flightScale * ((speedWithoutBonus / walkSpeed + 1.0D) / 2.0D));
        float adjusted = newFov / originalFov * currentFov;
        if (Float.isNaN(adjusted) || Float.isInfinite(adjusted)) {
            return Float.NaN;
        }
        return adjusted;
    }

    public static boolean isSingularityEntityClass(@Nullable String className) {
        return "appeng.entity.EntitySingularity".equals(className);
    }

    public static boolean shouldRemoveExplosionEntity(boolean dropsAllBlocks, boolean isEntityItem,
                                                      @Nullable String entityClassName) {
        return dropsAllBlocks && isEntityItem && !isSingularityEntityClass(entityClassName);
    }
}
