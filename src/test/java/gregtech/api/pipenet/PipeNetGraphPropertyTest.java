package gregtech.api.pipenet;

import gregtech.api.pipenet.TestWorldPipeNet.TestPipeNet;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipeNetGraphPropertyTest {

    private static final BlockPos[] GRID = buildGrid();

    @Property(tries = 40)
    void randomGraphMutationsPreserveConnectedComponentsChunksAndNbt(
            @ForAll("ops") @Size(min = 1, max = 35) List<Op> ops) {
        TestWorldPipeNet worldNet = new TestWorldPipeNet();
        Map<BlockPos, RefNode> model = new HashMap<>();
        for (Op op : ops) {
            applyOp(worldNet, model, op);
            assertInvariants(worldNet, model);
        }
        NBTTagCompound saved = worldNet.writeToNBT(new NBTTagCompound());
        TestWorldPipeNet restored = new TestWorldPipeNet();
        restored.readFromNBT(saved);
        assertInvariants(restored, model);
    }

    @Provide
    Arbitrary<List<Op>> ops() {
        Arbitrary<Integer> kind = Arbitraries.integers().between(0, 5);
        Arbitrary<Integer> posIdx = Arbitraries.integers().between(0, GRID.length - 1);
        Arbitrary<EnumFacing> face = Arbitraries.of(EnumFacing.VALUES);
        Arbitrary<Integer> mark = Arbitraries.integers().between(0, 3);
        Arbitrary<Integer> mask = Arbitraries.integers().between(0, 0x3F);
        Arbitrary<Boolean> flag = Arbitraries.of(true, false);
        Arbitrary<Op> single = Combinators.combine(kind, posIdx, face, mark, mask, flag).as(Op::new);
        return single.list().ofMinSize(1).ofMaxSize(35);
    }

    private static void applyOp(TestWorldPipeNet worldNet, Map<BlockPos, RefNode> model, Op op) {
        BlockPos pos = GRID[op.posIdx];
        if (op.kind <= 1 && !model.containsKey(pos)) {
            String data = (op.posIdx & 1) == 0 ? "cu" : "al";
            worldNet.addNode(pos, data, op.mark, op.mask, op.flag);
            model.put(pos, new RefNode(data, op.mask, op.mark, op.flag));
        } else if (op.kind == 2 && model.containsKey(pos)) {
            worldNet.removeNode(pos);
            model.remove(pos);
        } else if (op.kind == 3 && model.containsKey(pos)) {
            worldNet.updateBlockedConnections(pos, op.face, op.flag);
            RefNode node = model.get(pos);
            int bit = 1 << op.face.getIndex();
            node.open = op.flag ? (node.open & ~bit) : (node.open | bit);
        } else if (op.kind == 4 && model.containsKey(pos)) {
            worldNet.updateMark(pos, op.mark);
            model.get(pos).mark = op.mark;
        } else if (op.kind == 5 && model.containsKey(pos)) {
            TestPipeNet net = worldNet.getNetFromPos(pos);
            RefNode node = model.get(pos);
            assertEquals(node.active != op.flag, net.markNodeAsActive(pos, op.flag));
            node.active = op.flag;
        }
    }

    private static void assertInvariants(TestWorldPipeNet worldNet, Map<BlockPos, RefNode> model) {
        for (BlockPos pos : GRID) {
            RefNode expected = model.get(pos);
            TestPipeNet net = worldNet.getNetFromPos(pos);
            if (expected == null) {
                assertNull(net);
                continue;
            }
            assertNotNull(net);
            Node<String> actual = net.getNodeAt(pos);
            assertNotNull(actual);
            assertEquals(expected.data, actual.data);
            assertEquals(expected.open, actual.openConnections);
            assertEquals(expected.mark, actual.mark);
            assertEquals(expected.active, actual.isActive);
        }
        assertChunkIndex(worldNet);
        assertConnectedComponents(worldNet, model);
    }

    private static void assertChunkIndex(TestWorldPipeNet worldNet) {
        Map<ChunkPos, Set<TestPipeNet>> expectedByChunk = new HashMap<>();
        for (TestPipeNet net : worldNet.nets()) {
            assertTrue(net.isValid());
            assertFalse(net.getAllNodes().isEmpty());
            Set<ChunkPos> expectedChunks = new HashSet<>();
            for (BlockPos pos : net.getAllNodes().keySet()) {
                expectedChunks.add(new ChunkPos(pos));
            }
            assertEquals(expectedChunks, net.getContainedChunks());
            for (ChunkPos chunk : expectedChunks) {
                expectedByChunk.computeIfAbsent(chunk, k -> Collections.newSetFromMap(new IdentityHashMap<>())).add(net);
            }
        }
        assertEquals(expectedByChunk.keySet(), worldNet.chunkIndex().keySet());
        for (Map.Entry<ChunkPos, List<TestPipeNet>> entry : worldNet.chunkIndex().entrySet()) {
            Set<TestPipeNet> actual = Collections.newSetFromMap(new IdentityHashMap<>());
            actual.addAll(entry.getValue());
            assertEquals(entry.getValue().size(), actual.size());
            assertEquals(expectedByChunk.get(entry.getKey()), actual);
        }
    }

    private static void assertConnectedComponents(TestWorldPipeNet worldNet, Map<BlockPos, RefNode> model) {
        Set<BlockPos> visited = new HashSet<>();
        Set<TestPipeNet> seenNets = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BlockPos start : model.keySet()) {
            if (!visited.add(start)) continue;
            TestPipeNet componentNet = worldNet.getNetFromPos(start);
            assertTrue(seenNets.add(componentNet));
            Queue<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            int componentSize = 0;
            while (!queue.isEmpty()) {
                BlockPos cur = queue.poll();
                componentSize++;
                assertSame(componentNet, worldNet.getNetFromPos(cur));
                RefNode a = model.get(cur);
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos next = cur.offset(f);
                    RefNode b = model.get(next);
                    if (b != null && canConnect(a, f, b) && visited.add(next)) {
                        queue.add(next);
                    }
                }
            }
            assertEquals(componentSize, componentNet.getAllNodes().size());
        }
        assertEquals(seenNets.size(), worldNet.nets().size());
    }

    private static boolean canConnect(RefNode a, EnumFacing f, RefNode b) {
        boolean aOpen = (a.open & (1 << f.getIndex())) != 0;
        boolean bOpen = (b.open & (1 << f.getOpposite().getIndex())) != 0;
        boolean markOk = a.mark == b.mark || a.mark == Node.DEFAULT_MARK || b.mark == Node.DEFAULT_MARK;
        return aOpen && bOpen && markOk;
    }

    private static BlockPos[] buildGrid() {
        BlockPos[] grid = new BlockPos[16];
        int i = 0;
        for (int x = 14; x <= 17; x++)
            for (int y = 0; y <= 1; y++)
                for (int z = 15; z <= 16; z++)
                    grid[i++] = new BlockPos(x, y, z);
        return grid;
    }

    private static final class Op {
        final int kind, posIdx, mark, mask;
        final EnumFacing face;
        final boolean flag;

        Op(int k, int p, EnumFacing f, int m, int o, boolean b) {
            kind = k; posIdx = p; face = f; mark = m; mask = o; flag = b;
        }
    }

    private static final class RefNode {
        final String data;
        int open, mark;
        boolean active;

        RefNode(String d, int o, int m, boolean a) {
            data = d; open = o; mark = m; active = a;
        }
    }
}
