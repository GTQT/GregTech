package gregtech.common.blocks;

import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyInteger;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetaBlocksHelperTest {

    @Test
    void materialIdBucketAndSlotMathRejectsNegativeIds() {
        assertEquals(0, MetaBlocksHelper.computeMetaBlockId(0));
        assertEquals(0, MetaBlocksHelper.computeSubBlockId(0));
        assertEquals(0, MetaBlocksHelper.computeMetaBlockId(15));
        assertEquals(15, MetaBlocksHelper.computeSubBlockId(15));
        assertEquals(1, MetaBlocksHelper.computeMetaBlockId(16));
        assertEquals(0, MetaBlocksHelper.computeSubBlockId(16));
        assertEquals(2, MetaBlocksHelper.computeMetaBlockId(37));
        assertEquals(5, MetaBlocksHelper.computeSubBlockId(37));

        assertThrows(IllegalArgumentException.class, () -> MetaBlocksHelper.computeMetaBlockId(-1));
        assertThrows(IllegalArgumentException.class, () -> MetaBlocksHelper.computeSubBlockId(-1));
    }

    @Test
    void packByMaterialIdBucketsDeterministicallyInSortedOrderWithFiller() {
        List<Integer> ids = Arrays.asList(35, 2, 17, 16, 0, 99);
        List<Integer> blockIds = new ArrayList<>();
        List<Integer[]> blockArrays = new ArrayList<>();

        MetaBlocksHelper.packByMaterialId(ids, id -> id != 99, Integer::intValue,
                Integer[]::new, -1, (slots, metaId) -> {
                    blockIds.add(metaId);
                    blockArrays.add(slots);
                });

        assertEquals(Arrays.asList(0, 1, 2), blockIds);
        assertEquals(16, blockArrays.get(0).length);
        assertEquals(Integer.valueOf(0), blockArrays.get(0)[0]);
        assertEquals(Integer.valueOf(-1), blockArrays.get(0)[1]);
        assertEquals(Integer.valueOf(2), blockArrays.get(0)[2]);
        assertEquals(Integer.valueOf(16), blockArrays.get(1)[0]);
        assertEquals(Integer.valueOf(17), blockArrays.get(1)[1]);
        assertEquals(Integer.valueOf(35), blockArrays.get(2)[3]);
    }

    @Test
    void generationPredicatesEnforceExactMaterialFlagsAndIgnoreRules() {
        assertTrue(MetaBlocksHelper.shouldGenerateFrame(true, true));
        assertFalse(MetaBlocksHelper.shouldGenerateFrame(true, false));
        assertFalse(MetaBlocksHelper.shouldGenerateFrame(false, true));

        assertTrue(MetaBlocksHelper.shouldGenerateSurfaceRock(true, true));
        assertFalse(MetaBlocksHelper.shouldGenerateSurfaceRock(true, false));
        assertFalse(MetaBlocksHelper.shouldGenerateSurfaceRock(false, true));

        assertTrue(MetaBlocksHelper.shouldGenerateCompressed(true, false, false, false));
        assertTrue(MetaBlocksHelper.shouldGenerateCompressed(false, true, false, false));
        assertTrue(MetaBlocksHelper.shouldGenerateCompressed(false, false, true, false));
        assertFalse(MetaBlocksHelper.shouldGenerateCompressed(false, false, false, false));
        assertFalse(MetaBlocksHelper.shouldGenerateCompressed(true, true, true, true));

        assertTrue(MetaBlocksHelper.shouldGenerateSheet(true, false));
        assertFalse(MetaBlocksHelper.shouldGenerateSheet(false, false));
        assertFalse(MetaBlocksHelper.shouldGenerateSheet(true, true));
    }

    @Test
    void namingAndTintDispatchHelpersProduceExpectedIdentifiersAndColors() {
        assertEquals("meta_block_compressed_3", MetaBlocksHelper.generatedBlockRegistryName("compressed", 3));
        assertEquals("meta_block_frame_0", MetaBlocksHelper.generatedBlockRegistryName("frame", 0));
        assertEquals("red_lamp", MetaBlocksHelper.lampRegistryName("red", false));
        assertEquals("borderless_red_lamp", MetaBlocksHelper.lampRegistryName("red", true));
        assertEquals("gregtech_lamp.cyan", MetaBlocksHelper.lampTranslationKey("cyan", false));
        assertEquals("gregtech_lamp_borderless.cyan", MetaBlocksHelper.lampTranslationKey("cyan", true));

        assertEquals(0x123456, MetaBlocksHelper.resolveSurfaceRockTint(1, 0x123456));
        assertEquals(-1, MetaBlocksHelper.resolveSurfaceRockTint(0, 0x123456));
        assertEquals(0xABCDEF, MetaBlocksHelper.resolveOreTint(1, 0xABCDEF));
        assertEquals(0xFFFFFF, MetaBlocksHelper.resolveOreTint(0, 0xABCDEF));
        assertEquals(0xFFFFFF, MetaBlocksHelper.resolveMachineCasingTint(true, 0xD2DCFF));
        assertEquals(0xD2DCFF, MetaBlocksHelper.resolveMachineCasingTint(false, 0xD2DCFF));
    }

    @Test
    void statePropertiesToStringReturnsNormalWhenEmptyAndSortsByPropertyName() {
        assertEquals("normal", MetaBlocksHelper.statePropertiesToString(Collections.emptyMap()));

        PropertyBool powered = PropertyBool.create("powered");
        PropertyInteger level = PropertyInteger.create("level", 0, 3);
        PropertyBool active = PropertyBool.create("active");

        Map<IProperty<?>, Comparable<?>> single = new LinkedHashMap<>();
        single.put(level, 2);
        assertEquals("level=2", MetaBlocksHelper.statePropertiesToString(single));

        Map<IProperty<?>, Comparable<?>> unsorted = new LinkedHashMap<>();
        unsorted.put(powered, Boolean.TRUE);
        unsorted.put(level, 3);
        unsorted.put(active, Boolean.FALSE);
        assertEquals("active=false,level=3,powered=true", MetaBlocksHelper.statePropertiesToString(unsorted));
    }
}
