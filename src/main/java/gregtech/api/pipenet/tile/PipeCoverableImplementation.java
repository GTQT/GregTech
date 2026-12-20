package gregtech.api.pipenet.tile;

import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverHolder;
import gregtech.api.cover.CoverSaveHandler;
import gregtech.api.pipenet.PipeNet;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TaskScheduler;
import gregtech.common.ConfigHolder;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.function.Consumer;

import static gregtech.api.capability.GregtechDataCodes.COVER_ATTACHED_PIPE;
import static gregtech.api.capability.GregtechDataCodes.COVER_REMOVED_PIPE;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_COVER_DATA_PIPE;

public class PipeCoverableImplementation implements CoverHolder {

    private IPipeTile<?, ?> holder;
    private final EnumMap<EnumFacing, Cover> covers = new EnumMap<>(EnumFacing.class);
    private final int[] sidedRedstoneInput = new int[6];

    public PipeCoverableImplementation(IPipeTile<?, ?> holder) {
        this.holder = holder;
    }

    public void transferDataTo(PipeCoverableImplementation destImpl) {
        for (EnumFacing side : EnumFacing.VALUES) {
            Cover cover = covers.get(side);
            if (cover == null) continue;
            NBTTagCompound tagCompound = new NBTTagCompound();
            cover.writeToNBT(tagCompound);
            Cover newCover = cover.getDefinition().createCover(destImpl, side);
            newCover.readFromNBT(tagCompound);
            destImpl.covers.put(side, newCover);
        }
    }

    @Override
    public final void addCover(@NotNull EnumFacing side, @NotNull Cover cover) {
        World world = getWorld();
        boolean preview = world == null || TaskScheduler.isPreviewWorld(world.getClass());
        if (!preview && cover instanceof ITickable && !holder.supportsTicking()) {
            IPipeTile<?, ?> newHolderTile = holder.setSupportsTicking();
            newHolderTile.getCoverableImplementation().addCover(side, cover);
            holder = newHolderTile;
            return;
        }
        // we checked before if the side already has a cover
        this.covers.put(side, cover);
        if (preview) return;
        if (!world.isRemote) {
            // do not sync or handle logic on client side
            CoverSaveHandler.writeCoverPlacement(this, COVER_ATTACHED_PIPE, side, cover);
            updateCoverConnection(side, cover, true);
        }

        holder.notifyBlockUpdate();
        holder.markAsDirty();
    }

    @Override
    public final void removeCover(@NotNull EnumFacing side) {
        Cover cover = getCoverAtSide(side);
        if (cover == null) return;

        World world = getWorld();
        if (world == null || TaskScheduler.isPreviewWorld(world.getClass())) {
            covers.remove(side);
            return;
        }
        dropCover(side);
        covers.remove(side);
        writeCustomData(COVER_REMOVED_PIPE, buffer -> buffer.writeByte(side.getIndex()));
        updateCoverConnection(side, cover, false);
        holder.notifyBlockUpdate();
        holder.markAsDirty();
    }

    private void updateCoverConnection(EnumFacing side, Cover cover, boolean attached) {
        if (cover.shouldAutoConnectToPipes()) {
            boolean previous = holder.isConnected(side);
            holder.setConnection(side, attached, false);
            // A changed connection already invalidated the routes via WorldPipeNet.updateBlockedConnections.
            if (holder.isConnected(side) != previous) return;
        }
        notifyPipeEndpointChanged();
    }

    public void notifyPipeEndpointChanged() {
        World world = getWorld();
        if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return;
        BlockPipe<?, ?, ?> block = holder.getPipeBlock();
        if (block == null) return;
        PipeNet<?> net = block.getWorldPipeNet(world).getNetFromPos(getPos());
        if (net != null) net.onPipeConnectionsUpdate();
    }

    @SuppressWarnings("unchecked")
    @Override
    public @NotNull ItemStack getStackForm() {
        BlockPipe pipeBlock = holder.getPipeBlock();
        return pipeBlock.getDropItem(holder);
    }

    public void onLoad() {
        World world = getWorld();
        if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return;
        // Reading redstone here would happen while the chunk is still being loaded, so defer the initial
        // read to the next tick when all neighbours are safely available.
        TaskScheduler.scheduleTask(world, () -> {
            if (holder == null || !holder.isValidTile()) return false;
            for (EnumFacing side : EnumFacing.VALUES) {
                this.sidedRedstoneInput[side.getIndex()] = GTUtility.getRedstonePower(world, getPos(), side);
            }
            return false;
        });
    }

    @Override
    public final int getInputRedstoneSignal(@NotNull EnumFacing side, boolean ignoreCover) {
        boolean hasCover = !ignoreCover && getCoverAtSide(side) != null;
        return PipeTopologyMath.resolveInputRedstoneSignal(sidedRedstoneInput[side.getIndex()], hasCover, ignoreCover);
    }

    public void updateInputRedstoneSignals() {
        for (EnumFacing side : EnumFacing.VALUES) {
            int redstoneValue = GTUtility.getRedstonePower(getWorld(), getPos(), side);
            int currentValue = sidedRedstoneInput[side.getIndex()];
            if (redstoneValue != currentValue) {
                this.sidedRedstoneInput[side.getIndex()] = redstoneValue;
                Cover cover = getCoverAtSide(side);
                if (cover != null) {
                    cover.onRedstoneInputSignalChange(redstoneValue);
                }
            }
        }
    }

    @Override
    public void notifyBlockUpdate() {
        holder.notifyBlockUpdate();
    }

    @Override
    public void scheduleRenderUpdate() {
        BlockPos pos = getPos();
        getWorld().markBlockRangeForRenderUpdate(
                pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1,
                pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1);
    }

    @Override
    public double getCoverPlateThickness() {
        return PipeTopologyMath.computeCoverPlateThickness(holder.getPipeType().getThickness());
    }

    @Override
    public boolean shouldRenderCoverBackSides() {
        return false;
    }

    @Override
    public int getPaintingColorForRendering() {
        return ConfigHolder.client.defaultPaintingColor;
    }

    @Override
    public boolean canPlaceCoverOnSide(@NotNull EnumFacing side) {
        return holder.canPlaceCoverOnSide(side);
    }

    @Override
    public final boolean acceptsCovers() {
        return covers.size() < EnumFacing.VALUES.length;
    }

    public boolean canConnectRedstone(@Nullable EnumFacing side) {
        // so far null side means either upwards or downwards redstone wire connection
        // so check both top cover and bottom cover
        if (side == null) {
            return canConnectRedstone(EnumFacing.UP) ||
                    canConnectRedstone(EnumFacing.DOWN);
        }
        Cover cover = getCoverAtSide(side);
        return cover != null && cover.canConnectRedstone();
    }

    public int getOutputRedstoneSignal(@Nullable EnumFacing side) {
        if (side == null) {
            return getHighestOutputRedstoneSignal();
        }
        Cover cover = getCoverAtSide(side);
        return cover == null ? 0 : cover.getRedstoneSignalOutput();
    }

    public int getHighestOutputRedstoneSignal() {
        int highestSignal = 0;
        for (EnumFacing side : EnumFacing.VALUES) {
            Cover cover = getCoverAtSide(side);
            if (cover == null) continue;
            highestSignal = Math.max(highestSignal, cover.getRedstoneSignalOutput());
        }
        return highestSignal;
    }

    public void update() {
        if (!getWorld().isRemote) {
            updateCovers();
        }
    }

    @Override
    public void writeCoverData(@NotNull Cover cover, int discriminator, @NotNull Consumer<@NotNull PacketBuffer> buf) {
        writeCustomData(UPDATE_COVER_DATA_PIPE, buffer -> {
            buffer.writeByte(cover.getAttachedSide().getIndex());
            buffer.writeVarInt(discriminator);
            buf.accept(buffer);
        });
    }

    public void writeInitialSyncData(PacketBuffer buf) {
        CoverSaveHandler.writeInitialSyncData(buf, this);
    }

    public void readInitialSyncData(PacketBuffer buf) {
        CoverSaveHandler.receiveInitialSyncData(buf, this);
    }

    @Override
    public void writeCustomData(int dataId, @NotNull Consumer<PacketBuffer> writer) {
        holder.writeCoverCustomData(dataId, writer);
    }

    public void readCustomData(int dataId, PacketBuffer buf) {
        if (dataId == COVER_ATTACHED_PIPE) {
            CoverSaveHandler.readCoverPlacement(buf, this);
        } else if (dataId == COVER_REMOVED_PIPE) {
            // cover removed event
            EnumFacing placementSide = EnumFacing.VALUES[buf.readByte()];
            this.covers.remove(placementSide);
            holder.scheduleChunkForRenderUpdate();
        } else if (dataId == UPDATE_COVER_DATA_PIPE) {
            // cover custom data received
            EnumFacing coverSide = EnumFacing.VALUES[buf.readByte()];
            Cover cover = getCoverAtSide(coverSide);
            int internalId = buf.readVarInt();
            if (cover != null) {
                cover.readCustomData(internalId, buf);
            }
        }
    }

    public void writeToNBT(NBTTagCompound data) {
        CoverSaveHandler.writeCoverNBT(data, this);
    }

    public void readFromNBT(NBTTagCompound data) {
        CoverSaveHandler.readCoverNBT(data, this, covers::put);
    }

    @Override
    public World getWorld() {
        return holder.getPipeWorld();
    }

    @Override
    public BlockPos getPos() {
        return holder.getPipePos();
    }

    public TileEntity getTileEntityHere() {
        return holder instanceof TileEntity te ? te : getWorld().getTileEntity(getPos());
    }

    @Override
    public @Nullable TileEntity getNeighbor(@NotNull EnumFacing facing) {
        return holder.getNeighbor(facing);
    }

    @Override
    public long getOffsetTimer() {
        return holder.getTickTimer();
    }

    @Nullable
    @Override
    public Cover getCoverAtSide(@NotNull EnumFacing side) {
        return covers.get(side);
    }

    @Override
    public boolean hasAnyCover() {
        return !covers.isEmpty();
    }

    @Override
    public void markDirty() {
        holder.markAsDirty();
    }

    @Override
    public boolean isValid() {
        return holder.isValidTile();
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        return holder.getCapabilityInternal(capability, side);
    }
}
