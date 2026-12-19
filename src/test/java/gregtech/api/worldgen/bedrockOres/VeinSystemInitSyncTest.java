package gregtech.api.worldgen.bedrockOres;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.config.WorldConfigUtils;
import gregtech.api.worldgen.filler.BlockFiller;
import gregtech.api.worldgen.filler.FillerEntry;
import gregtech.api.worldgen.filler.LayeredBlockFiller;
import gregtech.api.worldgen.filler.SimpleBlockFiller;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VeinSystemInitSyncTest {

    private static IModuleManager prevModuleManager;
    private static Block sampleOre;
    private static Block secondaryOre;
    private static Block sporadicOre;
    private Map<VeinType, Integer> prevVeins;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        sampleOre = stubBlock("gregtech", "ut_sync_ore_77004", 0);
        secondaryOre = stubBlock("gregtech", "ut_sync_sec_77004", 2);
        sporadicOre = stubBlock("minecraft", "ut_sync_spo_77004", 0);
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @BeforeEach
    void snapshot() {
        prevVeins = new LinkedHashMap<>(OreVeinHandler.veinList);
        OreVeinHandler.veinList.clear();
        OreVeinHandler.recalculateChances();
    }

    @AfterEach
    void restore() {
        OreVeinHandler.veinList.clear();
        OreVeinHandler.veinList.putAll(prevVeins);
        OreVeinHandler.recalculateChances();
    }

    @Test
    void syncDepositsHandlesEmptyListWithoutRegisteringAnything() {
        int beforeRegistry = VeinRegistry.size();
        int beforeHandler = OreVeinHandler.veinList.size();
        VeinSystemInit.syncDeposits(Collections.emptyList());
        assertEquals(beforeRegistry, VeinRegistry.size());
        assertEquals(beforeHandler, OreVeinHandler.veinList.size());
    }

    @Test
    void syncDepositsFiltersInvalidRegistersValidAndSkipsDuplicates() {
        BlockFiller validFiller = new SimpleBlockFiller(entryOf(Collections.singletonList(sampleOre.getDefaultState())));
        BlockFiller emptyFiller = new SimpleBlockFiller(entryOf(Collections.emptyList()));
        OreDepositDefinition nonVein = depositOf("ut_sync_non_vein_77004", false, validFiller);
        OreDepositDefinition emptyPool = depositOf("ut_sync_empty_77004", true, emptyFiller);
        OreDepositDefinition valid = depositOf("ut_sync_valid_77004", true, validFiller);
        int beforeRegistry = VeinRegistry.size();

        VeinSystemInit.syncDeposits(Arrays.asList(nonVein, emptyPool, valid));
        VeinType registered = VeinRegistry.get("gt_ut_sync_valid_77004");
        assertNull(VeinRegistry.get("gt_ut_sync_non_vein_77004"));
        assertNull(VeinRegistry.get("gt_ut_sync_empty_77004"));
        assertNotNull(registered);
        assertEquals(beforeRegistry + 1, VeinRegistry.size());
        assertTrue(OreVeinHandler.veinList.containsKey(registered));

        OreVeinHandler.veinList.remove(registered);
        VeinSystemInit.syncDeposits(Collections.singletonList(valid));
        assertSame(registered, VeinRegistry.get("gt_ut_sync_valid_77004"));
        assertEquals(beforeRegistry + 1, VeinRegistry.size());
        assertFalse(OreVeinHandler.veinList.containsKey(registered));
    }

    @Test
    void parseDimensionsSetsProxyDimensionIdsForPredicateDimensionFilters() {
        VeinType dimZero = new VeinType("dim_zero");
        VeinSystemInit.parseDimensions(dimZero, WorldConfigUtils.predicateDimension(0));
        assertEquals(Collections.singleton(0), dimZero.getAllowedDimensions());

        VeinType dimNether = new VeinType("dim_nether");
        VeinSystemInit.parseDimensions(dimNether, WorldConfigUtils.predicateDimension(-1));
        assertEquals(Collections.singleton(-1), dimNether.getAllowedDimensions());

        VeinType dimEnd = new VeinType("dim_end");
        VeinSystemInit.parseDimensions(dimEnd, WorldConfigUtils.predicateDimension(1));
        assertEquals(Collections.singleton(1), dimEnd.getAllowedDimensions());
    }

    @Test
    void convertDepositDeduplicatesRepeatedOreAcrossLayeredSlots() {
        LayeredBlockFiller filler = mock(LayeredBlockFiller.class);
        when(filler.getPrimary()).thenReturn(entryOf(Collections.singletonList(sampleOre.getDefaultState())));
        when(filler.getSecondary()).thenReturn(entryOf(Collections.singletonList(secondaryOre.getDefaultState())));
        when(filler.getBetween()).thenReturn(entryOf(Collections.singletonList(sampleOre.getDefaultState())));
        when(filler.getSporadic()).thenReturn(entryOf(Collections.singletonList(sporadicOre.getDefaultState())));
        VeinType vein = VeinSystemInit.convertDeposit(depositOf("dedup/vein", true, filler));
        assertEquals(3, vein.getOrePool().size());
        assertEquals(60, vein.getOrePool().get(0).weight);
        assertEquals(25, vein.getOrePool().get(1).weight);
        assertEquals(5, vein.getOrePool().get(2).weight);
    }

    private static Block stubBlock(String namespace, String path, int meta) {
        Block block = new Block(Material.ROCK) {
            @Override
            public int getMetaFromState(IBlockState state) {
                return meta;
            }
        };
        block.setRegistryName(namespace, path);
        return block;
    }

    private static OreDepositDefinition depositOf(String name, boolean isVein, BlockFiller filler) {
        OreDepositDefinition def = mock(OreDepositDefinition.class);
        when(def.getDepositName()).thenReturn(name);
        when(def.isVein()).thenReturn(isVein);
        when(def.getDimensionFilter()).thenReturn(WorldConfigUtils.predicateIsSurfaceWorld());
        when(def.getBlockFiller()).thenReturn(filler);
        return def;
    }

    private static FillerEntry entryOf(Collection<IBlockState> states) {
        return new FillerEntry() {
            @Override
            public IBlockState apply(IBlockState source, IBlockAccess blockAccess, BlockPos blockPos) {
                return null;
            }

            @Override
            public Collection<IBlockState> getPossibleResults() {
                return states;
            }
        };
    }
}
