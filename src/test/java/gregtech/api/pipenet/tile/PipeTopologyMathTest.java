package gregtech.api.pipenet.tile;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeTopologyMathTest {

    @Test
    void connectionCountsSideBitsAndBlockedMasksMatchEveryFacing() {
        assertEquals(0, PipeTopologyMath.countConnections(0));
        assertEquals(0, PipeTopologyMath.countConnections(-1));
        assertEquals(6, PipeTopologyMath.countConnections(PipeTopologyMath.ALL_CONNECTIONS_MASK));
        assertEquals(3, PipeTopologyMath.countConnections(0b010101));
        assertTrue(PipeTopologyMath.isFaceBlocked(0, null));
        assertEquals(0, PipeTopologyMath.effectiveBlockedConnections(0x3F, false));
        assertEquals(0x15, PipeTopologyMath.effectiveBlockedConnections(0x15, true));

        for (EnumFacing side : EnumFacing.VALUES) {
            int setMask = PipeTopologyMath.withSideBit(0, side, true);
            assertEquals(1, PipeTopologyMath.countConnections(setMask));
            assertEquals(0, PipeTopologyMath.withSideBit(setMask, side, false));
            for (EnumFacing check : EnumFacing.VALUES) {
                assertEquals(check == side, PipeTopologyMath.isSideConnected(setMask, check));
                assertEquals(check == side, PipeTopologyMath.isFaceBlocked(setMask, check));
            }
        }
    }

    @Test
    void paintingColorResolutionAndCableMarkHandleUnpaintedBlackAndRgb() {
        assertFalse(PipeTopologyMath.isPainted(PipeTopologyMath.UNPAINTED_COLOR));
        assertTrue(PipeTopologyMath.isPainted(0));
        assertTrue(PipeTopologyMath.isPainted(0x123456));

        assertEquals(0xABCDEF, PipeTopologyMath.resolvePaintingColor(-1, 0xABCDEF));
        assertEquals(0, PipeTopologyMath.resolvePaintingColor(0, 0xABCDEF));
        assertEquals(0xFF0000, PipeTopologyMath.resolvePaintingColor(0xFF0000, 0xABCDEF));

        assertEquals(0, PipeTopologyMath.computeCableMark(-1));
        assertEquals(0, PipeTopologyMath.computeCableMark(0));
        assertEquals(0x00FF00, PipeTopologyMath.computeCableMark(0x00FF00));
    }

    @Test
    void pipeTypeCompatibilityAndNeighborSyncCoverAllBooleanCases() {
        assertTrue(PipeTopologyMath.canConnectPipeTypes(false, String.class, Integer.class));
        assertTrue(PipeTopologyMath.canConnectPipeTypes(true, String.class, null));
        assertTrue(PipeTopologyMath.canConnectPipeTypes(true, String.class, String.class));
        assertFalse(PipeTopologyMath.canConnectPipeTypes(true, String.class, Integer.class));

        assertFalse(PipeTopologyMath.shouldSyncNeighborConnection(false, false, false));
        assertFalse(PipeTopologyMath.shouldSyncNeighborConnection(false, false, true));
        assertFalse(PipeTopologyMath.shouldSyncNeighborConnection(true, true, false));
        assertFalse(PipeTopologyMath.shouldSyncNeighborConnection(true, true, true));
        assertTrue(PipeTopologyMath.shouldSyncNeighborConnection(true, false, false));
        assertTrue(PipeTopologyMath.shouldSyncNeighborConnection(true, false, true));
        assertTrue(PipeTopologyMath.shouldSyncNeighborConnection(false, true, false));
        assertFalse(PipeTopologyMath.shouldSyncNeighborConnection(false, true, true));
    }

    @Test
    void visualConnectionsEncodeThinnerNeighborsAndCoversOnlyForConnectedSides() {
        assertFalse(PipeTopologyMath.isThinnerConnectedNeighbor(false, 0.25F, 0.5F));
        assertTrue(PipeTopologyMath.isThinnerConnectedNeighbor(true, 0.25F, 0.5F));
        assertFalse(PipeTopologyMath.isThinnerConnectedNeighbor(true, 0.5F, 0.5F));
        assertFalse(PipeTopologyMath.isThinnerConnectedNeighbor(true, 0.75F, 0.5F));

        for (EnumFacing side : EnumFacing.VALUES) {
            int bit = 1 << side.getIndex();
            int expectedBoth = bit | (1 << (side.getIndex() + 6)) | (1 << (side.getIndex() + 12));
            assertEquals(expectedBoth, PipeTopologyMath.computeVisualConnections(bit, bit, bit));
            assertEquals(bit | (1 << (side.getIndex() + 6)), PipeTopologyMath.computeVisualConnections(bit, bit, 0));
            assertEquals(bit | (1 << (side.getIndex() + 12)), PipeTopologyMath.computeVisualConnections(bit, 0, bit));
            assertEquals(0, PipeTopologyMath.computeVisualConnections(0, bit, bit));
        }
    }

    @Test
    void resolvePipeCapabilityAppliesFaceConnectionAndCoverPrecedence() {
        Object pipeCap = new Object();
        Object coverCap = new Object();

        assertSame(pipeCap, PipeTopologyMath.resolvePipeCapability(null, false, false, pipeCap, null));
        assertSame(pipeCap, PipeTopologyMath.resolvePipeCapability(EnumFacing.UP, true, false, pipeCap, null));
        assertNull(PipeTopologyMath.resolvePipeCapability(EnumFacing.UP, false, false, pipeCap, null));

        assertSame(pipeCap, PipeTopologyMath.resolvePipeCapability(EnumFacing.UP, true, true, pipeCap, pipeCap));
        assertNull(PipeTopologyMath.resolvePipeCapability(EnumFacing.UP, false, true, pipeCap, pipeCap));
        assertSame(coverCap, PipeTopologyMath.resolvePipeCapability(EnumFacing.UP, false, true, pipeCap, coverCap));
        assertNull(PipeTopologyMath.resolvePipeCapability(EnumFacing.UP, true, true, pipeCap, null));
    }

    @Test
    void nbtConnectionsMigrationFrameIdsPlateThicknessAndRedstoneRules() {
        NBTTagCompound modern = new NBTTagCompound();
        modern.setInteger("Connections", 0b001010);
        NBTTagCompound legacyMap = new NBTTagCompound();
        legacyMap.setInteger("pipe", 0b000011);
        legacyMap.setInteger("cover", 0b010100);
        modern.setTag("BlockedConnectionsMap", legacyMap);
        assertEquals(0b001010, PipeTopologyMath.readConnectionsFromNBT(modern, 0x3F));

        NBTTagCompound legacyOnly = new NBTTagCompound();
        legacyOnly.setTag("BlockedConnectionsMap", legacyMap);
        assertEquals(0b010111, PipeTopologyMath.readConnectionsFromNBT(legacyOnly, 0));
        assertEquals(0b100001, PipeTopologyMath.readConnectionsFromNBT(new NBTTagCompound(), 0b100001));

        assertTrue(PipeTopologyMath.hasValidFrameMaterialIds(0, 0));
        assertFalse(PipeTopologyMath.hasValidFrameMaterialIds(-1, 0));
        assertFalse(PipeTopologyMath.hasValidFrameMaterialIds(0, -1));

        assertEquals(0.0, PipeTopologyMath.computeCoverPlateThickness(1.0F), 1e-6);
        assertEquals(0.0, PipeTopologyMath.computeCoverPlateThickness(1.25F), 1e-6);
        assertEquals(0.125, PipeTopologyMath.computeCoverPlateThickness(0.5F), 1e-6);
        assertEquals(0.125, PipeTopologyMath.computeCoverPlateThickness(0.75F), 1e-6);
        assertEquals(0.0625, PipeTopologyMath.computeCoverPlateThickness(0.875F), 1e-6);

        assertEquals(0, PipeTopologyMath.resolveInputRedstoneSignal(11, true, false));
        assertEquals(11, PipeTopologyMath.resolveInputRedstoneSignal(11, true, true));
        assertEquals(11, PipeTopologyMath.resolveInputRedstoneSignal(11, false, false));
        assertEquals(11, PipeTopologyMath.resolveInputRedstoneSignal(11, false, true));
    }
}
