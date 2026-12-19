package gregtech.api.worldgen.bedrockFluids;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.config.BedrockFluidDepositBuilder;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockFluidVeinHandlerTest {

    private static IModuleManager prevModuleManager;
    private static Fluid testFluid;
    private Map<BedrockFluidDepositDefinition, Integer> prevVeins;
    private Map<ChunkPosDimension, BedrockFluidVeinHandler.FluidVeinWorldEntry> prevCache;
    private int prevVersion;

    @BeforeAll
    static void initRegistries() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        testFluid = RecipeUnitTestFixtures.testFluid("ut_bedrock_fluid_handler");
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @BeforeEach
    void snapshotState() {
        prevVeins = new LinkedHashMap<>(BedrockFluidVeinHandler.veinList);
        prevCache = new HashMap<>(BedrockFluidVeinHandler.veinCache);
        prevVersion = BedrockFluidVeinHandler.saveDataVersion;
        BedrockFluidVeinHandler.veinList.clear();
        BedrockFluidVeinHandler.veinCache.clear();
        BedrockFluidVeinHandler.saveDataVersion = BedrockFluidVeinHandler.MAX_FLUID_SAVE_DATA_VERSION;
        BedrockFluidVeinHandler.recalculateChances(true);
    }

    @AfterEach
    void restoreState() {
        BedrockFluidVeinHandler.veinList.clear();
        BedrockFluidVeinHandler.veinList.putAll(prevVeins);
        BedrockFluidVeinHandler.veinCache.clear();
        BedrockFluidVeinHandler.veinCache.putAll(prevCache);
        BedrockFluidVeinHandler.saveDataVersion = prevVersion;
        BedrockFluidVeinHandler.recalculateChances(true);
    }

    @Test
    void remoteWorldReturnsNullOrZeroAndSpringGeneratorExitsSafely() {
        QueuedUnloadTestWorld remote = new QueuedUnloadTestWorld(true);
        assertNull(BedrockFluidVeinHandler.getFluidVeinWorldEntry(remote, 4, 4));
        assertEquals(0, BedrockFluidVeinHandler.getFluidYield(remote, 4, 4));
        assertEquals(0, BedrockFluidVeinHandler.getDepletedFluidYield(remote, 4, 4));
        assertEquals(0, BedrockFluidVeinHandler.getOperationsRemaining(remote, 4, 4));
        assertNull(BedrockFluidVeinHandler.getFluidInChunk(remote, 4, 4));
        BedrockFluidVeinHandler.depleteVein(remote, 4, 4, 10, true);
        BedrockFluidSpringGenerator.INSTANCE.generate(new Random(1L), 0, 0, remote, null, null);
        BedrockFluidSpringGenerator.INSTANCE.generate(new Random(1L), 4, 4, remote, null, null);
    }

    @Test
    void totalWeightCachesPerDimensionAndBiomeAndInvalidatesOnAdd() {
        WorldProviderSurface provider = new WorldProviderSurface();
        provider.setDimension(0);
        assertEquals(0, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidDepositBuilder.definitionBuilder("ut/zero_weight")
                .fluid(testFluid).weight(5).biomeWeightModifier(b -> -10).build();
        assertEquals(0, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidDepositBuilder.definitionBuilder("ut/dim_other")
                .fluid(testFluid).weight(100).dimensionId(99).build();
        assertEquals(0, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidDepositBuilder.definitionBuilder("ut/ow_a")
                .fluid(testFluid).weight(15).build();
        assertEquals(15, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidVeinHandler.recalculateChances(true);
        assertEquals(15, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidDepositDefinition direct = BedrockFluidDepositBuilder.definitionBuilder("ut/ow_direct")
                .fluid(testFluid).weight(20).build();
        BedrockFluidVeinHandler.recalculateChances(true);
        assertEquals(35, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidVeinHandler.veinList.remove(direct);
        BedrockFluidVeinHandler.recalculateChances(true);
        assertEquals(15, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
    }

    @Test
    void getFluidVeinWorldEntrySelectsWeightedVeinCachesAndQueriesGetters() {
        BedrockFluidDepositDefinition first = BedrockFluidDepositBuilder.definitionBuilder("ut/first")
                .fluid(testFluid).weight(10).yields(20, 40).depletion(3, 100, 7).build();
        BedrockFluidDepositDefinition second = BedrockFluidDepositBuilder.definitionBuilder("ut/second")
                .fluid(testFluid).weight(10).yields(50, 50).depletion(1, 0, 2).build();
        BedrockFluidVeinHandler.addFluidDeposit(first);
        BedrockFluidVeinHandler.addFluidDeposit(second);
        QueuedUnloadTestWorld world = serverWorld(0, 0, 0);

        BedrockFluidVeinHandler.FluidVeinWorldEntry entry = BedrockFluidVeinHandler.getFluidVeinWorldEntry(world, 0, 0);
        BedrockFluidVeinHandler.FluidVeinWorldEntry cached = BedrockFluidVeinHandler.getFluidVeinWorldEntry(world, 7, 7);
        assertSame(entry, cached);
        assertEquals(BedrockFluidVeinHandler.MAXIMUM_VEIN_OPERATIONS, BedrockFluidVeinHandler.getOperationsRemaining(world, 0, 0));
        assertSame(testFluid, BedrockFluidVeinHandler.getFluidInChunk(world, 0, 0));
        int yield = BedrockFluidVeinHandler.getFluidYield(world, 0, 0);
        assertTrue(yield >= entry.getDefinition().getMinimumYield() && yield <= entry.getDefinition().getMaximumYield());
        assertEquals(entry.getDefinition().getDepletedYield(), BedrockFluidVeinHandler.getDepletedFluidYield(world, 0, 0));
    }

    @Test
    void getFluidVeinWorldEntryHandlesEmptyListAndEqualYieldBounds() {
        QueuedUnloadTestWorld emptyWorld = serverWorld(0, 0, 0);
        BedrockFluidVeinHandler.FluidVeinWorldEntry emptyEntry = BedrockFluidVeinHandler.getFluidVeinWorldEntry(emptyWorld, 0, 0);
        assertNull(emptyEntry.getDefinition());
        assertEquals(0, emptyEntry.getFluidYield());
        assertEquals(0, BedrockFluidVeinHandler.getDepletedFluidYield(emptyWorld, 0, 0));
        assertNull(BedrockFluidVeinHandler.getFluidInChunk(emptyWorld, 0, 0));
        BedrockFluidVeinHandler.depleteVein(emptyWorld, 0, 0, 5, false);

        BedrockFluidVeinHandler.veinCache.clear();
        BedrockFluidDepositBuilder.definitionBuilder("ut/fixed")
                .fluid(testFluid).weight(10).yields(12, 12).build();
        assertEquals(12, BedrockFluidVeinHandler.getFluidYield(emptyWorld, 0, 0));

        BedrockFluidVeinHandler.veinList.clear();
        BedrockFluidVeinHandler.veinCache.clear();
        BedrockFluidDepositBuilder.definitionBuilder("ut/narrow")
                .fluid(testFluid).weight(10).yields(100, 101).build();
        assertEquals(100, BedrockFluidVeinHandler.getFluidYield(emptyWorld, 0, 0));
    }

    @Test
    void depleteVeinRespectsIgnoreFlagZeroHundredAndChanceBoundaries() {
        BedrockFluidDepositDefinition always = BedrockFluidDepositBuilder.definitionBuilder("ut/always")
                .fluid(testFluid).weight(10).yields(10, 20).depletion(4, 100, 2).build();
        QueuedUnloadTestWorld world = serverWorld(0, 0, 0);
        BedrockFluidVeinHandler.depleteVein(world, 0, 0, 15, true);
        assertEquals(BedrockFluidVeinHandler.MAXIMUM_VEIN_OPERATIONS - 15,
                BedrockFluidVeinHandler.getOperationsRemaining(world, 0, 0));
        BedrockFluidVeinHandler.depleteVein(world, 0, 0, 99, false);
        assertEquals(BedrockFluidVeinHandler.MAXIMUM_VEIN_OPERATIONS - 19,
                BedrockFluidVeinHandler.getOperationsRemaining(world, 0, 0));

        BedrockFluidDepositDefinition never = BedrockFluidDepositBuilder.definitionBuilder("ut/never")
                .fluid(testFluid).weight(10).yields(10, 20).depletion(5, 0, 2).build();
        BedrockFluidVeinHandler.veinCache.put(new ChunkPosDimension(0, 1, 0),
                new BedrockFluidVeinHandler.FluidVeinWorldEntry(never, 10, 100));
        BedrockFluidVeinHandler.depleteVein(world, 8, 0, 50, false);
        assertEquals(100, BedrockFluidVeinHandler.getOperationsRemaining(world, 8, 0));
        assertSame(always, BedrockFluidVeinHandler.getFluidVeinWorldEntry(world, 0, 0).getDefinition());
    }

    private static QueuedUnloadTestWorld serverWorld(int dim, int chunkX, int chunkZ) {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        world.provider.setDimension(dim);
        world.provider.setWorld(world);
        Chunk chunk = world.chunkAt(new BlockPos(chunkX << 4, 64, chunkZ << 4));
        byte[] biomes = new byte[256];
        Arrays.fill(biomes, (byte) Biome.getIdForBiome(Biomes.PLAINS));
        chunk.setBiomeArray(biomes);
        return world;
    }
}
