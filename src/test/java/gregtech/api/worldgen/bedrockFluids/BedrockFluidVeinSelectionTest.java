package gregtech.api.worldgen.bedrockFluids;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.VeinSelection;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BedrockFluidVeinSelectionTest {

    private static IModuleManager prevModuleManager;
    private static Fluid testFluid;
    private Map<BedrockFluidDepositDefinition, Integer> prevVeins;
    private Map<ChunkPosDimension, BedrockFluidVeinHandler.FluidVeinWorldEntry> prevCache;
    private int prevVersion;

    @BeforeAll
    static void initRegistries() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        testFluid = RecipeUnitTestFixtures.testFluid("ut_bedrock_fluid_selection");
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
    void getFluidVeinWorldEntryReadsBiomeAtShiftedNonZeroChunkCoords() {
        BedrockFluidDepositDefinition desertOnly = BedrockFluidDepositBuilder.definitionBuilder("ut/desert_only")
                .fluid(testFluid).weight(10)
                .biomeWeightModifier(b -> b == Biomes.DESERT ? 90 : -10).build();
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        world.provider.setDimension(0);
        world.provider.setWorld(world);
        fillChunkBiome(world, 1, 2, Biomes.DESERT);
        fillChunkBiome(world, 0, 2, Biomes.PLAINS);
        fillChunkBiome(world, 1, 0, Biomes.PLAINS);
        fillChunkBiome(world, 0, 0, Biomes.PLAINS);
        assertSame(desertOnly, BedrockFluidVeinHandler.getFluidVeinWorldEntry(world, 1, 2).getDefinition());
    }

    @Test
    void getFluidVeinWorldEntrySkipsZeroWeightAndRespectsExactWeightBoundary() {
        BedrockFluidDepositDefinition filtered = BedrockFluidDepositBuilder.definitionBuilder("ut/sel_filtered")
                .fluid(testFluid).weight(100).dimensionId(77).build();
        BedrockFluidDepositDefinition zero = BedrockFluidDepositBuilder.definitionBuilder("ut/sel_zero")
                .fluid(testFluid).weight(5).biomeWeightModifier(b -> -5).build();
        BedrockFluidDepositDefinition first = BedrockFluidDepositBuilder.definitionBuilder("ut/sel_first")
                .fluid(testFluid).weight(1).yields(10, 10).build();
        BedrockFluidDepositDefinition second = BedrockFluidDepositBuilder.definitionBuilder("ut/sel_second")
                .fluid(testFluid).weight(1).yields(10, 10).build();
        BedrockFluidVeinHandler.veinList.clear();
        BedrockFluidVeinHandler.veinList.put(filtered, 100);
        BedrockFluidVeinHandler.veinList.put(zero, 5);
        BedrockFluidVeinHandler.veinList.put(first, 1);
        BedrockFluidVeinHandler.veinList.put(second, 1);
        BedrockFluidVeinHandler.recalculateChances(true);
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        world.provider.setDimension(0);
        world.provider.setWorld(world);
        for (int vx = 0; vx < 8; vx++) {
            fillChunkBiome(world, vx * 8, 0, Biomes.PLAINS);
            int expectedIdx = Math.abs(VeinSelection.query(0L, vx, 0) % 2);
            BedrockFluidDepositDefinition expected = expectedIdx == 0 ? first : second;
            assertSame(expected, BedrockFluidVeinHandler.getFluidVeinWorldEntry(world, vx * 8, 0).getDefinition());
        }
    }

    @Test
    void recalculateChancesClearsCachedTotalWeightAfterDirectListMutation() {
        WorldProviderSurface provider = new WorldProviderSurface();
        provider.setDimension(0);
        BedrockFluidDepositDefinition a = BedrockFluidDepositBuilder.definitionBuilder("ut/recalc_a")
                .fluid(testFluid).weight(10).build();
        assertEquals(10, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidDepositDefinition b = BedrockFluidDepositBuilder.definitionBuilder("ut/recalc_b")
                .fluid(testFluid).weight(25).build();
        BedrockFluidVeinHandler.veinList.put(a, 10);
        BedrockFluidVeinHandler.veinList.put(b, 25);
        assertEquals(35, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
        BedrockFluidVeinHandler.veinList.remove(a);
        BedrockFluidVeinHandler.recalculateChances(true);
        assertEquals(25, BedrockFluidVeinHandler.getTotalWeight(provider, Biomes.PLAINS));
    }

    @Test
    void depleteVeinChanceBoundariesOneAndNinetyNineBehaveProbabilistically() {
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        world.provider.setDimension(0);
        world.provider.setWorld(world);
        BedrockFluidDepositDefinition low = BedrockFluidDepositBuilder.definitionBuilder("ut/chance_1")
                .fluid(testFluid).weight(10).yields(10, 10).depletion(1, 1, 2).build();
        BedrockFluidVeinHandler.veinCache.put(new ChunkPosDimension(0, 0, 0),
                new BedrockFluidVeinHandler.FluidVeinWorldEntry(low, 10, 100));
        for (int i = 0; i < 20; i++) {
            BedrockFluidVeinHandler.depleteVein(world, 0, 0, 0, false);
        }
        assertTrue(BedrockFluidVeinHandler.getOperationsRemaining(world, 0, 0) > 80);

        BedrockFluidDepositDefinition high = BedrockFluidDepositBuilder.definitionBuilder("ut/chance_99")
                .fluid(testFluid).weight(10).yields(10, 10).depletion(1, 99, 2).build();
        BedrockFluidVeinHandler.veinCache.put(new ChunkPosDimension(0, 1, 0),
                new BedrockFluidVeinHandler.FluidVeinWorldEntry(high, 10, 5000));
        for (int i = 0; i < 2000; i++) {
            BedrockFluidVeinHandler.depleteVein(world, 8, 0, 0, false);
        }
        assertTrue(BedrockFluidVeinHandler.getOperationsRemaining(world, 8, 0) > 3000);
    }

    private static void fillChunkBiome(QueuedUnloadTestWorld world, int chunkX, int chunkZ, Biome biome) {
        Chunk chunk = world.chunkAt(new BlockPos(chunkX << 4, 64, chunkZ << 4));
        byte[] biomes = new byte[256];
        Arrays.fill(biomes, (byte) Biome.getIdForBiome(biome));
        chunk.setBiomeArray(biomes);
    }
}
