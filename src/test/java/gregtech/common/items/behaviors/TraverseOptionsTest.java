package gregtech.common.items.behaviors;

import gregtech.common.items.behaviors.PipeOperationWalkerTest.StubPipe;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TraverseOptionsTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void coloringMap_containsOnlyDefaultAndSixteenDyeColors() {
        assertEquals(17, TraverseOptions.COLORING.size());
        assertNotNull(TraverseOptions.COLORING.get(-1));
        for (int i = 0; i < EnumDyeColor.values().length; i++) {
            assertNotNull(TraverseOptions.COLORING.get(i));
        }
        assertNull(TraverseOptions.COLORING.get(EnumDyeColor.values().length));
    }

    @Test
    void coloringOperate_appliesDefaultAndSpecificDyeColor() {
        StubPipe self = new StubPipe(BlockPos.ORIGIN);
        StubPipe other = new StubPipe(new BlockPos(1, 0, 0));

        TraverseOptions.COLORING.get(-1).operate(EnumFacing.EAST, self, other, false);
        assertEquals(0x112233, self.getPaintingColor());
        assertEquals(0x112233, other.getPaintingColor());

        TraverseOptions.COLORING.get(EnumDyeColor.WHITE.ordinal()).operate(EnumFacing.EAST, self, other, false);
        assertEquals(EnumDyeColor.WHITE.colorValue, self.getPaintingColor());
        assertEquals(EnumDyeColor.WHITE.colorValue, other.getPaintingColor());
    }

    @Test
    void connectedModes_findSingleNeighborAndStopAtJunction() {
        StubPipe pipe = new StubPipe(BlockPos.ORIGIN);
        pipe.setConnection(EnumFacing.EAST, true, false);
        pipe.setConnection(EnumFacing.WEST, true, false);
        assertEquals(Collections.singletonList(EnumFacing.EAST),
                TraverseOptions.DISCONNECTING.findNext(EnumFacing.WEST, pipe));

        pipe.setConnection(EnumFacing.NORTH, true, false);
        List<EnumFacing> branch = TraverseOptions.DISCONNECTING.findNext(EnumFacing.WEST, pipe);
        assertTrue(branch.isEmpty());
        assertEquals(2, TraverseOptions.COLORING.get(0).findNext(EnumFacing.WEST, pipe).size());
    }

    @Test
    void connectingMode_findsOnlyUnconnectedSingleCandidate() {
        StubPipe self = new StubPipe(BlockPos.ORIGIN);
        StubPipe candA = new StubPipe(new BlockPos(1, 0, 0));
        StubPipe candB = new StubPipe(new BlockPos(0, 0, 1));
        assertTrue(TraverseOptions.CONNECTING.findNext(EnumFacing.WEST, self).isEmpty());

        self.link(EnumFacing.EAST, candA);
        assertEquals(Collections.singletonList(EnumFacing.EAST),
                TraverseOptions.CONNECTING.findNext(EnumFacing.WEST, self));

        self.link(EnumFacing.SOUTH, candB);
        assertTrue(TraverseOptions.CONNECTING.findNext(EnumFacing.WEST, self).isEmpty());
    }

    @Test
    void pipeOperators_toggleConnectionAndBlockedFaceRespectingReverse() {
        StubPipe self = new StubPipe(BlockPos.ORIGIN);
        StubPipe other = new StubPipe(new BlockPos(1, 0, 0));

        TraverseOptions.CONNECTING.operate(EnumFacing.EAST, self, other, false);
        assertTrue(self.isConnected(EnumFacing.EAST));
        TraverseOptions.DISCONNECTING.operate(EnumFacing.EAST, self, other, false);
        assertFalse(self.isConnected(EnumFacing.EAST));

        TraverseOptions.BLOCKING.operate(EnumFacing.EAST, self, other, false);
        assertTrue(self.isFaceBlocked(EnumFacing.EAST));
        TraverseOptions.BLOCKING.operate(EnumFacing.EAST, self, other, true);
        assertTrue(other.isFaceBlocked(EnumFacing.WEST));

        TraverseOptions.UNBLOCKING.operate(EnumFacing.EAST, self, other, false);
        assertFalse(self.isFaceBlocked(EnumFacing.EAST));
        TraverseOptions.UNBLOCKING.operate(EnumFacing.EAST, self, other, true);
        assertFalse(other.isFaceBlocked(EnumFacing.WEST));
    }
}
