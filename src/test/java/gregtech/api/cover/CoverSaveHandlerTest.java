package gregtech.api.cover;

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
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverSaveHandlerTest {

    private static final ResourceLocation ID_A = new ResourceLocation("gregtech", "test_save_a");
    private static final CoverDefinition DEF_A = new CoverDefinition(ID_A, PayloadCover::new, ItemStack.EMPTY);

    @Test
    void initialSyncDataRoundTripsMultipleCoversAndHandlesEmpty() {
        CoverableView emptySource = mock(CoverableView.class);
        PacketBuffer emptyBuf = new PacketBuffer(Unpooled.buffer());
        CoverSaveHandler.writeInitialSyncData(emptyBuf, emptySource, d -> 7);
        CoverHolder emptyTarget = mockHolder();
        CoverSaveHandler.receiveInitialSyncData(emptyBuf, emptyTarget, id -> DEF_A);
        verify(emptyTarget, never()).addCover(any(), any());

        CoverableView source = mock(CoverableView.class);
        PayloadCover up = new PayloadCover(DEF_A, source, EnumFacing.UP, 11);
        PayloadCover north = new PayloadCover(DEF_A, source, EnumFacing.NORTH, 22);
        when(source.getCoverAtSide(EnumFacing.UP)).thenReturn(up);
        when(source.getCoverAtSide(EnumFacing.NORTH)).thenReturn(north);

        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        CoverSaveHandler.writeInitialSyncData(buf, source, d -> 7);

        Map<EnumFacing, Cover> added = new EnumMap<>(EnumFacing.class);
        CoverHolder target = capturingHolder(added);
        CoverSaveHandler.receiveInitialSyncData(buf, target, id -> id == 7 ? DEF_A : null);

        assertEquals(2, added.size());
        assertEquals(11, ((PayloadCover) added.get(EnumFacing.UP)).payload);
        assertEquals(22, ((PayloadCover) added.get(EnumFacing.NORTH)).payload);
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, 7 })
    void receiveInitialSyncDataRejectsOutOfRangeCount(int badCount) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeByte(badCount);
        CoverHolder holder = mockHolder();

        CoverSaveHandler.receiveInitialSyncData(buf, holder, id -> DEF_A);

        verify(holder, never()).addCover(any(), any());
    }

    @Test
    void receiveInitialSyncDataStopsOnUnknownDefinitionAndBadSide() {
        PacketBuffer unknownBuf = new PacketBuffer(Unpooled.buffer());
        unknownBuf.writeByte(2);
        unknownBuf.writeByte(EnumFacing.UP.ordinal());
        unknownBuf.writeVarInt(99);
        unknownBuf.writeByte(EnumFacing.DOWN.ordinal());
        unknownBuf.writeVarInt(7);
        unknownBuf.writeInt(55);
        CoverHolder unknownHolder = mockHolder();
        CoverSaveHandler.receiveInitialSyncData(unknownBuf, unknownHolder, id -> id == 7 ? DEF_A : null);
        verify(unknownHolder, never()).addCover(any(), any());

        PacketBuffer badSideBuf = new PacketBuffer(Unpooled.buffer());
        badSideBuf.writeByte(1);
        badSideBuf.writeByte(6);
        CoverHolder badSideHolder = mockHolder();
        CoverSaveHandler.receiveInitialSyncData(badSideBuf, badSideHolder, id -> DEF_A);
        verify(badSideHolder, never()).addCover(any(), any());
    }

    @Test
    void coverPlacementRoundTrips() {
        PacketBuffer written = new PacketBuffer(Unpooled.buffer());
        CoverHolder writer = mockHolder();
        doAnswer(inv -> {
            Consumer<PacketBuffer> fn = inv.getArgument(1);
            fn.accept(written);
            return null;
        }).when(writer).writeCustomData(anyInt(), any());
        CoverSaveHandler.writeCoverPlacement(writer, 12, EnumFacing.WEST,
                new PayloadCover(DEF_A, writer, EnumFacing.WEST, 33), d -> 5);
        Map<EnumFacing, Cover> added = new EnumMap<>(EnumFacing.class);
        CoverHolder reader = capturingHolder(added);
        CoverSaveHandler.readCoverPlacement(written, reader, id -> id == 5 ? DEF_A : null);
        assertEquals(33, ((PayloadCover) added.get(EnumFacing.WEST)).payload);
        verify(reader).scheduleRenderUpdate();
    }

    @Test
    void coverPlacementRejectsInvalidSideAndUnknownId() {
        PacketBuffer badSide = new PacketBuffer(Unpooled.buffer());
        badSide.writeByte(-1);
        CoverHolder badHolder = mockHolder();
        CoverSaveHandler.readCoverPlacement(badSide, badHolder, id -> DEF_A);
        verify(badHolder, never()).scheduleRenderUpdate();
        PacketBuffer missing = new PacketBuffer(Unpooled.buffer());
        missing.writeByte(EnumFacing.EAST.getIndex());
        missing.writeVarInt(404);
        CoverSaveHandler.readCoverPlacement(missing, badHolder, id -> null);
        verify(badHolder, never()).addCover(any(), any());
        verify(badHolder).scheduleRenderUpdate();
    }

    @Test
    void nbtRoundTripsAndSkipsInvalidSideAndUnknownId() {
        CoverableView source = mock(CoverableView.class);
        when(source.getCoverAtSide(EnumFacing.EAST)).thenReturn(new PayloadCover(DEF_A, source, EnumFacing.EAST, 88));
        NBTTagCompound root = new NBTTagCompound();
        CoverSaveHandler.writeCoverNBT(root, source);

        NBTTagList list = root.getTagList("Covers", 10);
        NBTTagCompound badSide = new NBTTagCompound();
        badSide.setString("CoverId", ID_A.toString());
        badSide.setByte("Side", (byte) 9);
        list.appendTag(badSide);
        NBTTagCompound unknown = new NBTTagCompound();
        unknown.setString("CoverId", "gregtech:missing");
        unknown.setByte("Side", (byte) EnumFacing.DOWN.getIndex());
        list.appendTag(unknown);
        list.appendTag(new NBTTagCompound());

        Map<EnumFacing, Cover> loaded = new EnumMap<>(EnumFacing.class);
        CoverSaveHandler.readCoverNBT(root, mockHolder(), loaded::put, id -> ID_A.equals(id) ? DEF_A : null);

        assertEquals(1, loaded.size());
        assertTrue(loaded.containsKey(EnumFacing.EAST));
        assertEquals(88, ((PayloadCover) loaded.get(EnumFacing.EAST)).payload);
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

    private static final class PayloadCover extends CoverBase {

        int payload;

        PayloadCover(@NotNull CoverDefinition def, @NotNull CoverableView view, @NotNull EnumFacing side) {
            this(def, view, side, 0);
        }

        PayloadCover(@NotNull CoverDefinition def, @NotNull CoverableView view, @NotNull EnumFacing side,
                     int payload) {
            super(def, view, side);
            this.payload = payload;
        }

        @Override public boolean canAttach(@NotNull CoverableView c, @NotNull EnumFacing s) { return true; }
        @Override public void writeInitialSyncData(@NotNull PacketBuffer b) { b.writeInt(payload); }
        @Override public void readInitialSyncData(@NotNull PacketBuffer b) { payload = b.readInt(); }
        @Override public void writeToNBT(@NotNull NBTTagCompound nbt) { nbt.setInteger("p", payload); }
        @Override public void readFromNBT(@NotNull NBTTagCompound nbt) { payload = nbt.getInteger("p"); }
        @Override public void renderCover(@NotNull CCRenderState r, @NotNull Matrix4 t, @NotNull IVertexOperation[] o, @NotNull Cuboid6 p, @NotNull BlockRenderLayer l) {}
    }
}
