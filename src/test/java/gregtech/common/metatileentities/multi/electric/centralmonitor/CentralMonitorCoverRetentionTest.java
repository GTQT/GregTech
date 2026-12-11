package gregtech.common.metatileentities.multi.electric.centralmonitor;

import gregtech.api.util.FacingPos;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class CentralMonitorCoverRetentionTest {

    @Test
    void collectLoadedCoversFiltersUnloadedNullEntriesAndSetModeGuardsNullCover() {
        FacingPos unloaded = new FacingPos(new BlockPos(32, 64, 0), EnumFacing.NORTH);
        FacingPos loaded = new FacingPos(new BlockPos(0, 64, 0), EnumFacing.UP);
        CoverDigitalInterface loadedCover = mock(CoverDigitalInterface.class);

        List<CoverDigitalInterface> covers = MetaTileEntityMonitorScreen.collectLoadedCovers(
                Arrays.asList(unloaded, loaded), pos -> pos.equals(loaded) ? loadedCover : null);
        assertEquals(1, covers.size());
        assertSame(loadedCover, covers.get(0));

        MetaTileEntityMonitorScreen screen = new MetaTileEntityMonitorScreen(
                new ResourceLocation("gregtech", "monitor_screen_test"));
        screen.setMode(unloaded, CoverDigitalInterface.MODE.FLUID);
        assertEquals(unloaded, screen.coverPos);
        assertEquals(CoverDigitalInterface.MODE.FLUID, screen.mode);
    }

    @Test
    void retainUnloadedCoversPreservesUnloadedCoverOrSourceCableWhileDroppingLoadedRemovedCovers() {
        FacingPos unloadedCover = new FacingPos(new BlockPos(32, 64, 0), EnumFacing.NORTH);
        FacingPos unloadedCableCover = new FacingPos(new BlockPos(15, 64, 0), EnumFacing.EAST);
        FacingPos loadedRemoved = new FacingPos(new BlockPos(2, 64, 2), EnumFacing.WEST);
        FacingPos stillPresent = new FacingPos(new BlockPos(4, 64, 4), EnumFacing.SOUTH);

        Set<FacingPos> existing = new HashSet<>(
                Arrays.asList(unloadedCover, unloadedCableCover, loadedRemoved, stillPresent));
        Set<FacingPos> rebuilt = new HashSet<>(Collections.singletonList(stillPresent));
        Set<BlockPos> loadedBlocks = new HashSet<>(Arrays.asList(
                unloadedCableCover.getPos(), loadedRemoved.getPos(), loadedRemoved.getPos().offset(EnumFacing.WEST),
                stillPresent.getPos(), stillPresent.getPos().offset(EnumFacing.SOUTH)));

        MetaTileEntityCentralMonitor.retainUnloadedCovers(existing, rebuilt, loadedBlocks::contains);

        assertTrue(rebuilt.contains(unloadedCover));
        assertTrue(rebuilt.contains(unloadedCableCover));
        assertTrue(rebuilt.contains(stillPresent));
        assertFalse(rebuilt.contains(loadedRemoved));
    }
}
