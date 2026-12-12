package gregtech.api.metatileentity.multiblock;

import gregtech.api.block.VariantActiveBlock;
import gregtech.api.util.GTLog;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.Constants;

import com.github.bsideup.jabel.Desugar;
import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.BiConsumer;

/** Same wire format for the optional chunk snapshot and VARIANT_RENDER_UPDATE transitions. */
@Desugar
record VariantRenderUpdate(int dimension, boolean active, List<BlockPos> positions) {

    private static final String KEY = "VariantRender";
    private static final int HEADER_BYTES = Integer.BYTES + 1 + Integer.BYTES;

    void write(PacketBuffer buf) {
        buf.writeInt(dimension);
        buf.writeBoolean(active);
        buf.writeInt(positions.size());
        for (BlockPos pos : positions) buf.writeBlockPos(pos);
    }

    void writeTag(NBTTagCompound tag) {
        if (positions.isEmpty()) return;
        byte[] data = new byte[HEADER_BYTES + Long.BYTES * positions.size()];
        PacketBuffer buf = new PacketBuffer(Unpooled.wrappedBuffer(data));
        buf.clear();
        write(buf);
        tag.setByteArray(KEY, data);
    }

    static @Nullable VariantRenderUpdate readTag(NBTTagCompound tag, int dimension) {
        if (!tag.hasKey(KEY, Constants.NBT.TAG_BYTE_ARRAY)) return null;
        return read(new PacketBuffer(Unpooled.wrappedBuffer(tag.getByteArray(KEY))), dimension);
    }

    static @Nullable VariantRenderUpdate read(PacketBuffer buf, int dimension) {
        if (buf.readableBytes() < HEADER_BYTES) {
            GTLog.logger.warn("Truncated variant render update ({} bytes)", buf.readableBytes());
            buf.skipBytes(buf.readableBytes());
            return null;
        }
        int id = buf.readInt();
        boolean active = buf.readBoolean();
        int count = buf.readInt();
        // Validate the entire frame before allocating or changing any render state.
        if (count <= 0 || (long) count * Long.BYTES != buf.readableBytes()) {
            GTLog.logger.warn("Invalid variant render update ({} positions, {} bytes)", count, buf.readableBytes());
            buf.skipBytes(buf.readableBytes());
            return null;
        }
        if (id != dimension) {
            buf.skipBytes(buf.readableBytes());
            return null;
        }
        List<BlockPos> positions = new ArrayList<>(count);
        for (int i = 0; i < count; i++) positions.add(buf.readBlockPos());
        return new VariantRenderUpdate(id, active, positions);
    }

    void replace(BlockPos controller, @Nullable List<BlockPos> previous, BiConsumer<BlockPos, BlockPos> refresh) {
        // Retained casings must not flicker off and on when a running structure changes shape.
        if (previous != null && !previous.equals(positions)) {
            List<BlockPos> removed = new ArrayList<>(previous);
            removed.removeAll(new HashSet<>(positions));
            if (!removed.isEmpty()) new VariantRenderUpdate(dimension, false, removed).apply(controller, refresh);
        }
        apply(controller, refresh);
    }

    void apply(BlockPos controller, BiConsumer<BlockPos, BlockPos> refresh) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : positions) {
            if (!VariantActiveBlock.updateBlockActive(dimension, pos, active, controller)) continue;
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        if (minX <= maxX) refresh.accept(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
    }
}
