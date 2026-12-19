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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantRenderUpdateEdgeTest {

    private static final int DIM = -91;
    private static final BlockPos A = new BlockPos(10, 64, 20);
    private static final BlockPos B = new BlockPos(12, 65, 22);
    private static final BlockPos CTRL = A.west();

    @Test
    void writeTagAndReadTagHandleEmptyAndWrongNbtType() {
        NBTTagCompound tag = new NBTTagCompound();
        new VariantRenderUpdate(DIM, true, Collections.emptyList()).writeTag(tag);
        assertTrue(tag.isEmpty());

        tag.setString("VariantRender", "not-a-byte-array");
        assertNull(VariantRenderUpdate.readTag(tag, DIM));
    }

    @Test
    void readRejectsTruncatedInvalidCountMismatchedBytesAndDimension() {
        PacketBuffer truncated = new PacketBuffer(Unpooled.buffer());
        truncated.writeInt(DIM);
        assertNull(VariantRenderUpdate.read(truncated, DIM));
        assertEquals(0, truncated.readableBytes());

        PacketBuffer zeroCount = new PacketBuffer(Unpooled.buffer());
        zeroCount.writeInt(DIM);
        zeroCount.writeBoolean(true);
        zeroCount.writeInt(0);
        assertNull(VariantRenderUpdate.read(zeroCount, DIM));

        PacketBuffer wrongLen = new PacketBuffer(Unpooled.buffer());
        wrongLen.writeInt(DIM);
        wrongLen.writeBoolean(true);
        wrongLen.writeInt(2);
        wrongLen.writeBlockPos(A);
        assertNull(VariantRenderUpdate.read(wrongLen, DIM));

        PacketBuffer wrongDim = new PacketBuffer(Unpooled.buffer());
        new VariantRenderUpdate(DIM + 5, true, Collections.singletonList(A)).write(wrongDim);
        assertNull(VariantRenderUpdate.read(wrongDim, DIM));
        assertEquals(0, wrongDim.readableBytes());
    }

    @Test
    void replaceHandlesNullEqualDisjointAndSubsetPreviousLists() {
        List<BlockPos> refreshes = new ArrayList<>();
        try {
            VariantRenderUpdate first = new VariantRenderUpdate(DIM, true, Collections.singletonList(A));
            first.replace(CTRL, null, (min, max) -> refreshes.add(min));
            assertEquals(1, refreshes.size());

            first.replace(CTRL, Collections.singletonList(A), (min, max) -> refreshes.add(min));
            assertEquals(1, refreshes.size());

            VariantRenderUpdate grown = new VariantRenderUpdate(DIM, true, Arrays.asList(A, B));
            grown.replace(CTRL, Collections.singletonList(A), (min, max) -> refreshes.add(min));
            assertEquals(2, refreshes.size());

            VariantRenderUpdate disjoint = new VariantRenderUpdate(DIM, true, Collections.singletonList(B));
            disjoint.replace(CTRL, Collections.singletonList(A), (min, max) -> refreshes.add(min));
            assertEquals(3, refreshes.size());
        } finally {
            VariantActiveBlock.setBlockActive(DIM, A, false, CTRL);
            VariantActiveBlock.setBlockActive(DIM, B, false, CTRL);
        }
    }

    @Test
    void recordAccessorsEqualsHashCodeAndToStringCoverAllFields() {
        VariantRenderUpdate base = new VariantRenderUpdate(DIM, true, Collections.singletonList(A));
        VariantRenderUpdate same = new VariantRenderUpdate(DIM, true, Collections.singletonList(A));
        VariantRenderUpdate diffDim = new VariantRenderUpdate(DIM + 1, true, Collections.singletonList(A));
        VariantRenderUpdate diffActive = new VariantRenderUpdate(DIM, false, Collections.singletonList(A));
        VariantRenderUpdate diffPos = new VariantRenderUpdate(DIM, true, Collections.singletonList(B));

        assertEquals(DIM, base.dimension());
        assertTrue(base.active());
        assertFalse(diffActive.active());
        assertEquals(base, base);
        assertEquals(base, same);
        assertEquals(base.hashCode(), same.hashCode());
        assertNotEquals(base, null);
        assertNotEquals(base, "other");
        assertNotEquals(base, diffDim);
        assertNotEquals(base, diffActive);
        assertNotEquals(base, diffPos);
        assertTrue(base.toString().contains("VariantRenderUpdate"));
        assertTrue(base.toString().contains(String.valueOf(DIM)));
    }
}
