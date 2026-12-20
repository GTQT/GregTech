package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.BlockInfo;
import gregtech.api.util.RelativeDirection;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class PieceRuntimeAndRuntimesExtraTest {

    private static StructurePiece makePiece(String name) {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        return new StructurePiece(name, tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
    }

    @Test
    void pieceRuntimeResetAndPieceRuntimesDuplicateRejectionAndPublication() {
        StructurePiece p = makePiece("core");
        MultiPiecePattern pattern = new MultiPiecePattern(Collections.singletonList(p));
        assertThrows(IllegalArgumentException.class, () -> new PieceRuntimes(pattern, Arrays.asList(p, p)));
        PieceRuntimes runtimes = new PieceRuntimes(pattern);
        assertEquals(1, runtimes.size());
        PieceRuntime rt = runtimes.getPrimary();
        rt.getState().formedRepetitionCount[0] = 3;
        int[] reps = new int[]{2};
        rt.cacheFormedReps(reps);
        reps[0] = 9;
        assertArrayEquals(new int[]{2}, rt.getLastFormedReps());
        rt.publishPositionSet(new LongOpenHashSet(new long[]{1L, 2L}));
        assertThrows(UnsupportedOperationException.class, () -> rt.getPositions().add(3L));
        PieceRuntimes.Publication pub = runtimes.capturePublication();
        assertNotNull(pub.get(p));
        rt.reset();
        assertNull(rt.getLastFormedReps());
        assertEquals(0, rt.getState().formedRepetitionCount[0]);
        assertTrue(rt.getPositions().isEmpty() && !rt.isValidated() && rt.isDirty());
        runtimes.publish(pub);
        assertArrayEquals(new int[]{2}, rt.getLastFormedReps());
    }

    @Test
    void pieceRuntimeCheckpointRestoreInactiveAndCopyCachedBlocks() {
        StructurePiece p1 = makePiece("p1");
        StructurePiece p2 = makePiece("p2");
        PieceRuntime rt1 = new PieceRuntime(p1);
        PieceRuntime rt2 = new PieceRuntime(p2);
        long posLong = new BlockPos(2, 3, 4).toLong();
        rt1.getState().cache.put(posLong, new BlockInfo(Blocks.STONE.getDefaultState()));
        PieceRuntime.Checkpoint emptyCp = rt1.checkpoint();
        rt1.publishInactive();
        assertTrue(rt1.isValidated() && !rt1.isDirty() && rt1.getPositions().isEmpty());
        assertNull(rt1.getLastFormedReps());
        assertTrue(rt1.capturePublication().copyCachedBlocks().isEmpty());
        assertEquals(0, rt1.getState().formedRepetitionCount[0]);
        rt1.markDirty();
        assertTrue(rt1.isDirty());
        LongOpenHashSet single = new LongOpenHashSet(new long[]{posLong});
        rt1.publishPositionSet(single);
        assertEquals(1, rt1.getPositions().size());
        assertTrue(rt1.getPositions().contains(posLong));
        rt1.reset();
        assertTrue(rt1.capturePublication().copyCachedBlocks().isEmpty());

        rt1.restoreTo(emptyCp);
        Map<Long, BlockInfo> copied = rt1.capturePublication().copyCachedBlocks();
        assertEquals(1, copied.size());
        assertTrue(copied.containsKey(posLong));
        assertThrows(IllegalArgumentException.class, () -> rt2.publish(rt1.capturePublication()));
    }

    @Test
    void pieceRuntimeProbeCachedBlocksDelegatesToState() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            PieceRuntime rt = new PieceRuntime(makePiece("probe"));
            assertFalse(rt.probeCachedBlocks(world, false));
            assertFalse(rt.probeCachedBlocks(world, true, 1, 2, 3));
        } finally {
            MultiblockWorldData.remove(world);
        }
    }

    @Test
    void pieceRuntimesValidationCheckpointRestoreAndMissingPrimary() {
        StructurePiece p1 = makePiece("p1");
        StructurePiece p2 = makePiece("p2");
        MultiPiecePattern pattern = new MultiPiecePattern(Arrays.asList(p1, p2));
        PieceRuntimes filtered = new PieceRuntimes(pattern, Collections.singletonList(p2));
        assertNull(filtered.getPrimary());
        assertEquals(1, filtered.size());

        PieceRuntimes full = new PieceRuntimes(pattern);
        PieceRuntimes other = new PieceRuntimes(new MultiPiecePattern(Arrays.asList(makePiece("x"), makePiece("y"))));
        assertThrows(IllegalArgumentException.class, () -> full.validatePublication(filtered.capturePublication()));
        assertThrows(IllegalArgumentException.class, () -> full.validatePublication(other.capturePublication()));

        PieceRuntime r1 = full.get(p1);
        r1.cacheFormedReps(new int[]{4});
        r1.setValidated(true);
        PieceRuntimes.Checkpoint cp = full.checkpoint();
        r1.reset();
        assertFalse(r1.isValidated());
        full.restoreTo(cp);
        assertTrue(r1.isValidated());
        assertArrayEquals(new int[]{4}, r1.getLastFormedReps());
    }
}
