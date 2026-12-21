package gregtech.common.blocks.wood;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockSlab;
import net.minecraft.util.EnumFacing;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure Java 8 metadata, growth-rule, and door-geometry helper for wood block classes
 * ({@link BlockGregWoodSlab}, {@link BlockRubberLeaves}, {@link BlockRubberSapling},
 * {@link BlockRubberDoor}, {@link BlockWoodenDoor}) with zero static initialization.
 */
public final class WoodBlockHelper {

    public static final int SLAB_VARIANT_MASK = 1;
    public static final int SLAB_TOP_HALF_BIT = 8;

    public static final int LEAVES_NON_DECAYABLE_BIT = 1;
    public static final int LEAVES_CHECK_DECAY_BIT = 2;

    public static final int SAPLING_STAGE_BIT = 8;
    public static final int SAPLING_STAGE_SHIFT = 3;
    public static final int SAPLING_MIN_GROWTH_LIGHT = 9;
    public static final int SAPLING_GROWTH_CHANCE_BOUND = 30;

    private WoodBlockHelper() {}

    @NotNull
    public static BlockGregPlanks.BlockType slabBlockTypeFromMeta(int meta) {
        return (meta & SLAB_VARIANT_MASK) != 0 ? BlockGregPlanks.BlockType.TREATED_PLANK :
                BlockGregPlanks.BlockType.RUBBER_PLANK;
    }

    @NotNull
    public static BlockSlab.EnumBlockHalf slabHalfFromMeta(int meta) {
        return (meta & SLAB_TOP_HALF_BIT) == 0 ? BlockSlab.EnumBlockHalf.BOTTOM : BlockSlab.EnumBlockHalf.TOP;
    }

    public static int encodeHalfSlabMeta(@NotNull BlockGregPlanks.BlockType type,
                                         @NotNull BlockSlab.EnumBlockHalf half) {
        int meta = type.ordinal();
        if (half == BlockSlab.EnumBlockHalf.TOP) {
            meta |= SLAB_TOP_HALF_BIT;
        }
        return meta;
    }

    public static int encodeDoubleSlabMeta(@NotNull BlockGregPlanks.BlockType type) {
        return type.ordinal();
    }

    @NotNull
    public static String slabTranslationKey(@NotNull String baseKey, int meta) {
        return baseKey + "." + slabBlockTypeFromMeta(meta).getName();
    }

    public static boolean isLeavesDecayable(int meta) {
        return (meta & LEAVES_NON_DECAYABLE_BIT) == 0;
    }

    public static boolean isLeavesCheckDecay(int meta) {
        return (meta & LEAVES_CHECK_DECAY_BIT) != 0;
    }

    public static int encodeLeavesMeta(boolean decayable, boolean checkDecay) {
        int meta = 0;
        if (!decayable) {
            meta |= LEAVES_NON_DECAYABLE_BIT;
        }
        if (checkDecay) {
            meta |= LEAVES_CHECK_DECAY_BIT;
        }
        return meta;
    }

    public static int saplingStageFromMeta(int meta) {
        return (meta & SAPLING_STAGE_BIT) >> SAPLING_STAGE_SHIFT;
    }

    public static int encodeSaplingMeta(int stage) {
        return stage << SAPLING_STAGE_SHIFT;
    }

    public static boolean hasEnoughLightForSaplingGrowth(int lightLevel) {
        return lightLevel >= SAPLING_MIN_GROWTH_LIGHT;
    }

    public static boolean passesSaplingGrowthRoll(int roll) {
        return roll == 0;
    }

    public static boolean shouldAdvanceSaplingStageOnly(int currentStage) {
        return currentStage == 0;
    }

    @NotNull
    public static EnumFacing resolveDoorBoundingBoxFacing(@Nullable EnumFacing facing, boolean isOpen,
                                                          boolean isRightHinge) {
        if (facing == EnumFacing.SOUTH) {
            return !isOpen ? EnumFacing.SOUTH : (isRightHinge ? EnumFacing.EAST : EnumFacing.WEST);
        }
        if (facing == EnumFacing.WEST) {
            return !isOpen ? EnumFacing.WEST : (isRightHinge ? EnumFacing.SOUTH : EnumFacing.NORTH);
        }
        if (facing == EnumFacing.NORTH) {
            return !isOpen ? EnumFacing.NORTH : (isRightHinge ? EnumFacing.WEST : EnumFacing.EAST);
        }
        return !isOpen ? EnumFacing.EAST : (isRightHinge ? EnumFacing.NORTH : EnumFacing.SOUTH);
    }

    public static boolean shouldDropDoorItem(@Nullable BlockDoor.EnumDoorHalf half) {
        return half == BlockDoor.EnumDoorHalf.LOWER;
    }
}
