package gregtech.api.pipenet.tile;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.pipenet.tile.TileEntityPipeBaseTest.TestPipeTile;
import gregtech.api.pipenet.tile.TileEntityPipeBaseTest.TestPipeType;
import gregtech.api.pipenet.tile.TileEntityPipeBaseTest.TrackingWorld;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.when;

class TileEntityPipeBaseSyncTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void customDataUpdatesStateAndSchedulesRenderOnEveryCode() {
        TrackingWorld clientWorld = new TrackingWorld(true);
        TestPipeTile tile = new TestPipeTile();
        tile.setWorld(clientWorld);
        tile.setPos(new BlockPos(2, 4, 6));

        tile.receiveCustomData(GregtechDataCodes.UPDATE_PIPE_TYPE, varIntBuf(TestPipeType.THIN.ordinal()));
        tile.receiveCustomData(GregtechDataCodes.UPDATE_CONNECTIONS, varIntBuf(0b001100));
        tile.receiveCustomData(GregtechDataCodes.UPDATE_BLOCKED_CONNECTIONS, varIntBuf(0b000100));
        PacketBuffer colorBuf = new PacketBuffer(Unpooled.buffer());
        colorBuf.writeInt(0x112233);
        tile.receiveCustomData(GregtechDataCodes.UPDATE_INSULATION_COLOR, colorBuf);
        PacketBuffer frameBuf = new PacketBuffer(Unpooled.buffer());
        frameBuf.writeVarInt(-1);
        frameBuf.writeVarInt(-1);
        tile.receiveCustomData(GregtechDataCodes.UPDATE_FRAME_MATERIAL, frameBuf);

        assertEquals(5, clientWorld.renderCount);
        assertEquals(TestPipeType.THIN, tile.getPipeType());
        assertEquals(0b001100, tile.getConnections());
        assertEquals(0b000100, tile.getBlockedConnections());
        assertEquals(0x112233, tile.getPaintingColor());
        assertNull(tile.getFrameMaterial());
    }

    @Test
    void initialSyncAndTransferDataPreservePropertiesAndCovers() {
        TrackingWorld clientWorld = new TrackingWorld(true);
        TestPipeTile src = new TestPipeTile();
        src.setWorld(clientWorld);
        src.receiveCustomData(GregtechDataCodes.UPDATE_PIPE_TYPE, varIntBuf(TestPipeType.THIN.ordinal()));
        src.receiveCustomData(GregtechDataCodes.UPDATE_CONNECTIONS, varIntBuf(0b001010));
        src.receiveCustomData(GregtechDataCodes.UPDATE_BLOCKED_CONNECTIONS, varIntBuf(0b000010));

        PacketBuffer initial = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(initial);
        TestPipeTile synced = new TestPipeTile();
        synced.setWorld(clientWorld);
        synced.receiveInitialSyncData(initial);

        Cover cloned = Mockito.mock(Cover.class);
        Cover original = Mockito.mock(Cover.class);
        when(original.getDefinition()).thenReturn(
                new CoverDefinition(new ResourceLocation("gregtech:pipe_cov"), (d, v, s) -> cloned, ItemStack.EMPTY));
        synced.getCoverableImplementation().addCover(EnumFacing.UP, original);

        TestPipeTile copy = new TestPipeTile();
        copy.transferDataFrom(synced);
        assertEquals(TestPipeType.THIN, copy.getPipeType());
        assertEquals(0b001010, copy.getConnections());
        assertEquals(0b000010, synced.getBlockedConnections());
        assertSame(cloned, copy.getCoverableImplementation().getCoverAtSide(EnumFacing.UP));
    }

    @Test
    void visualConnectionsAndCapabilitiesHandleNeighborsAndCovers() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(true);
        TestPipeTile thick = new TestPipeTile();
        TestPipeTile thin = new TestPipeTile();
        world.putTile(new BlockPos(0, 0, 0), thick);
        world.putTile(new BlockPos(1, 0, 0), thin);
        thick.receiveCustomData(GregtechDataCodes.UPDATE_CONNECTIONS, varIntBuf(1 << EnumFacing.EAST.getIndex()));
        thin.receiveCustomData(GregtechDataCodes.UPDATE_PIPE_TYPE, varIntBuf(TestPipeType.THIN.ordinal()));
        thin.receiveCustomData(GregtechDataCodes.UPDATE_CONNECTIONS, varIntBuf(1 << EnumFacing.WEST.getIndex()));
        thick.getCoverableImplementation().addCover(EnumFacing.EAST, Mockito.mock(Cover.class));

        int expectedVisual = (1 << EnumFacing.EAST.getIndex()) |
                (1 << (EnumFacing.EAST.getIndex() + 6)) |
                (1 << (EnumFacing.EAST.getIndex() + 12));
        assertEquals(expectedVisual, thick.getVisualConnections());
        assertNull(thick.getCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER, EnumFacing.EAST));
        assertFalse(thick.hasCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER, EnumFacing.EAST));
    }

    private static PacketBuffer varIntBuf(int value) {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeVarInt(value);
        return buf;
    }
}
