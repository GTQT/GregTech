package gregtech.common.blocks.wood;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;

/**
 * Pure Java 8 placement, detachment, harvest, durability, sync, and NBT helper for
 * {@link BlockTreeTap} and {@link TileEntityTreeTap} with zero static initialization.
 */
public final class TreeTapHelper {

    public static final long HARVEST_INTERVAL_TICKS = 100L;
    public static final int MIN_RESIN_DROP = 1;
    public static final int RESIN_BONUS_BOUND = 2;

    public static final String NBT_DURABILITY = "Durability";
    public static final String NBT_ITEM_STACK = "ItemStack";

    private TreeTapHelper() {}

    @NotNull
    public static EnumFacing attachedFacingFromMeta(int meta) {
        return EnumFacing.byIndex(meta);
    }

    public static int metaFromAttachedFacing(@NotNull EnumFacing facing) {
        return facing.getIndex();
    }

    @NotNull
    public static EnumFacing attachedFacingForPlacement(@NotNull EnumFacing clickedSide) {
        return clickedSide.getOpposite();
    }

    @NotNull
    public static BlockPos attachedBlockPos(@NotNull BlockPos tapPos, @NotNull EnumFacing attachedFacing) {
        return tapPos.offset(attachedFacing);
    }

    public static boolean shouldCheckDetachment(@NotNull BlockPos tapPos, @NotNull EnumFacing attachedFacing,
                                                @NotNull BlockPos changedPos) {
        return tapPos.offset(attachedFacing).equals(changedPos);
    }

    public static int computeInitialDurability(int maxDamage, int itemDamage) {
        return Math.max(0, maxDamage - itemDamage);
    }

    public static int computeRestoredItemDamage(int maxDamage, int remainingDurability) {
        return Math.max(0, maxDamage - remainingDurability);
    }

    public static boolean shouldDropTapOnBreak(int durability, boolean hasItemStack, boolean stackEmpty) {
        return durability > 0 && hasItemStack && !stackEmpty;
    }

    public static boolean shouldTick(boolean worldPresent, boolean isRemote) {
        return worldPresent && !isRemote;
    }

    public static boolean shouldAttemptAutoHarvest(long offsetTimer) {
        return offsetTimer % HARVEST_INTERVAL_TICKS == 0L;
    }

    public static int computeResinDropCount(int bonusRoll) {
        return MIN_RESIN_DROP + bonusRoll;
    }

    public static int decrementDurability(int durability) {
        return durability - 1;
    }

    public static boolean shouldBreakAfterHarvest(int remainingDurability) {
        return remainingDurability <= 0;
    }

    public static void writeSyncDurability(@NotNull PacketBuffer buf, int durability) {
        buf.writeVarInt(durability);
    }

    public static int readSyncDurability(@NotNull PacketBuffer buf) {
        return buf.readVarInt();
    }

    public static void writeDurabilityToNbt(@NotNull NBTTagCompound compound, int durability) {
        compound.setInteger(NBT_DURABILITY, durability);
    }

    public static int readDurabilityFromNbt(@NotNull NBTTagCompound compound) {
        return compound.getInteger(NBT_DURABILITY);
    }

    public static boolean hasItemStackTag(@NotNull NBTTagCompound compound) {
        return compound.hasKey(NBT_ITEM_STACK, Constants.NBT.TAG_COMPOUND);
    }
}
