package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.api.util.RelativeDirection;
import gregtech.common.ConfigHolder;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;

import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Set;

/**
 * Pure coordinate, rotation, GT MetaTileEntity NBT, energy, bounds, and targeting helpers for the multiblock mover.
 */
public final class MoverTransform {

    private MoverTransform() {}

    public enum RotationStep {
        NONE(0, Rotation.NONE),
        CLOCKWISE_90(1, Rotation.CLOCKWISE_90),
        CLOCKWISE_180(2, Rotation.CLOCKWISE_180),
        COUNTERCLOCKWISE_90(3, Rotation.COUNTERCLOCKWISE_90);

        private static final RotationStep[] VALUES = values();
        private final int quarterTurns;
        private final Rotation minecraftRotation;

        RotationStep(int quarterTurns, Rotation minecraftRotation) {
            this.quarterTurns = quarterTurns;
            this.minecraftRotation = minecraftRotation;
        }

        public int getQuarterTurns() {
            return quarterTurns;
        }

        public int getDegrees() {
            return quarterTurns * 90;
        }

        @NotNull
        public Rotation getMinecraftRotation() {
            return minecraftRotation;
        }

        @NotNull
        public RotationStep inverse() {
            return VALUES[(4 - quarterTurns) & 3];
        }

        /** Minimum number of 90-degree turns to reach this orientation (0, 1, 2, or 1). */
        public int getChargedQuarterTurns() {
            return Math.min(quarterTurns, 4 - quarterTurns);
        }

        @NotNull
        public RotationStep step(int direction) {
            return VALUES[Math.floorMod(quarterTurns + (direction < 0 ? -1 : 1), 4)];
        }

        @NotNull
        public BlockPos rotateOffset(@NotNull BlockPos pos) {
            return MoverTransform.rotateOffset(pos, minecraftRotation);
        }

        @NotNull
        public BlockPos inverseOffset(@NotNull BlockPos pos) {
            return inverse().rotateOffset(pos);
        }

        @NotNull
        public static RotationStep byQuarterTurns(int quarterTurns) {
            return VALUES[Math.floorMod(quarterTurns, 4)];
        }
    }

    @NotNull
    public static BlockPos rotateOffset(@NotNull BlockPos pos, @NotNull Rotation rotation) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        switch (rotation) {
            case CLOCKWISE_90:
                return new BlockPos(-z, y, x);
            case CLOCKWISE_180:
                return new BlockPos(-x, y, -z);
            case COUNTERCLOCKWISE_90:
                return new BlockPos(z, y, -x);
            default:
                return pos.toImmutable();
        }
    }

    @NotNull
    public static BlockPos resolveTarget(@NotNull Entity player, @Nullable RayTraceResult hit, float partialTicks) {
        if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK
                && hit.getBlockPos() != null && hit.sideHit != null) {
            return hit.getBlockPos().offset(hit.sideHit);
        }
        Vec3d eyes = player.getPositionEyes(partialTicks);
        Vec3d look = player.getLook(partialTicks);
        double distance = Math.max(1, ConfigHolder.multiblockMover.airTargetDistance);
        return new BlockPos(eyes.add(look.scale(distance)));
    }

    public static long calculateEnergyCost(int blockCount, int tileEntityCount, @NotNull RotationStep rotation) {
        return calculateEnergyCost(blockCount, tileEntityCount, rotation,
                ConfigHolder.multiblockMover.baseEnergyCost,
                ConfigHolder.multiblockMover.energyPerBlock,
                ConfigHolder.multiblockMover.energyPerTileEntity,
                ConfigHolder.multiblockMover.rotationEnergyPerQuarterTurn);
    }

    public static long calculateEnergyCost(int blockCount, int tileEntityCount, @NotNull RotationStep rotation,
                                           int baseCost, int perBlock, int perTile, int perQuarterTurn) {
        long base = Math.max(0, baseCost);
        long blocks = saturatingMul(Math.max(0, perBlock), Math.max(0, blockCount));
        long tiles = saturatingMul(Math.max(0, perTile), Math.max(0, tileEntityCount));
        long turns = saturatingMul(Math.max(0, perQuarterTurn), rotation.getChargedQuarterTurns());
        return saturatingAdd(saturatingAdd(base, blocks), saturatingAdd(tiles, turns));
    }

    private static long saturatingAdd(long a, long b) {
        return a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b;
    }

    private static long saturatingMul(long a, long b) {
        if (a == 0L || b == 0L) {
            return 0L;
        }
        return a > Long.MAX_VALUE / b ? Long.MAX_VALUE : a * b;
    }

    public static void validateSpan(@NotNull Collection<BlockPos> positions, int maxAxisLength, int maxBlocks)
            throws MoverFailure {
        if (positions.isEmpty()) {
            throw new MoverFailure("gregtech.multiblock_mover.error.empty_pattern");
        }
        if (positions.size() > maxBlocks) {
            throw new MoverFailure("gregtech.multiblock_mover.error.too_large");
        }
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : positions) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        long spanX = (long) maxX - (long) minX + 1L;
        long spanY = (long) maxY - (long) minY + 1L;
        long spanZ = (long) maxZ - (long) minZ + 1L;
        if (spanX > maxAxisLength || spanY > maxAxisLength || spanZ > maxAxisLength) {
            throw new MoverFailure("gregtech.multiblock_mover.error.too_large");
        }
    }

    public static boolean isWithinWorldHeight(int y, int worldHeight) {
        return isWithinWorldHeight(y, 0, worldHeight);
    }

    public static boolean isWithinWorldHeight(int y, int minY, int maxYExclusive) {
        return y >= minY && y < maxYExclusive;
    }

    public static boolean isFluidSensitivePosition(@NotNull BlockPos pos, @NotNull Set<BlockPos> protectedFluids) {
        if (protectedFluids.contains(pos)) {
            return true;
        }
        for (EnumFacing side : EnumFacing.VALUES) {
            if (protectedFluids.contains(pos.offset(side))) {
                return true;
            }
        }
        return false;
    }

    /** Translates a GT MetaTileEntityHolder NBT tag and any stored FormedMetadata.PieceCenters by destination - source. */
    public static void relocateMteNbt(@NotNull NBTTagCompound holderTag,
                                      @NotNull BlockPos source, @NotNull BlockPos destination) {
        holderTag.setInteger("x", destination.getX());
        holderTag.setInteger("y", destination.getY());
        holderTag.setInteger("z", destination.getZ());
        if (!holderTag.hasKey("MetaTileEntity", Constants.NBT.TAG_COMPOUND)) {
            return;
        }
        NBTTagCompound meta = holderTag.getCompoundTag("MetaTileEntity");
        if (!meta.hasKey("FormedMetadata", Constants.NBT.TAG_COMPOUND)) {
            return;
        }
        BlockPos offset = destination.subtract(source);
        NBTTagCompound centers = meta.getCompoundTag("FormedMetadata").getCompoundTag("PieceCenters");
        for (String key : centers.getKeySet()) {
            BlockPos center = BlockPos.fromLong(centers.getLong(key));
            centers.setLong(key, center.add(offset).toLong());
        }
    }

    /** Rotates directional GT MetaTileEntity NBT fields in place (front, upwards, covers, and formed piece centers). */
    public static void rotateMteNbt(@NotNull NBTTagCompound holderTag, @NotNull Rotation rotation) {
        if (rotation == Rotation.NONE || !holderTag.hasKey("MetaTileEntity", Constants.NBT.TAG_COMPOUND)) {
            return;
        }
        NBTTagCompound meta = holderTag.getCompoundTag("MetaTileEntity");
        EnumFacing oldFront = null;
        EnumFacing newFront = null;
        if (meta.hasKey("FrontFacing", Constants.NBT.TAG_INT)) {
            oldFront = EnumFacing.byIndex(meta.getInteger("FrontFacing"));
            newFront = rotation.rotate(oldFront);
            meta.setInteger("FrontFacing", newFront.getIndex());
        }
        if (oldFront != null && meta.hasKey("UpwardsFacing", Constants.NBT.TAG_ANY_NUMERIC)) {
            EnumFacing oldUpwards = EnumFacing.byIndex(meta.getInteger("UpwardsFacing"));
            EnumFacing newUpwards = oldFront.getAxis() == EnumFacing.Axis.Y
                    ? rotation.rotate(oldUpwards)
                    : RelativeDirection.simulateAxisRotation(newFront, oldFront, oldUpwards);
            meta.setByte("UpwardsFacing", (byte) newUpwards.getIndex());
        }
        rotateFormedPieceCenters(holderTag, meta, rotation);
        NBTTagList covers = meta.getTagList("Covers", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < covers.tagCount(); i++) {
            NBTTagCompound cover = covers.getCompoundTagAt(i);
            if (!cover.hasKey("Side", Constants.NBT.TAG_BYTE)) continue;
            EnumFacing side = EnumFacing.byIndex(cover.getByte("Side"));
            cover.setByte("Side", (byte) rotation.rotate(side).getIndex());
        }
    }

    private static void rotateFormedPieceCenters(@NotNull NBTTagCompound holderTag,
                                                 @NotNull NBTTagCompound meta,
                                                 @NotNull Rotation rotation) {
        if (!holderTag.hasKey("x", Constants.NBT.TAG_ANY_NUMERIC)
                || !holderTag.hasKey("y", Constants.NBT.TAG_ANY_NUMERIC)
                || !holderTag.hasKey("z", Constants.NBT.TAG_ANY_NUMERIC)
                || !meta.hasKey("FormedMetadata", Constants.NBT.TAG_COMPOUND)) {
            return;
        }
        BlockPos origin = new BlockPos(holderTag.getInteger("x"), holderTag.getInteger("y"), holderTag.getInteger("z"));
        NBTTagCompound centers = meta.getCompoundTag("FormedMetadata").getCompoundTag("PieceCenters");
        for (String key : centers.getKeySet()) {
            BlockPos relative = BlockPos.fromLong(centers.getLong(key)).subtract(origin);
            centers.setLong(key, rotateOffset(relative, rotation).add(origin).toLong());
        }
    }

    @NotNull
    public static NBTTagCompound rotateAndVerifyMteNbt(@NotNull NBTTagCompound originalNbt,
                                                       @NotNull RotationStep step) throws MoverFailure {
        if (step == RotationStep.NONE) {
            return originalNbt.copy();
        }
        NBTTagCompound rotated = originalNbt.copy();
        rotateMteNbt(rotated, step.getMinecraftRotation());
        NBTTagCompound roundTrip = rotated.copy();
        rotateMteNbt(roundTrip, step.inverse().getMinecraftRotation());
        if (!originalNbt.equals(roundTrip)) {
            throw new MoverFailure("gregtech.multiblock_mover.error.rotation_unsafe_state");
        }
        return rotated;
    }

    @NotNull
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static IBlockState rotateAndVerifyState(@NotNull IBlockState original,
                                                   @NotNull RotationStep step) throws MoverFailure {
        if (step == RotationStep.NONE) {
            return original;
        }
        Rotation mcRotation = step.getMinecraftRotation();
        IBlockState rotated = original.getBlock().withRotation(original, mcRotation);
        if (rotated == null || rotated.getBlock() != original.getBlock()) {
            throw new MoverFailure("gregtech.multiblock_mover.error.rotation_unsafe_state");
        }
        for (IProperty property : original.getPropertyKeys()) {
            if (!(property instanceof PropertyDirection)) continue;
            EnumFacing before = (EnumFacing) original.getValue(property);
            EnumFacing after = (EnumFacing) rotated.getValue(property);
            if (after != mcRotation.rotate(before)) {
                throw new MoverFailure("gregtech.multiblock_mover.error.rotation_unsafe_state");
            }
        }
        IBlockState restored = rotated.getBlock().withRotation(rotated, step.inverse().getMinecraftRotation());
        if (!original.equals(restored)) {
            throw new MoverFailure("gregtech.multiblock_mover.error.rotation_unsafe_state");
        }
        return rotated;
    }
}
