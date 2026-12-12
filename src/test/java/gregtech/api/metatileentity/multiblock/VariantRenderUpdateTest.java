package gregtech.api.metatileentity.multiblock;

import gregtech.api.block.VariantActiveBlock;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantRenderUpdateTest {

    private static final int DIMENSION = -88;
    private static final BlockPos FIRST = new BlockPos(-17, 12, 33);
    private static final BlockPos SECOND = new BlockPos(3, 68, -2);
    private static final BlockPos CONTROLLER = FIRST.west();

    @Test
    void snapshotRestoresBothPositionsAndRefreshesTheirBoundsOnce() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByteArray("d", new byte[] { 7, 9 });
        new VariantRenderUpdate(DIMENSION, true, Arrays.asList(FIRST, SECOND)).writeTag(tag);
        assertArrayEquals(new byte[] { 7, 9 }, tag.getByteArray("d"));
        VariantRenderUpdate update = VariantRenderUpdate.readTag(tag, DIMENSION);
        assertNotNull(update);
        try {
            List<BlockPos> bounds = new ArrayList<>();
            update.apply(CONTROLLER, (min, max) -> {
                bounds.add(min);
                bounds.add(max);
            });
            assertTrue(VariantActiveBlock.isBlockActive(DIMENSION, FIRST));
            assertTrue(VariantActiveBlock.isBlockActive(DIMENSION, SECOND));
            assertEquals(Arrays.asList(new BlockPos(-17, 12, -2), new BlockPos(3, 68, 33)), bounds);
        } finally {
            VariantActiveBlock.setBlockActive(DIMENSION, FIRST, false, CONTROLLER);
            VariantActiveBlock.setBlockActive(DIMENSION, SECOND, false, CONTROLLER);
        }
    }

    @Test
    void inactiveSnapshotClearsPreviouslyLitCasing() {
        NBTTagCompound tag = new NBTTagCompound();
        new VariantRenderUpdate(DIMENSION, false, Collections.singletonList(FIRST)).writeTag(tag);
        VariantRenderUpdate update = VariantRenderUpdate.readTag(tag, DIMENSION);
        assertNotNull(update);
        try {
            VariantActiveBlock.setBlockActive(DIMENSION, FIRST, true, CONTROLLER);
            update.apply(CONTROLLER, (min, max) -> assertEquals(min, max));
            assertFalse(VariantActiveBlock.isBlockActive(DIMENSION, FIRST));
        } finally {
            VariantActiveBlock.setBlockActive(DIMENSION, FIRST, false, CONTROLLER);
        }
    }

    @Test
    void sharedCasingStaysLitUntilLastActiveControllerLeaves() {
        BlockPos other = FIRST.east();
        VariantRenderUpdate on = new VariantRenderUpdate(DIMENSION, true, Collections.singletonList(FIRST));
        VariantRenderUpdate off = new VariantRenderUpdate(DIMENSION, false, Collections.singletonList(FIRST));
        try {
            on.apply(CONTROLLER, (min, max) -> {});
            off.apply(other, (min, max) -> {});
            assertTrue(VariantActiveBlock.isBlockActive(DIMENSION, FIRST));
            on.apply(other, (min, max) -> {});
            on.apply(other, (min, max) -> {});
            off.apply(CONTROLLER, (min, max) -> {});
            assertTrue(VariantActiveBlock.isBlockActive(DIMENSION, FIRST));
            off.apply(other, (min, max) -> {});
            assertFalse(VariantActiveBlock.isBlockActive(DIMENSION, FIRST));
        } finally {
            VariantActiveBlock.setBlockActive(DIMENSION, FIRST, false, CONTROLLER);
            VariantActiveBlock.setBlockActive(DIMENSION, FIRST, false, other);
        }
    }

    @Test
    void leavingWorldClearsOnlyItsDimension() {
        boolean first = VariantActiveBlock.isBlockActive(DIMENSION, FIRST);
        boolean other = VariantActiveBlock.isBlockActive(DIMENSION + 1, FIRST);
        try {
            VariantActiveBlock.setBlockActive(DIMENSION, FIRST, true);
            VariantActiveBlock.setBlockActive(DIMENSION + 1, FIRST, true);
            VariantActiveBlock.clearActiveBlocks(DIMENSION);
            assertFalse(VariantActiveBlock.isBlockActive(DIMENSION, FIRST));
            assertTrue(VariantActiveBlock.isBlockActive(DIMENSION + 1, FIRST));
        } finally {
            VariantActiveBlock.setBlockActive(DIMENSION, FIRST, first);
            VariantActiveBlock.setBlockActive(DIMENSION + 1, FIRST, other);
        }
    }

    @Test
    void absentEmptyAndOtherDimensionSnapshotsHaveNoEffect() {
        NBTTagCompound tag = new NBTTagCompound();
        assertNull(VariantRenderUpdate.readTag(tag, DIMENSION));
        new VariantRenderUpdate(DIMENSION, true, Collections.emptyList()).writeTag(tag);
        assertTrue(tag.isEmpty());
        new VariantRenderUpdate(DIMENSION, true, Collections.singletonList(FIRST)).writeTag(tag);
        assertNull(VariantRenderUpdate.readTag(tag, DIMENSION + 1));
        VariantRenderUpdate valid = VariantRenderUpdate.readTag(tag, DIMENSION);
        assertNotNull(valid);
        assertEquals(Collections.singletonList(FIRST), valid.positions());
    }

    @Test
    void incompleteOrInconsistentFramesAreRejectedBeforeApplyingAnyPosition() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeInt(DIMENSION);
        assertNull(VariantRenderUpdate.read(buf, DIMENSION));
        for (int count : new int[] { -1, 0, 2, Integer.MAX_VALUE }) {
            buf.clear();
            buf.writeInt(DIMENSION);
            buf.writeBoolean(true);
            buf.writeInt(count);
            buf.writeBlockPos(FIRST);
            assertNull(VariantRenderUpdate.read(buf, DIMENSION));
            assertEquals(0, buf.readableBytes());
        }
    }
}
