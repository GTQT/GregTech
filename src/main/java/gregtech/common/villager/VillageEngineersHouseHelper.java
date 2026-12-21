package gregtech.common.villager;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;

/**
 * Pure Java 8 structure bounds, vertical offset, item-frame, crate, and weight helper for
 * {@link VillageEngineersHouse}.
 */
final class VillageEngineersHouseHelper {

    static final int HOUSE_WIDTH = 11;
    static final int HOUSE_HEIGHT = 10;
    static final int HOUSE_DEPTH = 9;
    static final int PIECE_WEIGHT = 15;
    static final int CLEAR_MAX_X = 10;
    static final int CLEAR_MAX_Z = 9;
    static final double ITEM_FRAME_AABB_MARGIN = 0.125D;

    static final int CRATE_1_X = 6;
    static final int CRATE_1_Y = 0;
    static final int CRATE_1_Z = 1;
    static final int CRATE_2_X = 8;
    static final int CRATE_2_Y = 0;
    static final int CRATE_2_Z = 2;
    static final int CRATE_3_X = 5;
    static final int CRATE_3_Y = 1;
    static final int CRATE_3_Z = 7;

    static final int ITEM_FRAME_X = 4;
    static final int ITEM_FRAME_Y = 3;
    static final int ITEM_FRAME_Z = 2;

    static final int VILLAGER_SPAWN_X = 4;
    static final int VILLAGER_SPAWN_Y = 1;
    static final int VILLAGER_SPAWN_Z = 2;
    static final int VILLAGER_COUNT = 1;

    private VillageEngineersHouseHelper() {}

    static boolean shouldAbortOnGroundLevel(int groundLevel) {
        return groundLevel < 0;
    }

    static int computeVerticalOffset(int groundLevel, int boxMaxY) {
        return groundLevel - boxMaxY + HOUSE_HEIGHT - 1;
    }

    static boolean shouldPlaceCrate(boolean insideBox, boolean alreadyDefaultChest) {
        return insideBox && !alreadyDefaultChest;
    }

    static @Nullable EnumFacing resolveItemFrameFacing(@Nullable EnumFacing coordBaseMode) {
        return coordBaseMode == null ? null : coordBaseMode.getOpposite();
    }

    static @NotNull AxisAlignedBB createItemFrameCheckBox(int x, int y, int z) {
        return new AxisAlignedBB(
                x - ITEM_FRAME_AABB_MARGIN, y, z - ITEM_FRAME_AABB_MARGIN,
                x + 1.0D + ITEM_FRAME_AABB_MARGIN, y + 1.0D, z + 1.0D + ITEM_FRAME_AABB_MARGIN);
    }

    static boolean shouldSpawnItemFrame(boolean onValidSurface, boolean noExistingHanging, boolean isRemote) {
        return onValidSurface && noExistingHanging && !isRemote;
    }

    static @NotNull StructureBoundingBox createComponentBoundingBox(int x, int y, int z, @NotNull EnumFacing facing) {
        return StructureBoundingBox.getComponentToAddBoundingBox(x, y, z, 0, 0, 0,
                HOUSE_WIDTH, HOUSE_HEIGHT, HOUSE_DEPTH, facing);
    }

    static boolean canBuildComponent(boolean canVillageGoDeeper, boolean hasIntersection) {
        return canVillageGoDeeper && !hasIntersection;
    }

    static int rollPieceLimit(@NotNull Random random, int villageSize) {
        int max = villageSize == Integer.MAX_VALUE ? Integer.MAX_VALUE : villageSize + 1;
        return MathHelper.getInt(random, villageSize, max);
    }
}
