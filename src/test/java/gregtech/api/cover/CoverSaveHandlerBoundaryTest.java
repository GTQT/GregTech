package gregtech.api.cover;

import gregtech.api.util.GTLog;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import io.netty.buffer.Unpooled;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverSaveHandlerBoundaryTest {

    private static final ResourceLocation ID = new ResourceLocation("gregtech", "test_save_bound");
    private static final CoverDefinition DEF = new CoverDefinition(ID, StubCover::new, ItemStack.EMPTY);

    @Test
    void receiveInitialSyncDataAcceptsCountSixAndSidesZeroAndFive() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeByte(6);
        for (int s = 0; s < 6; s++) {
            buf.writeByte(s);
            buf.writeVarInt(3);
            buf.writeInt(s * 10);
        }
        Map<EnumFacing, Cover> added = new EnumMap<>(EnumFacing.class);
        CoverHolder holder = capturingHolder(added);
        CoverSaveHandler.receiveInitialSyncData(buf, holder, id -> id == 3 ? DEF : null);
        assertEquals(6, added.size());
        assertEquals(0, ((StubCover) added.get(EnumFacing.VALUES[0])).value);
        assertEquals(50, ((StubCover) added.get(EnumFacing.VALUES[5])).value);
        buf.release();
    }

    @Test
    void readCoverPlacementAcceptsSideZeroAndSideFive() {
        Map<EnumFacing, Cover> added = new EnumMap<>(EnumFacing.class);
        CoverHolder holder = capturingHolder(added);
        for (int side : new int[] { 0, 5 }) {
            PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
            buf.writeByte(side);
            buf.writeVarInt(4);
            buf.writeInt(side + 100);
            CoverSaveHandler.readCoverPlacement(buf, holder, id -> id == 4 ? DEF : null);
            buf.release();
        }
        assertEquals(2, added.size());
        assertEquals(100, ((StubCover) added.get(EnumFacing.VALUES[0])).value);
        assertEquals(105, ((StubCover) added.get(EnumFacing.VALUES[5])).value);
    }

    @Test
    void readCoverNbtAcceptsSideZeroAndSideFive() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (int side : new int[] { 0, 5 }) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setString("CoverId", ID.toString());
            entry.setByte("Side", (byte) side);
            entry.setInteger("v", side + 20);
            list.appendTag(entry);
        }
        root.setTag("Covers", list);
        Map<EnumFacing, Cover> loaded = new EnumMap<>(EnumFacing.class);
        CoverSaveHandler.readCoverNBT(root, mockHolder(), loaded::put, id -> ID.equals(id) ? DEF : null);
        assertEquals(2, loaded.size());
        assertEquals(20, ((StubCover) loaded.get(EnumFacing.VALUES[0])).value);
        assertEquals(25, ((StubCover) loaded.get(EnumFacing.VALUES[5])).value);
    }

    @Test
    void publicReadCoverNbtDelegatesToRegistryLookupAndLogsUnknownId() {
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        NBTTagCompound missing = new NBTTagCompound();
        missing.setString("CoverId", "gregtech:nonexistent_issue12_cover");
        missing.setByte("Side", (byte) 0);
        list.appendTag(missing);
        root.setTag("Covers", list);
        Logger prev = GTLog.logger;
        Logger mockLogger = mock(Logger.class);
        GTLog.logger = mockLogger;
        try {
            Map<EnumFacing, Cover> loaded = new EnumMap<>(EnumFacing.class);
            CoverSaveHandler.readCoverNBT(root, mockHolder(), loaded::put);
            assertEquals(0, loaded.size());
            verify(mockLogger).error(anyString(), any(ResourceLocation.class), any(BlockPos.class));
        } finally {
            GTLog.logger = prev;
        }
    }

    private static CoverHolder mockHolder() {
        CoverHolder holder = mock(CoverHolder.class);
        when(holder.getPos()).thenReturn(BlockPos.ORIGIN);
        return holder;
    }

    private static CoverHolder capturingHolder(Map<EnumFacing, Cover> added) {
        CoverHolder holder = mockHolder();
        doAnswer(inv -> {
            added.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(holder).addCover(any(), any());
        return holder;
    }

    private static final class StubCover extends CoverBase {

        int value;

        StubCover(@NotNull CoverDefinition def, @NotNull CoverableView view, @NotNull EnumFacing side) {
            super(def, view, side);
        }

        @Override public boolean canAttach(@NotNull CoverableView c, @NotNull EnumFacing s) { return true; }
        @Override public void writeInitialSyncData(@NotNull PacketBuffer b) { b.writeInt(value); }
        @Override public void readInitialSyncData(@NotNull PacketBuffer b) { value = b.readInt(); }
        @Override public void writeToNBT(@NotNull NBTTagCompound nbt) { nbt.setInteger("v", value); }
        @Override public void readFromNBT(@NotNull NBTTagCompound nbt) { value = nbt.getInteger("v"); }
        @Override public void renderCover(@NotNull CCRenderState r, @NotNull Matrix4 t, @NotNull IVertexOperation[] o,
                                          @NotNull Cuboid6 p, @NotNull BlockRenderLayer l) {}
    }
}
