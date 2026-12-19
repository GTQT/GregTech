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
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VeinSystemInitTest {

    private static IModuleManager prevModuleManager;
    private static Block gtMeta0;
    private static Block gtMeta2;
    private static Block gtBetween;
    private static Block otherBlock;
    private static Block unregisteredBlock;

    @BeforeAll
    static void initBlocks() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        gtMeta0 = stubBlock("gregtech", "ut_ore_meta0", 0);
        gtMeta2 = stubBlock("gregtech", "ut_ore_meta2", 2);
        gtBetween = stubBlock("gregtech", "ut_ore_between", 1);
        otherBlock = stubBlock("minecraft", "ut_ore_other", 0);
        unregisteredBlock = new Block(Material.ROCK) {
            @Override
            public int getMetaFromState(IBlockState state) {
                return 0;
            }
        };
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void initAndEmptyPostInitCompleteWithoutMutatingRegistries() {
        int before = VeinRegistry.size();
        VeinSystemInit.init();
        VeinSystemInit.postInit();
        assertEquals(before, VeinRegistry.size());
    }

    @Test
    void pickRepresentativePrefersGtMeta0ThenGtAnyThenOtherAndSkipsNull() {
        IBlockState sUnreg = unregisteredBlock.getDefaultState();
        IBlockState sOther = otherBlock.getDefaultState();
        IBlockState sGt2 = gtMeta2.getDefaultState();
        IBlockState sGt0 = gtMeta0.getDefaultState();

        assertNull(VeinSystemInit.pickRepresentative(Collections.emptyList()));
        assertNull(VeinSystemInit.pickRepresentative(Collections.singletonList(sUnreg)));
        assertSame(sOther, VeinSystemInit.pickRepresentative(Arrays.asList(sUnreg, sOther)));
        assertSame(sGt2, VeinSystemInit.pickRepresentative(Arrays.asList(sOther, sGt2, sGt2)));
        assertSame(sGt0, VeinSystemInit.pickRepresentative(Arrays.asList(sOther, sGt2, sGt0)));
    }

    @Test
    void toOreNameFormatsMetaZeroWithoutSuffixAndSkipsUnregistered() {
        assertNull(VeinSystemInit.toOreName(unregisteredBlock.getDefaultState()));
        assertEquals("gregtech:ut_ore_meta0", VeinSystemInit.toOreName(gtMeta0.getDefaultState()));
        assertEquals("gregtech:ut_ore_meta2:2", VeinSystemInit.toOreName(gtMeta2.getDefaultState()));
    }

    @Test
    void parseDimensionsHandlesNullVanillaFiltersAndCustomFallback() {
        VeinType allNull = new VeinType("all_null");
        VeinSystemInit.parseDimensions(allNull, null);
        assertTrue(allNull.getAllowedDimensions().isEmpty());

        VeinType ow = new VeinType("ow");
        VeinSystemInit.parseDimensions(ow, WorldConfigUtils.predicateIsSurfaceWorld());
        assertEquals(Collections.singleton(0), ow.getAllowedDimensions());

        VeinType nether = new VeinType("nether");
        VeinSystemInit.parseDimensions(nether, WorldConfigUtils.predicateIsNether());
        assertEquals(Collections.singleton(-1), nether.getAllowedDimensions());

        VeinType end = new VeinType("end");
        VeinSystemInit.parseDimensions(end, WorldConfigUtils.predicateIsEnd());
        assertEquals(Collections.singleton(1), end.getAllowedDimensions());

        VeinType custom = new VeinType("custom");
        VeinSystemInit.parseDimensions(custom, WorldConfigUtils.predicateDimension(42));
        assertTrue(custom.getAllowedDimensions().isEmpty());
        assertTrue(custom.isAllowedInDimension(42));
    }

    @Test
    void convertDepositNormalizesIdAndExtractsAllFourLayeredSlots() {
        LayeredBlockFiller filler = layeredOf(gtMeta0, gtMeta2, gtBetween, otherBlock);
        OreDepositDefinition deposit = mock(OreDepositDefinition.class);
        when(deposit.getDepositName()).thenReturn("GT:Overworld/Iron\\Vein A");
        when(deposit.getDimensionFilter()).thenReturn(WorldConfigUtils.predicateIsSurfaceWorld());
        when(deposit.getBlockFiller()).thenReturn(filler);

        VeinType vein = VeinSystemInit.convertDeposit(deposit);
        assertEquals("gt_gt_overworld_iron_vein_a", vein.id);
        assertEquals(4, vein.getOrePool().size());
        assertEquals(60, vein.getOrePool().get(0).weight);
        assertEquals(25, vein.getOrePool().get(1).weight);
        assertEquals(10, vein.getOrePool().get(2).weight);
        assertEquals("gregtech:ut_ore_between:1", vein.getOrePool().get(2).oreName);
        assertEquals(5, vein.getOrePool().get(3).weight);
        assertEquals(Collections.singleton(0), vein.getAllowedDimensions());
    }

    @Test
    void convertDepositRejectsNullOrEmptyAndSparseFillers() {
        assertNull(VeinSystemInit.convertDeposit(depositOf("empty:null", null)));
        BlockFiller emptyFiller = new SimpleBlockFiller(entryOf(Collections.emptyList()));
        assertNull(VeinSystemInit.convertDeposit(depositOf("empty:pool", emptyFiller)));

        LayeredBlockFiller sparse = mock(LayeredBlockFiller.class);
        when(sparse.getPrimary()).thenReturn(null);
        when(sparse.getSecondary()).thenReturn(entryOf(null));
        when(sparse.getBetween()).thenReturn(entryOf(Collections.singletonList(unregisteredBlock.getDefaultState())));
        assertNull(VeinSystemInit.convertDeposit(depositOf("empty:sparse", sparse)));
    }

    @Test
    void convertDepositSupportsSimpleFiller() {
        BlockFiller simple = new SimpleBlockFiller(entryOf(Collections.singletonList(otherBlock.getDefaultState())));
        VeinType vein = VeinSystemInit.convertDeposit(depositOf("simple/one", simple));
        assertEquals("gt_simple_one", vein.id);
        assertFalse(vein.getOrePool().isEmpty());
        assertEquals("minecraft:ut_ore_other", vein.getOrePool().get(0).oreName);
    }

    private static LayeredBlockFiller layeredOf(Block primary, Block secondary, Block between, Block sporadic) {
        LayeredBlockFiller filler = mock(LayeredBlockFiller.class);
        when(filler.getPrimary()).thenReturn(entryOf(Collections.singletonList(primary.getDefaultState())));
        when(filler.getSecondary()).thenReturn(entryOf(Collections.singletonList(secondary.getDefaultState())));
        when(filler.getBetween()).thenReturn(entryOf(Collections.singletonList(between.getDefaultState())));
        when(filler.getSporadic()).thenReturn(entryOf(Collections.singletonList(sporadic.getDefaultState())));
        return filler;
    }

    private static OreDepositDefinition depositOf(String name, BlockFiller filler) {
        OreDepositDefinition def = mock(OreDepositDefinition.class);
        when(def.getDepositName()).thenReturn(name);
        when(def.getBlockFiller()).thenReturn(filler);
        return def;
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
