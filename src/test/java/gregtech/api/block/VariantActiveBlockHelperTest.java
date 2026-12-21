package gregtech.api.block;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantActiveBlockHelperTest {

    @Test
    void chunkKeyAndModelVariantFormatHandleNegativeAndPositiveCoordinates() {
        assertEquals(ChunkPos.asLong(0, 0), VariantActiveBlockHelper.chunkKey(new BlockPos(15, 64, 0)));
        assertEquals(ChunkPos.asLong(1, -1), VariantActiveBlockHelper.chunkKey(new BlockPos(16, 10, -1)));
        assertEquals(ChunkPos.asLong(-1, -2), VariantActiveBlockHelper.chunkKey(new BlockPos(-16, 0, -17)));
        assertEquals("active=true,variant=cupronickel",
                VariantActiveBlockHelper.formatModelVariant(true, "cupronickel"));
        assertEquals("active=false,variant=kanthal",
                VariantActiveBlockHelper.formatModelVariant(false, "kanthal"));
    }

    @Test
    void updateBlockActiveRefCountsMultipleOwnersAndPrunesEmptyState() {
        Int2ObjectMap<VariantActiveBlockHelper.ActiveCasings> map = new Int2ObjectOpenHashMap<>();
        BlockPos casing = new BlockPos(10, 64, 10);
        BlockPos c1 = new BlockPos(5, 64, 5);
        BlockPos c2 = new BlockPos(20, 64, 5);

        assertFalse(VariantActiveBlockHelper.isBlockActive(map, 0, casing));
        assertFalse(VariantActiveBlockHelper.updateBlockActive(map, 0, casing, false, c1));
        assertTrue(map.isEmpty());
        assertTrue(VariantActiveBlockHelper.updateBlockActive(map, 0, casing, true, c1));
        assertFalse(VariantActiveBlockHelper.updateBlockActive(map, 0, casing, true, c1));
        assertFalse(VariantActiveBlockHelper.updateBlockActive(map, 0, casing, true, c2));
        assertFalse(VariantActiveBlockHelper.updateBlockActive(map, 0, casing, false, new BlockPos(99, 64, 99)));
        assertFalse(VariantActiveBlockHelper.updateBlockActive(map, 0, casing, false, new BlockPos(6, 64, 5)));
        assertFalse(VariantActiveBlockHelper.updateBlockActive(map, 0, casing, false, c1));
        assertTrue(VariantActiveBlockHelper.isBlockActive(map, 0, casing));
        assertTrue(VariantActiveBlockHelper.updateBlockActive(map, 0, casing, false, c2));
        assertFalse(VariantActiveBlockHelper.isBlockActive(map, 0, casing));
        assertTrue(map.isEmpty());
    }

    @Test
    void updateBlockActiveCopiesMutablePositionsImmutably() {
        Int2ObjectMap<VariantActiveBlockHelper.ActiveCasings> map = new Int2ObjectOpenHashMap<>();
        BlockPos.MutableBlockPos mutableController = new BlockPos.MutableBlockPos(1, 64, 2);
        BlockPos.MutableBlockPos mutableCasing = new BlockPos.MutableBlockPos(3, 64, 4);

        assertTrue(VariantActiveBlockHelper.updateBlockActive(map, 7, mutableCasing, true, mutableController));
        mutableController.setPos(99, 99, 99);
        mutableCasing.setPos(88, 88, 88);

        assertTrue(VariantActiveBlockHelper.isBlockActive(map, 7, new BlockPos(3, 64, 4)));
        assertFalse(VariantActiveBlockHelper.isBlockActive(map, 7, new BlockPos(88, 88, 88)));
        assertTrue(VariantActiveBlockHelper.updateBlockActive(
                map, 7, new BlockPos(3, 64, 4), false, new BlockPos(1, 64, 2)));
        assertTrue(map.isEmpty());
    }

    @Test
    void clearControllersInChunkAndClearActiveBlocksIsolateChunksAndDimensions() {
        Int2ObjectMap<VariantActiveBlockHelper.ActiveCasings> map = new Int2ObjectOpenHashMap<>();
        BlockPos shared = new BlockPos(0, 64, 0);
        BlockPos exclusive = new BlockPos(0, 65, 0);

        assertTrue(VariantActiveBlockHelper.clearControllersInChunk(map, 0, 0, 0).isEmpty());
        VariantActiveBlockHelper.updateBlockActive(map, 0, shared, true, new BlockPos(-1, 64, 0));
        VariantActiveBlockHelper.updateBlockActive(map, 0, exclusive, true, new BlockPos(-1, 64, 0));
        VariantActiveBlockHelper.updateBlockActive(map, 0, shared, true, new BlockPos(1, 64, 0));
        VariantActiveBlockHelper.updateBlockActive(map, 1, shared, true, new BlockPos(1, 64, 0));

        assertTrue(VariantActiveBlockHelper.clearControllersInChunk(map, 0, 5, 5).isEmpty());
        assertEquals(Collections.singletonList(exclusive),
                VariantActiveBlockHelper.clearControllersInChunk(map, 0, -1, 0));
        assertTrue(VariantActiveBlockHelper.isBlockActive(map, 0, shared));
        assertEquals(Collections.singletonList(shared),
                VariantActiveBlockHelper.clearControllersInChunk(map, 0, 0, 0));
        assertFalse(map.containsKey(0));
        assertTrue(VariantActiveBlockHelper.isBlockActive(map, 1, shared));
        VariantActiveBlockHelper.clearActiveBlocks(map, 1);
        assertFalse(VariantActiveBlockHelper.isBlockActive(map, 1, shared));
    }

    @Property(tries = 60)
    void randomUpdatesMatchReferenceOwnerSetInvariant(
            @ForAll @Size(min = 1, max = 25) List<@IntRange(min = 0, max = 35) Integer> ops) {
        Int2ObjectMap<VariantActiveBlockHelper.ActiveCasings> map = new Int2ObjectOpenHashMap<>();
        Map<BlockPos, Set<BlockPos>> expected = new HashMap<>();
        for (int code : ops) {
            BlockPos casing = new BlockPos(code % 3, 64, 0);
            BlockPos controller = new BlockPos(((code / 3) % 3) * 16, 64, 0);
            boolean active = ((code / 9) % 2) == 0;
            Set<BlockPos> owners = expected.computeIfAbsent(casing, k -> new HashSet<>());
            boolean wasActive = !owners.isEmpty();
            if (active) {
                owners.add(controller);
            } else {
                owners.remove(controller);
            }
            boolean nowActive = !owners.isEmpty();
            assertEquals(wasActive != nowActive,
                    VariantActiveBlockHelper.updateBlockActive(map, 0, casing, active, controller));
            assertEquals(nowActive, VariantActiveBlockHelper.isBlockActive(map, 0, casing));
        }
    }
}
