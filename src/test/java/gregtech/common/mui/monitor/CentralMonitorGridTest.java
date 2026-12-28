package gregtech.common.mui.monitor;

import net.minecraft.network.PacketBuffer;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CentralMonitorGridTest {

    @Test
    void allLegalGridsFitAndHitTheSameCellAsDrawn() {
        CentralMonitorGrid grid = new CentralMonitorGrid();
        for (int width = 3; width <= 14; width++) {
            for (int height = 2; height <= 9; height++) {
                grid.resize(width, height, true, 3);
                int size = grid.cellSize();
                assertTrue(size >= 11);
                assertEquals(width * height, grid.size());
                assertTrue(grid.left() >= 0 && grid.left() + width * size <= CentralMonitorGrid.VIEW_WIDTH);
                assertTrue(grid.top() >= 0 && grid.top() + height * size <= CentralMonitorGrid.VIEW_HEIGHT);
                for (int index = 0; index < grid.size(); index++) {
                    int x = grid.left() + grid.column(index) * size;
                    int y = grid.top() + grid.row(index) * size;
                    assertEquals(index, grid.cellAt(x, y));
                    assertEquals(index, grid.cellAt(x + size - 1, y + size - 1));
                }
                assertEquals(-1, grid.cellAt(grid.left() - 1, grid.top()));
                assertEquals(-1, grid.cellAt(grid.left(), grid.top() + height * size));
            }
        }
    }

    @Test
    void openingChecksPresenceAndGenerationAndResolvesCurrentCell() {
        CentralMonitorGrid grid = new CentralMonitorGrid();
        grid.resize(3, 2, true, 8);
        String[][] screens = { null, {}, { null, "first" } };
        int index = 5;
        assertFalse(grid.accepts(index, 8, 3, 2));
        assertTrue(grid.set(index, true, 0));
        assertTrue(grid.accepts(index, 8, 3, 2));
        assertFalse(grid.accepts(index, 7, 3, 2));
        assertFalse(grid.accepts(index, 8, 4, 2));
        assertFalse(grid.accepts(6, 8, 3, 2));
        assertEquals("first", CentralMonitorGrid.cell(screens, grid.column(index), grid.row(index)));
        screens[2][1] = "second";
        assertEquals("second", CentralMonitorGrid.cell(screens, grid.column(index), grid.row(index)));
        assertNull(CentralMonitorGrid.cell(screens, 0, 0));
        assertNull(CentralMonitorGrid.cell(screens, 1, 1));
        assertNull(CentralMonitorGrid.cell(screens, -1, 1));
        assertNull(CentralMonitorGrid.cell(screens, 3, 0));
    }

    @Test
    void snapshotsTrackPowerColorAndStructureChangesOnOneSession() {
        CentralMonitorGrid server = new CentralMonitorGrid();
        CentralMonitorGrid client = new CentralMonitorGrid();
        assertTrue(server.resize(14, 9, false, 6));
        server.set(125, true, 0x80443322);
        transfer(server, client);
        assertFalse(client.active());
        assertEquals(-1, client.cellAt(client.left(), client.top()));
        assertTrue(server.resize(14, 9, true, 6));
        assertFalse(server.resize(14, 9, true, 6));
        assertFalse(server.set(125, true, 0x80443322));
        transfer(server, client);
        assertTrue(client.active());
        assertTrue(client.accepts(125, 6, 14, 9));
        assertEquals(0x80443322, client.color(125));
        assertTrue(server.set(125, true, 0));
        assertTrue(server.resize(14, 9, true, 7));
        transfer(server, client);
        assertEquals(0, client.color(125));
        assertFalse(client.accepts(125, 6, 14, 9));
        assertTrue(client.accepts(125, 7, 14, 9));
        server.resize(0, 0, false, 7);
        transfer(server, client);
        assertFalse(client.active());
        assertEquals(0, client.size());
    }

    @Test
    void malformedSnapshotsCannotReplaceVisibleGrid() {
        CentralMonitorGrid grid = new CentralMonitorGrid();
        grid.resize(3, 2, true, 11);
        grid.set(0, true, 0x7F123456);
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            for (int width : new int[] { 0, 2, 14, 15, 255 }) {
                packet.clear();
                packet.writeLong(12);
                packet.writeBoolean(true);
                packet.writeByte(width);
                packet.writeByte(9);
                grid.read(packet);
                assertTrue(grid.accepts(0, 11, 3, 2));
                assertEquals(0x7F123456, grid.color(0));
            }
        } finally {
            packet.release();
        }
    }

    private static void transfer(CentralMonitorGrid from, CentralMonitorGrid to) {
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            from.write(packet);
            to.read(packet);
            assertEquals(0, packet.readableBytes());
        } finally {
            packet.release();
        }
    }
}
