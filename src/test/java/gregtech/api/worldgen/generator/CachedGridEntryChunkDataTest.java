package gregtech.api.worldgen.generator;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.config.OreDepositBuilder;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.filler.FillerEntry;
import gregtech.testutil.LongDistanceTestWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fml.common.Loader;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CachedGridEntryChunkDataTest {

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
    void chunkDataEntrySeparatesPassesFiltersPredicateAndExposesGeneratedBlocks() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        CachedGridEntry.ChunkDataEntry entry = new CachedGridEntry.ChunkDataEntry(0, 0, new Random(1L), 0);
        OreDepositDefinition stoneBlob = deposit("test:stone", 0, false, Blocks.GOLD_BLOCK.getDefaultState(), true);
        OreDepositDefinition vein = deposit("test:vein", 0, true, Blocks.IRON_ORE.getDefaultState(), true);
        OreDepositDefinition rejected = deposit("test:reject", 0, true, Blocks.DIAMOND_ORE.getDefaultState(), false);
        OreDepositDefinition unknown = deposit("test:unknown", 0, true, Blocks.STONE.getDefaultState(), true);

        entry.setBlock(2, 10, 3, stoneBlob, 0);
        entry.setBlock(4, 10, 5, vein, 0);
        entry.setBlock(6, 10, 7, rejected, 0);

        assertTrue(entry.populateChunk(world, false));
        assertEquals(Blocks.GOLD_BLOCK.getDefaultState(), world.getBlockState(new BlockPos(2, 10, 3)));
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(new BlockPos(4, 10, 5)));
        assertTrue(entry.populateChunk(world, true));
        assertEquals(Blocks.IRON_ORE.getDefaultState(), world.getBlockState(new BlockPos(4, 10, 5)));
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(new BlockPos(6, 10, 7)));
        assertTrue(entry.getGeneratedBlocks(unknown).isEmpty());
        assertTrue(entry.getGeneratedBlocks(rejected).isEmpty());
        assertEquals(Collections.singletonList(Blocks.IRON_ORE.getDefaultState()), entry.getGeneratedBlocks(vein));
    }

    @Test
    void chunkDataEntryOrdersVeinsByPriorityDescWithNameTieBreak() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        CachedGridEntry.ChunkDataEntry entry = new CachedGridEntry.ChunkDataEntry(0, 0, new Random(1L), 0);
        List<String> order = new ArrayList<>();
        OreDepositDefinition min = recordingDeposit("test:min", Integer.MIN_VALUE, order, Blocks.COAL_ORE.getDefaultState());
        OreDepositDefinition neg = recordingDeposit("test:neg", -5, order, Blocks.REDSTONE_ORE.getDefaultState());
        OreDepositDefinition tieB = recordingDeposit("test:b_tie", 5, order, Blocks.LAPIS_ORE.getDefaultState());
        OreDepositDefinition tieA = recordingDeposit("test:a_tie", 5, order, Blocks.IRON_ORE.getDefaultState());
        OreDepositDefinition max = recordingDeposit("test:max", Integer.MAX_VALUE, order, Blocks.GOLD_ORE.getDefaultState());

        entry.setBlock(1, 12, 1, min, 0);
        entry.setBlock(1, 12, 1, neg, 0);
        entry.setBlock(1, 12, 1, tieB, 0);
        entry.setBlock(1, 12, 1, tieA, 0);
        entry.setBlock(1, 12, 1, max, 0);

        assertTrue(entry.populateChunk(world, true));
        assertEquals(Arrays.asList("test:max", "test:a_tie", "test:b_tie", "test:neg", "test:min"), order);
        assertEquals(Blocks.COAL_ORE.getDefaultState(), world.getBlockState(new BlockPos(1, 12, 1)));
    }

    @Test
    void chunkDataEntryTracksLowestYAndPassesExactLayerOffsetToFiller() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        CachedGridEntry.ChunkDataEntry entry = new CachedGridEntry.ChunkDataEntry(0, 0, new Random(1L), 0);
        // startPrimary = 2, betweenLayers = 0 -> y=11 (layer 0) hits secondary; y=15,18 (layers 4,7) hit primary
        FillerEntry primary = FillerEntry.createSimpleFiller(Blocks.GOLD_ORE.getDefaultState());
        FillerEntry secondary = FillerEntry.createSimpleFiller(Blocks.REDSTONE_ORE.getDefaultState());
        OreDepositDefinition def = OreDepositBuilder.definitionBuilder("test:layer")
                .weight(10).density(1.0f).countAsVein(true)
                .layeredFill(primary, secondary, primary, primary, 3, 2, 0)
                .generationPredicateAny().singleBlockGeneration(1, 1).build();

        entry.setBlock(3, 15, 3, def, 0);
        entry.setBlock(3, 11, 3, def, 0);
        entry.setBlock(3, 18, 3, def, 0);

        assertTrue(entry.populateChunk(world, true));
        assertEquals(Blocks.GOLD_ORE.getDefaultState(), world.getBlockState(new BlockPos(3, 15, 3)));
        assertEquals(Blocks.REDSTONE_ORE.getDefaultState(), world.getBlockState(new BlockPos(3, 11, 3)));
        assertEquals(Blocks.GOLD_ORE.getDefaultState(), world.getBlockState(new BlockPos(3, 18, 3)));
    }

    @Test
    void chunkDataEntryUsesPopulatorForPositiveIndexAndSetsDirtyOnlyOnDirectWrite() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        CachedGridEntry.ChunkDataEntry empty = new CachedGridEntry.ChunkDataEntry(0, 0, new Random(1L), -64);
        assertFalse(empty.populateChunk(world, true));
        assertFalse(world.getChunk(0, 0).needsSaving(false));

        world.setBlockState(new BlockPos(4, 10, 5), Blocks.STONE.getDefaultState(), 16);
        world.getChunk(0, 0).setModified(false);
        CachedGridEntry.ChunkDataEntry direct = new CachedGridEntry.ChunkDataEntry(0, 0, new Random(1L), 0);
        direct.setBlock(4, 10, 5, deposit("test:dirty", 0, true, Blocks.IRON_ORE.getDefaultState(), true), 0);
        assertTrue(direct.populateChunk(world, true));
        assertTrue(world.getChunk(0, 0).needsSaving(false));

        Fluid fluid = RecipeUnitTestFixtures.testFluid("test_gt_chunk_fluid");
        BlockFluidBase fluidBlock = new BlockFluidClassic(fluid, Material.WATER);
        OreDepositDefinition pop = OreDepositBuilder.definitionBuilder("test:pop")
                .weight(10).density(1.0f).simpleFill(Blocks.IRON_ORE.getDefaultState())
                .fluidSpring(fluidBlock.getDefaultState(), 1.0f)
                .singleBlockGeneration(1, 1).generationPredicateAny().build();
        CachedGridEntry.ChunkDataEntry popEntry = new CachedGridEntry.ChunkDataEntry(1, 0, new Random(1L), 0);
        popEntry.setBlock(3, 15, 3, pop, 3);
        popEntry.setBlock(3, 11, 3, pop, 1);
        assertTrue(popEntry.populateChunk(world, true));
        assertEquals(2, world.getBlockState(new BlockPos(19, 15, 3)).getValue(BlockFluidBase.LEVEL));
        assertEquals(0, world.getBlockState(new BlockPos(19, 11, 3)).getValue(BlockFluidBase.LEVEL));
    }

    @Test
    void chunkDataEntryUnpacksCoordinatesWithNegativeMinY() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        CachedGridEntry.ChunkDataEntry extended = new CachedGridEntry.ChunkDataEntry(1, -1, new Random(1L), -64);
        OreDepositDefinition def = deposit("test:ext", 0, true, Blocks.QUARTZ_BLOCK.getDefaultState(), true);
        extended.setBlock(4, 18, 9, def, 0);
        assertTrue(extended.populateChunk(world, true));
        assertEquals(Blocks.QUARTZ_BLOCK.getDefaultState(), world.getBlockState(new BlockPos(20, 18, -7)));
    }

    private static OreDepositDefinition recordingDeposit(String name, int priority, List<String> order,
                                                         IBlockState state) {
        FillerEntry recorder = new FillerEntry() {
            @Override
            public IBlockState apply(IBlockState src, IBlockAccess access, BlockPos pos) {
                order.add(name);
                return state;
            }

            @Override
            public Collection<IBlockState> getPossibleResults() {
                return Collections.singletonList(state);
            }
        };
        return OreDepositBuilder.definitionBuilder(name)
                .weight(10).density(1.0f).priority(priority).countAsVein(true)
                .ignoreBedrockFill(recorder)
                .generationPredicateAny().singleBlockGeneration(1, 1).build();
    }

    private static OreDepositDefinition deposit(String name, int priority, boolean isVein,
                                                IBlockState fill, boolean acceptAll) {
        return OreDepositBuilder.definitionBuilder(name)
                .weight(10)
                .density(1.0f)
                .priority(priority)
                .countAsVein(isVein)
                .simpleFill(fill)
                .generationPredicate((state, w, pos) -> acceptAll)
                .singleBlockGeneration(1, 1)
                .build();
    }
}
