package gregtech.common.blocks;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetaBlocksHelperPropertyTest {

    @Property
    void bucketAndSlotReconstructAnyNonNegativeMaterialId(@ForAll @IntRange(min = 0, max = 100000) int id) {
        int blockId = MetaBlocksHelper.computeMetaBlockId(id);
        int subId = MetaBlocksHelper.computeSubBlockId(id);

        assertTrue(blockId >= 0);
        assertTrue(subId >= 0);
        assertTrue(subId < MetaBlocksHelper.MATERIALS_PER_BLOCK);
        assertEquals(id, blockId * MetaBlocksHelper.MATERIALS_PER_BLOCK + subId);
    }

    @Property
    void packByMaterialIdEmitsStrictlyAscendingBucketsWithExactSlots(
            @ForAll @Size(min = 1, max = 24) List<@IntRange(min = 0, max = 255) Integer> ids) {
        List<Integer> emittedBlocks = new ArrayList<>();
        List<Integer[]> emittedSlots = new ArrayList<>();

        MetaBlocksHelper.packByMaterialId(ids, id -> true, Integer::intValue,
                Integer[]::new, -1, (slots, blockId) -> {
                    emittedBlocks.add(blockId);
                    emittedSlots.add(slots);
                });

        for (int i = 1; i < emittedBlocks.size(); i++) {
            assertTrue(emittedBlocks.get(i - 1) < emittedBlocks.get(i));
        }
        for (int id : ids) {
            int idx = emittedBlocks.indexOf(id / 16);
            assertTrue(idx >= 0);
            assertEquals(Integer.valueOf(id), emittedSlots.get(idx)[id % 16]);
        }
    }
}
