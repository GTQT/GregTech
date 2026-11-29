package gregtech.common.items.behaviors.multiblock.mover;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.MultiblockDismantler;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.util.GTLog;
import gregtech.common.ConfigHolder;
import gregtech.common.items.behaviors.multiblock.mover.MoverSessionManager.MoverFailure;
import gregtech.common.items.behaviors.multiblock.mover.MoverTransform.RotationStep;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.Constants;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable capture of a formed, inactive GT multiblock structure plus preview projection and rotation.
 */
public final class MultiblockSnapshot {

    private static final Comparator<BlockEntry> POSITION_ORDER =
            Comparator.comparingInt((BlockEntry block) -> block.relativePos.getY())
                    .thenComparingInt(block -> block.relativePos.getX())
                    .thenComparingInt(block -> block.relativePos.getZ());

    private final int dimension;
    private final BlockPos controllerPos;
    private final EnumFacing frontFacing;
    private final EnumFacing upwardsFacing;
    private final boolean flipped;
    private final List<BlockEntry> blocks;
    private final Set<BlockPos> sourcePositions;
    private final int tileEntityCount;

    public MultiblockSnapshot(int dimension, @NotNull BlockPos controllerPos,
                              @NotNull EnumFacing frontFacing, @NotNull EnumFacing upwardsFacing,
                              boolean flipped, @NotNull List<BlockEntry> blocks) {
        this.dimension = dimension;
        this.controllerPos = controllerPos.toImmutable();
        this.frontFacing = frontFacing;
        this.upwardsFacing = upwardsFacing;
        this.flipped = flipped;

        List<BlockEntry> sorted = new ArrayList<>(blocks);
        sorted.sort(POSITION_ORDER);
        this.blocks = Collections.unmodifiableList(sorted);

        Set<BlockPos> positions = new HashSet<>(sorted.size());
        int tiles = 0;
        for (BlockEntry entry : sorted) {
            positions.add(this.controllerPos.add(entry.relativePos));
            if (entry.tileNbt != null) {
                tiles++;
            }
        }
        this.sourcePositions = Collections.unmodifiableSet(positions);
        this.tileEntityCount = tiles;
    }

    @NotNull
    public static MultiblockSnapshot capture(@NotNull EntityPlayerMP player, @NotNull BlockPos controllerPos)
            throws MoverFailure {
        WorldServer world = player.getServerWorld();
        TileEntity tile = world.getTileEntity(controllerPos);
        if (!(tile instanceof IGregTechTileEntity gregTechTile)
                || !(gregTechTile.getMetaTileEntity() instanceof MultiblockControllerBase controller)) {
            throw new MoverFailure("gregtech.multiblock_mover.error.not_controller");
        }
        if (!controller.canBeModifiedBy(player)) {
            throw new MoverFailure("gregtech.multiblock_mover.error.no_permission");
        }
        ensureFormed(controller);
        if (controller.isActive()
                || (controller.getRecipeLogic() != null && controller.getRecipeLogic().isWorking())) {
            throw new MoverFailure("gregtech.multiblock_mover.error.active");
        }

        Set<BlockPos> positions = collectPositions(world, controller);
        positions.add(controllerPos.toImmutable());
        MoverTransform.validateSpan(positions, ConfigHolder.multiblockMover.maxAxisLength,
                ConfigHolder.multiblockMover.maxBlocks);

        List<BlockEntry> entries = new ArrayList<>(positions.size());
        for (BlockPos worldPos : positions) {
            if (!world.isBlockLoaded(worldPos)) {
                throw new MoverFailure("gregtech.multiblock_mover.error.chunk_unloaded");
            }
            IBlockState state = world.getBlockState(worldPos);
            if (state.getBlock() == Blocks.AIR || state.getBlock().isAir(state, world, worldPos)) {
                continue;
            }
            if (!MultiblockRelocator.canEdit(player, world, worldPos)) {
                throw new MoverFailure("gregtech.multiblock_mover.error.no_permission");
            }

            TileEntity blockTile = world.getTileEntity(worldPos);
            NBTTagCompound tileNbt = null;
            if (blockTile != null) {
                if (!(blockTile instanceof MetaTileEntityHolder holder)) {
                    throw new MoverFailure("gregtech.multiblock_mover.error.unsupported_tile");
                }
                MetaTileEntity mte = holder.getMetaTileEntity();
                if (mte == null) {
                    throw new MoverFailure("gregtech.multiblock_mover.error.unsupported_tile");
                }
                if (!mte.canBeModifiedBy(player)) {
                    throw new MoverFailure("gregtech.multiblock_mover.error.no_permission");
                }
                tileNbt = holder.writeToNBT(new NBTTagCompound());
            }
            entries.add(new BlockEntry(worldPos.subtract(controllerPos), state, tileNbt,
                    worldPos.equals(controllerPos)));
        }

        if (entries.isEmpty()) {
            throw new MoverFailure("gregtech.multiblock_mover.error.empty_pattern");
        }
        return new MultiblockSnapshot(world.provider.getDimension(), controllerPos,
                controller.getFrontFacingForStructure(), controller.getUpwardsFacing(),
                controller.isFlipped(), entries);
    }

    private static void ensureFormed(@NotNull MultiblockControllerBase controller) throws MoverFailure {
        if (controller.isStructureFormed()) {
            return;
        }
        controller.checkStructurePattern();
        if (!controller.isStructureFormed()) {
            StructureRuntime runtime = controller.getStructureRuntime();
            GTLog.logger.warn("Multiblock mover found unformed controller {} at {}; runtime={}, failure={}",
                    controller.getClass().getName(), controller.getPos(),
                    runtime == null ? "missing" : runtime.describeShape(),
                    runtime == null ? "unavailable" : runtime.getLastFailure());
            throw new MoverFailure("gregtech.multiblock_mover.error.not_formed");
        }
    }

    @NotNull
    private static Set<BlockPos> collectPositions(@NotNull WorldServer world,
                                                  @NotNull MultiblockControllerBase controller) throws MoverFailure {
        Set<BlockPos> positions = MultiblockDismantler.collectFormedPositions(world, controller);
        if (positions.isEmpty()) {
            controller.checkStructurePattern();
            if (!controller.isStructureFormed()) {
                throw new MoverFailure("gregtech.multiblock_mover.error.not_formed");
            }
            positions = MultiblockDismantler.collectFormedPositions(world, controller);
        }
        return positions;
    }

    @NotNull
    public List<BlockEntry> rotate(@NotNull RotationStep rotation) throws MoverFailure {
        if (rotation == RotationStep.NONE) {
            return blocks;
        }
        List<BlockEntry> rotated = new ArrayList<>(blocks.size());
        Set<BlockPos> occupied = new HashSet<>(blocks.size());
        for (BlockEntry entry : blocks) {
            BlockPos relative = rotation.rotateOffset(entry.relativePos);
            if (!occupied.add(relative)) {
                throw new MoverFailure("gregtech.multiblock_mover.error.rotation_collision");
            }
            IBlockState rotatedState = MoverTransform.rotateAndVerifyState(entry.state, rotation);
            NBTTagCompound rotatedTileNbt = entry.tileNbt == null
                    ? null
                    : MoverTransform.rotateAndVerifyMteNbt(entry.tileNbt, rotation);
            rotated.add(new BlockEntry(relative, entry.sourceRelativePos, rotatedState,
                    rotatedTileNbt, entry.controller));
        }
        return rotated;
    }

    @NotNull
    public static List<PreviewBlock> toPreviewBlocks(@NotNull List<BlockEntry> entries) {
        List<PreviewBlock> preview = new ArrayList<>(entries.size());
        for (BlockEntry entry : entries) {
            preview.add(PreviewBlock.fromEntry(entry));
        }
        return preview;
    }

    public int getDimension() {
        return dimension;
    }

    @NotNull
    public BlockPos getControllerPos() {
        return controllerPos;
    }

    @NotNull
    public List<BlockEntry> getBlocks() {
        return blocks;
    }

    @NotNull
    public Set<BlockPos> getSourcePositions() {
        return sourcePositions;
    }

    public int getBlockCount() {
        return blocks.size();
    }

    public int getTileEntityCount() {
        return tileEntityCount;
    }

    public boolean contentEquals(@Nullable MultiblockSnapshot other) {
        if (other == null
                || dimension != other.dimension
                || !controllerPos.equals(other.controllerPos)
                || frontFacing != other.frontFacing
                || upwardsFacing != other.upwardsFacing
                || flipped != other.flipped
                || blocks.size() != other.blocks.size()) {
            return false;
        }
        for (int i = 0; i < blocks.size(); i++) {
            if (!blocks.get(i).contentEquals(other.blocks.get(i))) {
                return false;
            }
        }
        return true;
    }

    public static final class BlockEntry {

        private final BlockPos relativePos;
        private final BlockPos sourceRelativePos;
        private final IBlockState state;
        @Nullable
        private final NBTTagCompound tileNbt;
        private final boolean controller;

        public BlockEntry(@NotNull BlockPos relativePos, @NotNull IBlockState state,
                          @Nullable NBTTagCompound tileNbt, boolean controller) {
            this(relativePos, relativePos, state, tileNbt, controller);
        }

        public BlockEntry(@NotNull BlockPos relativePos, @NotNull BlockPos sourceRelativePos,
                          @NotNull IBlockState state, @Nullable NBTTagCompound tileNbt, boolean controller) {
            this.relativePos = relativePos.toImmutable();
            this.sourceRelativePos = sourceRelativePos.toImmutable();
            this.state = state;
            this.tileNbt = tileNbt == null ? null : tileNbt.copy();
            this.controller = controller;
        }

        @NotNull
        public BlockPos getRelativePos() {
            return relativePos;
        }

        @NotNull
        public BlockPos getSourceRelativePos() {
            return sourceRelativePos;
        }

        @NotNull
        public IBlockState getState() {
            return state;
        }

        @Nullable
        public NBTTagCompound getTileNbtCopy() {
            return tileNbt == null ? null : tileNbt.copy();
        }

        public boolean isController() {
            return controller;
        }

        public boolean contentEquals(@Nullable BlockEntry other) {
            return other != null
                    && relativePos.equals(other.relativePos)
                    && sourceRelativePos.equals(other.sourceRelativePos)
                    && state.equals(other.state)
                    && Objects.equals(tileNbt, other.tileNbt)
                    && controller == other.controller;
        }
    }

    public static final class PreviewBlock {

        private final BlockPos relativePos;
        private final int blockStateId;
        private final boolean controller;
        @Nullable
        private final ResourceLocation metaTileEntityId;
        private final int frontFacing;
        private final int paintingColor;

        public PreviewBlock(@NotNull BlockPos relativePos, int blockStateId, boolean controller,
                            @Nullable ResourceLocation metaTileEntityId, int frontFacing, int paintingColor) {
            this.relativePos = relativePos.toImmutable();
            this.blockStateId = blockStateId;
            this.controller = controller;
            this.metaTileEntityId = metaTileEntityId;
            this.frontFacing = frontFacing;
            this.paintingColor = paintingColor;
        }

        @NotNull
        static PreviewBlock fromEntry(@NotNull BlockEntry entry) {
            ResourceLocation metaTileId = null;
            int facing = -1;
            int color = -1;
            if (entry.tileNbt != null && entry.tileNbt.hasKey("MetaId", Constants.NBT.TAG_STRING)) {
                String rawId = entry.tileNbt.getString("MetaId");
                if (!rawId.isEmpty()) {
                    metaTileId = new ResourceLocation(rawId);
                    NBTTagCompound metaNbt = entry.tileNbt.getCompoundTag("MetaTileEntity");
                    facing = metaNbt.getInteger("FrontFacing");
                    if (metaNbt.hasKey("PaintingColor", Constants.NBT.TAG_INT)) {
                        color = metaNbt.getInteger("PaintingColor");
                    }
                }
            }
            return new PreviewBlock(entry.relativePos, Block.getStateId(entry.state),
                    entry.controller, metaTileId, facing, color);
        }

        @NotNull
        public BlockPos getRelativePos() {
            return relativePos;
        }

        public boolean isController() {
            return controller;
        }

        public int getBlockStateId() {
            return blockStateId;
        }

        @NotNull
        public IBlockState getBlockState() {
            return Block.getStateById(blockStateId);
        }

        @Nullable
        public ResourceLocation getMetaTileEntityId() {
            return metaTileEntityId;
        }

        public int getFrontFacing() {
            return frontFacing;
        }

        public int getPaintingColor() {
            return paintingColor;
        }
    }
}
