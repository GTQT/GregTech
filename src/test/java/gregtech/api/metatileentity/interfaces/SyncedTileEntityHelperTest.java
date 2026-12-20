package gregtech.api.metatileentity.interfaces;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverableView;

import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SyncedTileEntityHelperTest {

    @AfterEach
    void cleanup() {
        ISyncedTileEntity.reset();
    }

    @Test
    void writeCustomDataDefaultUsesNoOpConsumer() {
        int[] capturedCode = new int[1];
        Consumer<?>[] capturedWriter = new Consumer<?>[1];
        ISyncedTileEntity synced = new ISyncedTileEntity() {
            @Override public void writeInitialSyncData(@NotNull PacketBuffer buf) {}
            @Override public void receiveInitialSyncData(@NotNull PacketBuffer buf) {}
            @Override public void receiveCustomData(int d, @NotNull PacketBuffer buf) {}
            @Override public void writeCustomData(int d, @NotNull Consumer<@NotNull PacketBuffer> w) {
                capturedCode[0] = d;
                capturedWriter[0] = w;
            }
        };

        synced.writeCustomData(42);
        assertEquals(42, capturedCode[0]);
        assertSame(ISyncedTileEntity.NO_OP, capturedWriter[0]);
    }

    @Test
    void stringifyHandlesNullPlainTileEntityCoverableViewAndCover() {
        assertEquals("null", ISyncedTileEntity.stringify(null));
        assertEquals("String", ISyncedTileEntity.stringify("abc"));

        TileEntity te = new TileEntity() {};
        te.setPos(new BlockPos(1, 2, 3));
        assertTrue(ISyncedTileEntity.stringify(te).contains("@ {1X, 2Y, 3Z}"));

        CoverableView view = mock(CoverableView.class);
        when(view.getPos()).thenReturn(new BlockPos(4, 5, 6));
        assertTrue(ISyncedTileEntity.stringify(view).contains("@ {4X, 5Y, 6Z}"));

        IGregTechTileEntity emptyHolder = mock(IGregTechTileEntity.class);
        when(emptyHolder.getMetaTileEntity()).thenReturn(null);
        assertTrue(ISyncedTileEntity.stringify(emptyHolder).contains("IGregTechTileEntity"));

        Cover cover = mock(Cover.class);
        when(cover.getPos()).thenReturn(new BlockPos(7, 8, 9));
        when(cover.getAttachedSide()).thenReturn(EnumFacing.UP);
        String coverText = ISyncedTileEntity.stringify(cover);
        assertTrue(coverText.contains("[side=up]"));
        assertTrue(coverText.contains("@ {7X, 8Y, 9Z}"));
    }

    @Test
    void addCodeTrackGetCodePathCheckDataAndResetManageState() {
        ISyncedTileEntity.track("origin");
        assertEquals("origin", ISyncedTileEntity.tracked.get());
        assertEquals("", ISyncedTileEntity.getCodePath());

        ISyncedTileEntity.addCode(GregtechDataCodes.UPDATE_ACTIVE, "a");
        ISyncedTileEntity.addCode(GregtechDataCodes.UPDATE_OUTPUT_FACING, "b");
        assertEquals(GregtechDataCodes.getNameFor(GregtechDataCodes.UPDATE_ACTIVE) + " > "
                + GregtechDataCodes.getNameFor(GregtechDataCodes.UPDATE_OUTPUT_FACING),
                ISyncedTileEntity.getCodePath());
        assertEquals("b", ISyncedTileEntity.tracked.get());

        ISyncedTileEntity.checkData(Unpooled.wrappedBuffer(new byte[] { 1, 2 }));
        assertTrue(ISyncedTileEntity.datacodes.isEmpty());
        assertNull(ISyncedTileEntity.tracked.get());

        ISyncedTileEntity.checkData(Unpooled.wrappedBuffer(new byte[] { 3 }));
        assertTrue(ISyncedTileEntity.datacodes.isEmpty());
        ISyncedTileEntity.checkData(Unpooled.buffer());
        assertTrue(ISyncedTileEntity.datacodes.isEmpty());
    }
}
