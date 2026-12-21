package gregtech.common;

import gregtech.api.GTValues;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommonProxyHelperTest {

    @Test
    void forEachStoneTypeBucketPreservesContiguousAndMultiBucketIds() {
        List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < 19; i++) {
            ids.add(i);
        }
        List<Integer[]> buckets = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();

        CommonProxyHelper.forEachStoneTypeBucket(ids, id -> id, Integer[]::new, (arr, idx) -> {
            buckets.add(arr);
            indices.add(idx);
        });

        assertEquals(Arrays.asList(0, 1), indices);
        assertEquals(16, buckets.get(0).length);
        assertEquals(0, buckets.get(0)[0]);
        assertEquals(15, buckets.get(0)[15]);
        assertArrayEquals(new Integer[] { 16, 17, 18 }, buckets.get(1));
    }

    @Test
    void forEachStoneTypeBucketHandlesGapsLeadingSkipDuplicateSlotAndEmptyInput() {
        List<Integer[]> buckets = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        CommonProxyHelper.forEachStoneTypeBucket(Collections.<Integer>emptyList(), id -> id, Integer[]::new,
                (arr, idx) -> buckets.add(arr));
        assertTrue(buckets.isEmpty());

        List<String> sparse = Arrays.asList("17:a", "19:b", "19:b2", "33:c", "35:d");
        List<String[]> strBuckets = new ArrayList<>();
        CommonProxyHelper.forEachStoneTypeBucket(
                sparse,
                s -> Integer.parseInt(s.substring(0, s.indexOf(':'))),
                String[]::new,
                (arr, idx) -> {
                    strBuckets.add(arr);
                    indices.add(idx);
                });

        assertEquals(Arrays.asList(1, 2), indices);
        assertArrayEquals(new String[] { "17:a", "19:b2" }, strBuckets.get(0));
        assertArrayEquals(new String[] { "33:c", "35:d" }, strBuckets.get(1));
    }

    @Test
    void forEachStoneTypeBucketRejectsNegativeIdsAndFormatsRegistryNames() {
        List<Integer> invoked = new ArrayList<>();
        assertThrows(IllegalArgumentException.class, () -> CommonProxyHelper.forEachStoneTypeBucket(
                Collections.singletonList(-1), id -> id, Integer[]::new, (arr, idx) -> invoked.add(idx)));
        assertThrows(IllegalArgumentException.class, () -> CommonProxyHelper.forEachStoneTypeBucket(
                Collections.singletonList(Integer.MIN_VALUE), id -> id, Integer[]::new,
                (arr, idx) -> invoked.add(idx)));
        assertTrue(invoked.isEmpty());
        assertEquals("ore_iron_0", CommonProxyHelper.oreBlockRegistryName(false, "iron", 0));
        assertEquals("ore_lean_copper_2", CommonProxyHelper.oreBlockRegistryName(true, "copper", 2));
    }

    @Test
    void shouldSyncConfigAndRequireBlockRegistryNameValidateInputs() {
        assertTrue(CommonProxyHelper.shouldSyncConfig(GTValues.MODID));
        assertFalse(CommonProxyHelper.shouldSyncConfig("minecraft"));
        assertFalse(CommonProxyHelper.shouldSyncConfig(null));

        ResourceLocation id = new ResourceLocation("gregtech", "test_block");
        assertSame(id, CommonProxyHelper.requireBlockRegistryName(id, "tile.test"));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> CommonProxyHelper.requireBlockRegistryName(null, "tile.missing"));
        assertTrue(ex.getMessage().contains("tile.missing"));
    }

    @Test
    void resolveSpecialFuelBurnTimeEnforcesExactValuesAndPrecedence() {
        assertEquals(CommonProxyHelper.RUBBER_SAPLING_BURN_TIME,
                CommonProxyHelper.resolveSpecialFuelBurnTime(true, false, false, false));
        assertEquals(100, CommonProxyHelper.resolveSpecialFuelBurnTime(true, true, true, true));
        assertEquals(150, CommonProxyHelper.resolveSpecialFuelBurnTime(false, true, true, true));
        assertEquals(150, CommonProxyHelper.resolveSpecialFuelBurnTime(false, true, false, false));
        assertEquals(1024000, CommonProxyHelper.resolveSpecialFuelBurnTime(false, false, true, true));
        assertEquals(1024000, CommonProxyHelper.resolveSpecialFuelBurnTime(false, false, true, false));
        assertEquals(102400, CommonProxyHelper.resolveSpecialFuelBurnTime(false, false, false, true));
        assertEquals(CommonProxyHelper.NO_BURN_TIME_OVERRIDE,
                CommonProxyHelper.resolveSpecialFuelBurnTime(false, false, false, false));
    }

    @Test
    void computeCompressedBlockBurnTimeScalesMaterialUnitsAndRejectsNonPositive() {
        assertEquals(14400, CommonProxyHelper.computeCompressedBlockBurnTime(9L * GTValues.M, 1600));
        assertEquals(6400, CommonProxyHelper.computeCompressedBlockBurnTime(4L * GTValues.M, 1600));
        assertEquals(800, CommonProxyHelper.computeCompressedBlockBurnTime(GTValues.M / 2L, 1600));
        assertEquals(CommonProxyHelper.NO_BURN_TIME_OVERRIDE,
                CommonProxyHelper.computeCompressedBlockBurnTime(0L, 1600));
        assertEquals(CommonProxyHelper.NO_BURN_TIME_OVERRIDE,
                CommonProxyHelper.computeCompressedBlockBurnTime(-GTValues.M, 1600));
        assertEquals(CommonProxyHelper.NO_BURN_TIME_OVERRIDE,
                CommonProxyHelper.computeCompressedBlockBurnTime(9L * GTValues.M, 0));
        assertEquals(CommonProxyHelper.NO_BURN_TIME_OVERRIDE,
                CommonProxyHelper.computeCompressedBlockBurnTime(9L * GTValues.M, -10));
    }

    @Test
    void shouldRefreshOreDictCacheEvaluatesCompleteTruthTable() {
        assertFalse(CommonProxyHelper.shouldRefreshOreDictCache(true, false, false));
        assertFalse(CommonProxyHelper.shouldRefreshOreDictCache(true, false, true));
        assertFalse(CommonProxyHelper.shouldRefreshOreDictCache(true, true, false));
        assertFalse(CommonProxyHelper.shouldRefreshOreDictCache(true, true, true));
        assertTrue(CommonProxyHelper.shouldRefreshOreDictCache(false, false, false));
        assertTrue(CommonProxyHelper.shouldRefreshOreDictCache(false, false, true));
        assertFalse(CommonProxyHelper.shouldRefreshOreDictCache(false, true, false));
        assertTrue(CommonProxyHelper.shouldRefreshOreDictCache(false, true, true));
    }
}
