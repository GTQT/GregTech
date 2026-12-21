package gregtech.api.block.machines;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.items.toolitem.ToolClasses;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * Pure Java 8 decision, NBT sanitization, and metadata helper for {@link BlockMachine} with zero static initialization.
 */
public final class BlockMachineHelper {

    public static final int DEFAULT_HARVEST_LEVEL = 1;
    public static final int TOOL_CLICK_FALLTHROUGH = 0;
    public static final int TOOL_CLICK_HANDLED_NO_DAMAGE = 1;
    public static final int TOOL_CLICK_HANDLED_DAMAGE = 2;

    private BlockMachineHelper() {}

    @NotNull
    public static String resolveHarvestTool(@Nullable String unlistedTool) {
        return unlistedTool == null ? ToolClasses.WRENCH : unlistedTool;
    }

    public static int resolveHarvestLevel(@Nullable Integer unlistedLevel) {
        return unlistedLevel == null ? DEFAULT_HARVEST_LEVEL : unlistedLevel;
    }

    public static boolean isOpaqueMeta(int meta) {
        return meta % 2 == 0;
    }

    public static int metaFromOpaque(boolean opaque) {
        return opaque ? 0 : 1;
    }

    public static boolean shouldRecolor(int currentPaintingColor, int targetColorValue) {
        return currentPaintingColor != targetColorValue;
    }

    @Nullable
    public static EnumFacing[] collectValidRotations(boolean hasFrontFacing,
                                                     @NotNull Predicate<EnumFacing> isValidFrontFacing) {
        if (!hasFrontFacing) {
            return null;
        }
        EnumFacing[] values = EnumFacing.VALUES;
        EnumFacing[] buffer = new EnumFacing[values.length];
        int count = 0;
        for (int i = 0; i < values.length; i++) {
            EnumFacing facing = values[i];
            if (isValidFrontFacing.test(facing)) {
                buffer[count++] = facing;
            }
        }
        return count == buffer.length ? buffer : Arrays.copyOf(buffer, count);
    }

    @Nullable
    public static String extractBlockEntityCustomName(@Nullable NBTTagCompound stackTag) {
        if (stackTag == null || stackTag.isEmpty() || !stackTag.hasKey(GregtechDataCodes.BLOCK_ENTITY_TAG)) {
            return null;
        }
        NBTTagCompound blockTag = stackTag.getCompoundTag(GregtechDataCodes.BLOCK_ENTITY_TAG);
        String customName = blockTag.getString(GregtechDataCodes.CUSTOM_NAME);
        return customName.isEmpty() ? null : customName;
    }

    @Nullable
    public static NBTTagCompound extractSanitizedMteTag(@Nullable NBTTagCompound stackTag,
                                                        @NotNull Predicate<String> isTraitKey) {
        if (stackTag == null || stackTag.isEmpty() || !stackTag.hasKey(GregtechDataCodes.BLOCK_ENTITY_TAG)) {
            return null;
        }
        NBTTagCompound blockTag = stackTag.getCompoundTag(GregtechDataCodes.BLOCK_ENTITY_TAG);
        NBTTagCompound mteTag = blockTag.getCompoundTag(GregtechDataCodes.TAG_KEY_MTE);
        List<String> removed = new ArrayList<>();
        for (String key : mteTag.getKeySet()) {
            if (isTraitKey.test(key)) {
                removed.add(key);
            }
        }
        for (int i = 0; i < removed.size(); i++) {
            mteTag.removeTag(removed.get(i));
        }
        return mteTag;
    }

    @Nullable
    public static NBTTagCompound selectInitTag(@Nullable NBTTagCompound mteTag, @Nullable NBTTagCompound stackTag) {
        return mteTag == null ? stackTag : null;
    }

    @Nullable
    public static EnumFacing resolveExtendedUpwardsFacing(@NotNull EnumFacing frontFacing,
                                                          @NotNull EnumFacing placerHorizontalFacing) {
        if (frontFacing == EnumFacing.UP) {
            return placerHorizontalFacing;
        }
        if (frontFacing == EnumFacing.DOWN) {
            return placerHorizontalFacing.getOpposite();
        }
        return null;
    }

    public static boolean matchesCachedTileEntity(@NotNull BlockPos requestedPos, @Nullable BlockPos cachedPos,
                                                  boolean worldIsWorld, @Nullable Object world,
                                                  @Nullable Object cachedWorld) {
        return requestedPos.equals(cachedPos) && (!worldIsWorld || cachedWorld == world);
    }

    public static boolean shouldAttachItemTag(@Nullable NBTTagCompound tagCompound) {
        return tagCompound != null && !tagCompound.isEmpty();
    }

    public static int resolveToolClickAction(@Nullable EnumActionResult toolResult, boolean isRemote) {
        if (toolResult == EnumActionResult.FAIL) {
            return TOOL_CLICK_HANDLED_NO_DAMAGE;
        }
        if (toolResult == EnumActionResult.SUCCESS) {
            return isRemote ? TOOL_CLICK_HANDLED_NO_DAMAGE : TOOL_CLICK_HANDLED_DAMAGE;
        }
        return TOOL_CLICK_FALLTHROUGH;
    }

    @Nullable
    public static EnumFacing invertRedstoneSide(@Nullable EnumFacing side) {
        return side == null ? null : side.getOpposite();
    }

    public static boolean canEntityDestroyMachine(boolean isWitherEntity, boolean witherProof) {
        return !(isWitherEntity && witherProof);
    }
}
