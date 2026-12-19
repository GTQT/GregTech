package gregtech.api.worldgen.filler;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.config.FillerConfigUtils.LayeredFillerEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.BlockStone;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fml.common.Loader;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockFillerTest {

    private static IModuleManager prevModules;
    private static Object prevNamedMods;

    @BeforeAll
    static void registerVanilla() throws Exception {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        Field field = Loader.class.getDeclaredField("namedMods");
        field.setAccessible(true);
        prevNamedMods = field.get(Loader.instance());
        if (prevNamedMods == null) {
            field.set(Loader.instance(), Collections.emptyMap());
        }
    }

    @AfterAll
    static void restoreState() throws Exception {
        Field field = Loader.class.getDeclaredField("namedMods");
        field.setAccessible(true);
        field.set(Loader.instance(), prevNamedMods);
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void simpleFillerEntryReturnsFixedStateAndEmptyDefaultEntries() {
        IBlockState diamond = Blocks.DIAMOND_ORE.getDefaultState();
        FillerEntry entry = FillerEntry.createSimpleFiller(diamond);
        assertEquals(Collections.singletonList(diamond), entry.getPossibleResults());
        assertSame(diamond, entry.apply(Blocks.STONE.getDefaultState(), null, BlockPos.ORIGIN));
        assertTrue(entry.getEntries().isEmpty());
    }

    @Test
    void toFluidSourceStateNormalizesBlockFluidBaseLevelToZero() {
        assertNull(FillerEntry.toFluidSourceState(null));
        IBlockState stone = Blocks.STONE.getDefaultState();
        assertSame(stone, FillerEntry.toFluidSourceState(stone));

        Fluid fluid = RecipeUnitTestFixtures.testFluid("test_gt_source_norm");
        BlockFluidBase fluidBlock = new BlockFluidClassic(fluid, Material.WATER);
        IBlockState flowing = fluidBlock.getDefaultState().withProperty(BlockFluidBase.LEVEL, 3);
        IBlockState normalized = FillerEntry.toFluidSourceState(flowing);
        assertEquals(0, normalized.getValue(BlockFluidBase.LEVEL));
    }

    @Test
    void naturalStoneFillerReplacesOnlyNaturalStoneVariants() {
        IBlockState target = Blocks.GOLD_ORE.getDefaultState();
        FillerEntry filler = FillerEntry.createNaturalStoneFiller(target);
        assertEquals(Collections.singletonList(target), filler.getPossibleResults());
        assertNull(filler.apply(null, null, BlockPos.ORIGIN));

        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState granite = stone.withProperty(BlockStone.VARIANT, BlockStone.EnumType.GRANITE);
        IBlockState smoothGranite = stone.withProperty(BlockStone.VARIANT, BlockStone.EnumType.GRANITE_SMOOTH);
        IBlockState cobble = Blocks.COBBLESTONE.getDefaultState();

        assertSame(target, filler.apply(stone, null, BlockPos.ORIGIN));
        assertSame(target, filler.apply(granite, null, BlockPos.ORIGIN));
        assertSame(smoothGranite, filler.apply(smoothGranite, null, BlockPos.ORIGIN));
        assertSame(cobble, filler.apply(cobble, null, BlockPos.ORIGIN));
    }

    @Test
    void simpleBlockFillerDelegatesApplyAndExposesSingleEntry() {
        IBlockState iron = Blocks.IRON_ORE.getDefaultState();
        FillerEntry entry = FillerEntry.createSimpleFiller(iron);
        SimpleBlockFiller filler = new SimpleBlockFiller(entry);
        IBlockState result = filler.apply(Blocks.STONE.getDefaultState(), null, BlockPos.ORIGIN,
                1, 2, 3, 1.0, new Random(1L), 0);
        assertSame(iron, result);
        assertEquals(Collections.singletonList(entry), filler.getAllPossibleStates());
    }

    @Test
    void layeredBlockFillerExposesFourSlotsAndAppliesWithLayerAndDensity() {
        FillerEntry primary = FillerEntry.createSimpleFiller(Blocks.IRON_ORE.getDefaultState());
        FillerEntry secondary = FillerEntry.createSimpleFiller(Blocks.COAL_ORE.getDefaultState());
        FillerEntry between = FillerEntry.createSimpleFiller(Blocks.GOLD_ORE.getDefaultState());
        FillerEntry sporadic = FillerEntry.createSimpleFiller(Blocks.DIAMOND_ORE.getDefaultState());
        LayeredFillerEntry entry = new LayeredFillerEntry(primary, secondary, between, sporadic, 4, 3, 0);
        LayeredBlockFiller filler = new LayeredBlockFiller(entry);

        assertSame(primary, filler.getPrimary());
        assertSame(secondary, filler.getSecondary());
        assertSame(between, filler.getBetween());
        assertSame(sporadic, filler.getSporadic());
        assertEquals(Collections.singletonList(entry), filler.getAllPossibleStates());
        assertSame(Blocks.COAL_ORE.getDefaultState(),
                filler.apply(Blocks.STONE.getDefaultState(), null, BlockPos.ORIGIN, 0, 0, 0, 1.0, new Random(1L), 0));
        assertSame(Blocks.IRON_ORE.getDefaultState(),
                filler.apply(Blocks.STONE.getDefaultState(), null, BlockPos.ORIGIN, 0, 0, 0, 1.0, new Random(1L), 5));
    }

    @Test
    void blacklistedBlockFillerSkipsIdentityMatchesAndAppliesOtherwise() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState cobble = Blocks.COBBLESTONE.getDefaultState();
        IBlockState ore = Blocks.EMERALD_ORE.getDefaultState();
        List<IBlockState> blacklist = Collections.singletonList(stone);
        FillerEntry entry = FillerEntry.createSimpleFiller(ore);
        BlacklistedBlockFiller filler = new BlacklistedBlockFiller(blacklist, entry);

        assertSame(blacklist, filler.getBlacklist());
        assertEquals(Collections.singletonList(entry), filler.getAllPossibleStates());
        assertSame(stone, filler.apply(stone, null, BlockPos.ORIGIN, 0, 0, 0, 1.0, new Random(1L), 0));
        assertSame(ore, filler.apply(cobble, null, BlockPos.ORIGIN, 0, 0, 0, 1.0, new Random(1L), 0));
    }
}
