package gregtech.common.blocks;

import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

/**
 * Pure Java 8 bitmask, lighting, redstone-transition, and tooltip helper for {@link BlockLamp}
 * and {@link BlockLampBorderless} with zero static initialization.
 */
public final class BlockLampHelper {

    public static final int BLOOM_FLAG = 1;
    public static final int LIGHT_FLAG = 2;
    public static final int INVERTED_FLAG = 4;
    public static final int POWERED_FLAG = 8;
    public static final int ITEM_FLAGS = INVERTED_FLAG | LIGHT_FLAG | BLOOM_FLAG;
    public static final int ITEM_METADATA_STATES = 8;

    public static final int LIGHT_LEVEL_ACTIVE = 15;
    public static final int LIGHT_LEVEL_INACTIVE = 0;

    public static final int FLAG_CLIENT_UPDATE = 2;
    public static final int FLAG_LIGHT_RECHECK = 8;
    public static final int UNPOWER_DELAY_TICKS = 4;

    public static final int ACTION_NONE = 0;
    public static final int ACTION_SET_POWERED = 1;
    public static final int ACTION_SET_UNPOWERED = 2;
    public static final int ACTION_SCHEDULE_UNPOWER = 3;

    public static final String TOOLTIP_INVERTED = "tile.gregtech_lamp.tooltip.inverted";
    public static final String TOOLTIP_NO_BLOOM = "tile.gregtech_lamp.tooltip.no_bloom";
    public static final String TOOLTIP_NO_LIGHT = "tile.gregtech_lamp.tooltip.no_light";

    private BlockLampHelper() {}

    public static boolean isBloomEnabled(int meta) {
        return (meta & BLOOM_FLAG) == 0;
    }

    public static boolean isLightEnabled(int meta) {
        return (meta & LIGHT_FLAG) == 0;
    }

    public static boolean isInverted(int meta) {
        return (meta & INVERTED_FLAG) != 0;
    }

    public static boolean isPowered(int meta) {
        return (meta & POWERED_FLAG) != 0;
    }

    public static int encodeMeta(boolean bloom, boolean light, boolean inverted, boolean powered) {
        int meta = 0;
        if (!bloom) meta |= BLOOM_FLAG;
        if (!light) meta |= LIGHT_FLAG;
        if (inverted) meta |= INVERTED_FLAG;
        if (powered) meta |= POWERED_FLAG;
        return meta;
    }

    public static int damageDropped(int stateMeta) {
        return stateMeta & ITEM_FLAGS;
    }

    public static boolean isLightActive(boolean inverted, boolean powered) {
        return inverted == powered;
    }

    public static int getLightValue(boolean lightEnabled, boolean inverted, boolean powered) {
        return lightEnabled && isLightActive(inverted, powered) ? LIGHT_LEVEL_ACTIVE : LIGHT_LEVEL_INACTIVE;
    }

    public static int getSetBlockStateFlags(boolean lightEnabled) {
        return lightEnabled ? (FLAG_CLIENT_UPDATE | FLAG_LIGHT_RECHECK) : FLAG_CLIENT_UPDATE;
    }

    public static int resolveBlockAddedAction(boolean currentPowered, boolean worldPowered) {
        if (currentPowered == worldPowered) {
            return ACTION_NONE;
        }
        return worldPowered ? ACTION_SET_POWERED : ACTION_SET_UNPOWERED;
    }

    public static int resolveNeighborChangedAction(boolean currentPowered, boolean worldPowered) {
        if (currentPowered) {
            return worldPowered ? ACTION_NONE : ACTION_SCHEDULE_UNPOWER;
        }
        return worldPowered ? ACTION_SET_POWERED : ACTION_NONE;
    }

    public static int resolveUpdateTickAction(boolean currentPowered, boolean worldPowered) {
        return currentPowered && !worldPowered ? ACTION_SET_UNPOWERED : ACTION_NONE;
    }

    public static boolean isBloomRenderActive(boolean bloomEnabled, boolean inverted, boolean powered) {
        return isLightActive(inverted, powered) && bloomEnabled;
    }

    public static void appendTooltipKeys(boolean inverted, boolean bloomEnabled, boolean lightEnabled,
                                         @NotNull Consumer<String> keySink) {
        if (inverted) {
            keySink.accept(TOOLTIP_INVERTED);
        }
        if (!bloomEnabled) {
            keySink.accept(TOOLTIP_NO_BLOOM);
        }
        if (!lightEnabled) {
            keySink.accept(TOOLTIP_NO_LIGHT);
        }
    }
}
