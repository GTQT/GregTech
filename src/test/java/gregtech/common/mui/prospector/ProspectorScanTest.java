package gregtech.common.mui.prospector;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.ElectricItem;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProspectorScanTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void bothPlayerTickPhasesConsumeAndAdvanceOnlyOnce() {
        ProspectorGrid grid = new ProspectorGrid(5, -0.5, 17);
        List<Integer> chunks = new ArrayList<>();
        ProspectorScan scan = new ProspectorScan(grid, GTValues.LuV, chunks::add);
        ElectricItem battery = new ElectricItem(new ItemStack(Items.COMPASS), 5000, GTValues.LuV, true, false);
        battery.setCharge(5000);
        assertTrue(scan.tick(10, false, battery));
        assertTrue(scan.tick(10, false, battery));
        assertEquals(2952, battery.getCharge());
        assertTrue(scan.tick(11, false, battery));
        assertTrue(scan.tick(11, false, battery));
        assertFalse(scan.tick(12, false, battery));
        assertFalse(scan.tick(12, false, battery));
        assertEquals(904, battery.getCharge());
        assertEquals(Arrays.asList(0, 1), chunks);
    }

    @Test
    void finishedMapStillConsumesEnergyButCreativeNeedsNoBattery() {
        ProspectorGrid grid = new ProspectorGrid(6, 0, 0);
        List<Integer> chunks = new ArrayList<>();
        ProspectorScan scan = new ProspectorScan(grid, GTValues.ZPM, chunks::add);
        for (int tick = 0; tick < 169; tick++) assertTrue(scan.tick(tick, true, null));
        ElectricItem battery = new ElectricItem(new ItemStack(Items.COMPASS), 8192, GTValues.ZPM, true, false);
        battery.setCharge(8192);
        assertTrue(scan.tick(169, false, battery));
        assertTrue(scan.tick(169, false, battery));
        assertEquals(0, battery.getCharge());
        assertFalse(scan.tick(170, false, battery));
        assertEquals(169, chunks.size());
        assertEquals(168, chunks.get(168).intValue());
    }

    @Test
    void tierCostsAndRowMajorChunksStayCenteredOnOpeningBlock() {
        assertEquals(2048, ProspectorScan.cost(GTValues.LuV));
        assertEquals(8192, ProspectorScan.cost(GTValues.ZPM));
        assertEquals(32768, ProspectorScan.cost(GTValues.UV));
        for (int radius = 5; radius <= 7; radius++) {
            ProspectorGrid grid = new ProspectorGrid(radius, -16.1, -0.1);
            int side = radius * 2 + 1;
            assertEquals(side, grid.side);
            assertEquals(side * 16, grid.pixels);
            assertEquals(-2, grid.originChunkX);
            assertEquals(-1, grid.originChunkZ);
            assertEquals(radius * 16 + 15, grid.pixelX(grid.blockX));
            assertEquals(radius * 16 + 15, grid.pixelZ(grid.blockZ));
            for (int i = 0; i < side * side; i++) {
                assertEquals(-2 - radius + i % side, grid.chunkX(i));
                assertEquals(-1 - radius + i / side, grid.chunkZ(i));
                assertEquals(i, grid.index(grid.chunkX(i), grid.chunkZ(i)));
            }
            assertEquals(-1, grid.index(-2 - radius - 1, -1));
            assertEquals(-1, grid.index(-2, -1 + radius + 1));
        }
    }

    @Test
    void scaledMousePositionsCoverEveryChunkAndRejectOutsideEdges() {
        int[] sizes = { 176, 208, 240 };
        for (int r = 5; r <= 7; r++) {
            ProspectorGrid grid = new ProspectorGrid(r, 1.1, -16.01);
            assertEquals(sizes[r - 5], grid.pixels);
            assertEquals(16 * r + 1, grid.pixelX(grid.blockX));
            assertEquals(16 * r + 15, grid.pixelZ(grid.blockZ));
            assertEquals(-1, grid.indexAt(-1, 0));
            assertEquals(-1, grid.indexAt(0, 176));
            assertEquals(-1, grid.indexAt(176, 175));
            assertEquals(0, grid.indexAt(0, 0));
            assertEquals(grid.side * grid.side - 1, grid.indexAt(175, 175));
            for (int i = 0; i < grid.side * grid.side; i++) {
                int x = (int) Math.ceil((i % grid.side) * 176.0 / grid.side);
                int z = (int) Math.ceil((i / grid.side) * 176.0 / grid.side);
                assertEquals(i, grid.indexAt(x, z));
                if (x > 0) assertEquals(i - 1, grid.indexAt(x - 1, z));
                if (z > 0) assertEquals(i - grid.side, grid.indexAt(x, z - 1));
            }
        }
    }
}
