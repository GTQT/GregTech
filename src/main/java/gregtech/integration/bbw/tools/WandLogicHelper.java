package gregtech.integration.bbw.tools;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import portablejim.bbw.basics.EnumFluidLock;
import portablejim.bbw.basics.EnumLock;
import portablejim.bbw.basics.Point3d;

import java.util.List;

final class WandLogicHelper {

    static final int UNBREAKABLE_BLOCK_LIMIT = 512;
    static final int FALLBACK_BLOCK_LIMIT = 64;

    private WandLogicHelper() {}

    static int calcBlockPlaceLimit(boolean unbreakable, int toolDurability) {
        if (unbreakable) {
            return UNBREAKABLE_BLOCK_LIMIT;
        }
        if (toolDurability <= 0) {
            return FALLBACK_BLOCK_LIMIT;
        }
        return Math.max(1, (toolDurability / 16) + 1);
    }

    static int calcMaxBlocks(boolean unbreakable, int remainingDurability, int blockLimit) {
        int safeLimit = Math.max(0, blockLimit);
        if (unbreakable) {
            return safeLimit;
        }
        return Math.max(0, Math.min(remainingDurability, safeLimit));
    }

    static int calcToolDamage(int remainingDurability, int placedCount) {
        if (placedCount <= 0) {
            return 0;
        }
        if (remainingDurability - placedCount <= 0) {
            return Math.max(1, remainingDurability + 1);
        }
        return placedCount;
    }

    static int @NotNull [] encodePlacedBlocks(@NotNull List<Point3d> placedBlocks) {
        int[] encoded = new int[placedBlocks.size() * 3];
        for (int i = 0; i < placedBlocks.size(); i++) {
            Point3d point = placedBlocks.get(i);
            encoded[i * 3] = point.x;
            encoded[i * 3 + 1] = point.y;
            encoded[i * 3 + 2] = point.z;
        }
        return encoded;
    }

    @NotNull
    static NBTTagCompound buildUndoTag(@Nullable NBTTagCompound existingItemNbt, int @NotNull [] placedIntArray,
                                       @NotNull String lastBlock, @NotNull String lastItemBlock,
                                       int lastBlockMeta, int lastPerBlock) {
        NBTTagCompound bbwCompound = existingItemNbt != null &&
                existingItemNbt.hasKey("bbw", Constants.NBT.TAG_COMPOUND) ?
                        existingItemNbt.getCompoundTag("bbw") : new NBTTagCompound();
        if (!bbwCompound.hasKey("mask", Constants.NBT.TAG_SHORT)) {
            bbwCompound.setShort("mask", (short) EnumLock.HORIZONTAL.mask);
        }
        if (!bbwCompound.hasKey("fluidmask", Constants.NBT.TAG_SHORT)) {
            bbwCompound.setShort("fluidmask", (short) EnumFluidLock.STOPAT.mask);
        }
        bbwCompound.setIntArray("lastPlaced", placedIntArray);
        bbwCompound.setString("lastBlock", lastBlock);
        bbwCompound.setString("lastItemBlock", lastItemBlock);
        bbwCompound.setInteger("lastBlockMeta", lastBlockMeta);
        bbwCompound.setInteger("lastPerBlock", lastPerBlock);
        return bbwCompound;
    }

    @Nullable
    static String getModeTooltipKey(@Nullable EnumLock mode) {
        if (mode == EnumLock.NORTHSOUTH) return "bbw.hover.mode.northsouth";
        if (mode == EnumLock.VERTICAL) return "bbw.hover.mode.vertical";
        if (mode == EnumLock.VERTICALEASTWEST) return "bbw.hover.mode.verticaleastwest";
        if (mode == EnumLock.EASTWEST) return "bbw.hover.mode.eastwest";
        if (mode == EnumLock.HORIZONTAL) return "bbw.hover.mode.horizontal";
        if (mode == EnumLock.VERTICALNORTHSOUTH) return "bbw.hover.mode.verticalnorthsouth";
        if (mode == EnumLock.NOLOCK) return "bbw.hover.mode.nolock";
        return null;
    }

    @Nullable
    static String getFluidModeTooltipKey(@Nullable EnumFluidLock fluidMode) {
        if (fluidMode == EnumFluidLock.STOPAT) return "bbw.hover.fluidmode.stopat";
        if (fluidMode == EnumFluidLock.IGNORE) return "bbw.hover.fluidmode.ignore";
        return null;
    }
}
