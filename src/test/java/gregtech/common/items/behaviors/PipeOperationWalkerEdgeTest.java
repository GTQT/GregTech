package gregtech.common.items.behaviors;

import gregtech.api.pipenet.tile.IPipeTile;
import gregtech.common.items.behaviors.PipeOperationWalkerTest.StubPipe;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.init.Bootstrap;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeOperationWalkerEdgeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void collectPipeNet_returnsZeroWhenSourcePosIsNull() {
        StubPipe root = new StubPipe(BlockPos.ORIGIN);
        ITraverseOption noop = new ITraverseOption() {
            @Override
            public List<EnumFacing> findNext(EnumFacing from, IPipeTile<?, ?> pipe) {
                return new ArrayList<>(Collections.singletonList(EnumFacing.EAST));
            }

            @Override
            public void operate(EnumFacing from, IPipeTile<?, ?> s, IPipeTile<?, ?> o, boolean r) {
                throw new AssertionError("Should not operate when sourcePos is null");
            }
        };
        assertEquals(0, PipeOperationWalker.collectPipeNet(null, null, root, EnumFacing.EAST, noop, 5));
    }

    @Test
    void checkCurrent_skipsNonMatchingNeighborAndDuplicateFacings() {
        StubPipe a = new StubPipe(new BlockPos(0, 0, 0));
        StubPipe b = new StubPipe(new BlockPos(1, 0, 0));
        a.neighbors.put(EnumFacing.NORTH, new TileEntity() {});
        a.link(EnumFacing.EAST, b);
        List<BlockPos> targets = new ArrayList<>();
        ITraverseOption option = new ITraverseOption() {
            @Override
            public List<EnumFacing> findNext(EnumFacing from, IPipeTile<?, ?> pipe) {
                return new ArrayList<>(Arrays.asList(EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.EAST));
            }

            @Override
            public void operate(EnumFacing from, IPipeTile<?, ?> s, IPipeTile<?, ?> o, boolean r) {
                targets.add(o.getPipePos());
            }
        };
        int walked = PipeOperationWalker.collectPipeNet(new HeadlessServerWorld(), BlockPos.ORIGIN, a,
                EnumFacing.EAST, option, 10);
        assertEquals(1, walked);
        assertEquals(Collections.singletonList(b.getPipePos()), targets);
    }

    @Test
    void step_branchesSubWalkersAndPropagatesReverseFlagWithoutRootDirection() {
        StubPipe a = new StubPipe(new BlockPos(0, 0, 0));
        StubPipe b = new StubPipe(new BlockPos(1, 0, 0));
        StubPipe c = new StubPipe(new BlockPos(-1, 0, 0));
        StubPipe d = new StubPipe(new BlockPos(2, 0, 0));
        StubPipe e = new StubPipe(new BlockPos(1, 1, 0));
        StubPipe f = new StubPipe(new BlockPos(-2, 0, 0));
        StubPipe g = new StubPipe(new BlockPos(-1, -1, 0));
        a.link(EnumFacing.EAST, b).link(EnumFacing.WEST, c);
        b.link(EnumFacing.EAST, d).link(EnumFacing.UP, e);
        c.link(EnumFacing.WEST, f).link(EnumFacing.DOWN, g);
        Map<BlockPos, Boolean> reverseByTarget = new HashMap<>();
        ITraverseOption option = neighborTraverseOption(reverseByTarget);
        PipeOperationWalker.collectPipeNet(new HeadlessServerWorld(), BlockPos.ORIGIN, a, EnumFacing.EAST, option, 10);
        assertEquals(6, reverseByTarget.size());
        assertFalse(reverseByTarget.get(b.getPipePos()));
        assertTrue(reverseByTarget.get(c.getPipePos()));
        assertFalse(reverseByTarget.get(d.getPipePos()));
        assertFalse(reverseByTarget.get(e.getPipePos()));
        assertTrue(reverseByTarget.get(f.getPipePos()));
        assertTrue(reverseByTarget.get(g.getPipePos()));
    }

    private static ITraverseOption neighborTraverseOption(Map<BlockPos, Boolean> reverseByTarget) {
        return new ITraverseOption() {
            @Override
            public List<EnumFacing> findNext(EnumFacing from, IPipeTile<?, ?> pipe) {
                List<EnumFacing> sides = new ArrayList<>();
                for (EnumFacing side : EnumFacing.VALUES) {
                    if (pipe.getNeighbor(side) != null) sides.add(side);
                }
                return sides;
            }

            @Override
            public void operate(EnumFacing from, IPipeTile<?, ?> s, IPipeTile<?, ?> o, boolean reverse) {
                reverseByTarget.put(o.getPipePos(), reverse);
            }
        };
    }
}
