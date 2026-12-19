package gregtech.api.worldgen.populator;

import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.generator.GridEntryInfo;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldType;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SurfacePopulatorTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void surfaceBlockPopulatorPlacesOnSolidGroundWithAirAboveAndSkipsFlat() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos center = new BlockPos(16, 40, 16);
        prepareColumn(world, 16, 16, 40, Blocks.STONE.getDefaultState(), Blocks.AIR.getDefaultState());
        OreDepositDefinition def = new OreDepositDefinition("test:surface_ok");
        GridEntryInfo info = mock(GridEntryInfo.class);
        when(info.getCenterPos(def)).thenReturn(center);

        IBlockState marker = Blocks.GLOWSTONE.getDefaultState();
        SurfaceBlockPopulator pop = new SurfaceBlockPopulator(marker, 1, 1);
        assertEquals(marker, pop.getBlockState());
        pop.populateChunk(world, 0, 0, new Random(1L), def, info);
        assertEquals(marker, world.getBlockState(new BlockPos(16, 41, 16)));

        world.setBlockState(new BlockPos(16, 41, 16), Blocks.AIR.getDefaultState(), 16);
        world.getWorldInfo().setTerrainType(WorldType.FLAT);
        pop.populateChunk(world, 0, 0, new Random(1L), def, info);
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(new BlockPos(16, 41, 16)));
    }

    @Test
    void surfaceBlockPopulatorRejectsLeavesLiquidAndGlassTargets() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        BlockPos leavesPos = new BlockPos(10, 40, 10);
        prepareColumn(world, 10, 10, 40, Blocks.STONE.getDefaultState(), Blocks.LEAVES.getDefaultState());
        BlockPos liquidPos = new BlockPos(11, 19, 10);
        world.setBlockState(liquidPos, Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(liquidPos.up(), Blocks.WATER.getDefaultState(), 16);
        BlockPos glassPos = new BlockPos(12, 40, 10);
        prepareColumn(world, 12, 10, 40, Blocks.GLASS.getDefaultState(), Blocks.AIR.getDefaultState());
        OreDepositDefinition def = new OreDepositDefinition("test:surface_reject");
        GridEntryInfo info = mock(GridEntryInfo.class);
        SurfaceBlockPopulator pop = new SurfaceBlockPopulator(Blocks.GOLD_BLOCK.getDefaultState());

        when(info.getCenterPos(def)).thenReturn(leavesPos);
        pop.populateChunk(world, 0, 0, new Random(2L), def, info);
        assertEquals(Blocks.LEAVES.getDefaultState(), world.getBlockState(leavesPos.up()));
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(leavesPos.up(2)));

        when(info.getCenterPos(def)).thenReturn(liquidPos);
        pop.populateChunk(world, 0, 0, new Random(2L), def, info);
        assertEquals(Blocks.WATER.getDefaultState(), world.getBlockState(liquidPos.up()));

        when(info.getCenterPos(def)).thenReturn(glassPos);
        pop.populateChunk(world, 0, 0, new Random(2L), def, info);
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(glassPos.up()));
    }

    @Test
    void surfaceBlockPopulatorRejectsAtActualHeightAndAllowsOneBelow() throws Exception {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        Field netherField = WorldProvider.class.getDeclaredField("nether");
        netherField.setAccessible(true);
        netherField.setBoolean(world.provider, true); // getActualHeight() == 128

        BlockPos tooHigh = new BlockPos(13, 127, 10);
        prepareColumn(world, 13, 10, 127, Blocks.STONE.getDefaultState(), Blocks.AIR.getDefaultState());
        BlockPos justBelow = new BlockPos(14, 126, 10);
        prepareColumn(world, 14, 10, 126, Blocks.STONE.getDefaultState(), Blocks.AIR.getDefaultState());
        OreDepositDefinition def = new OreDepositDefinition("test:surface_height");
        GridEntryInfo info = mock(GridEntryInfo.class);
        SurfaceBlockPopulator pop = new SurfaceBlockPopulator(Blocks.GOLD_BLOCK.getDefaultState(), 1, 1);

        when(info.getCenterPos(def)).thenReturn(tooHigh);
        pop.populateChunk(world, 0, 0, new Random(1L), def, info);
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(tooHigh.up()));

        when(info.getCenterPos(def)).thenReturn(justBelow);
        pop.populateChunk(world, 0, 0, new Random(1L), def, info);
        assertEquals(Blocks.GOLD_BLOCK.getDefaultState(), world.getBlockState(justBelow.up()));
    }

    @Test
    void surfaceBlockPopulatorScattersBlocksInsideNonZeroChunkOffset() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        // chunk (2, -1) -> baseX = 40, baseZ = -8, target area [40..55] x [-8..7]
        for (int x = 40; x <= 55; x++) {
            for (int z = -8; z <= 7; z++) {
                prepareColumn(world, x, z, 40, Blocks.STONE.getDefaultState(), Blocks.AIR.getDefaultState());
            }
        }
        prepareColumn(world, 0, 0, 40, Blocks.GLASS.getDefaultState(), Blocks.AIR.getDefaultState());
        OreDepositDefinition def = new OreDepositDefinition("test:surface_scatter");
        GridEntryInfo info = mock(GridEntryInfo.class);
        when(info.getCenterPos(def)).thenReturn(new BlockPos(0, 40, 0));
        int[] seq = { 2, 0, 0, 5, 3, 10, 12, 15, 15 };
        Random fixed = new Random() {
            private int idx;
            @Override public int nextInt(int bound) { return seq[idx++]; }
        };
        IBlockState marker = Blocks.GOLD_BLOCK.getDefaultState();
        new SurfaceBlockPopulator(marker, 2, 5).populateChunk(world, 2, -1, fixed, def, info);
        Set<BlockPos> expected = new HashSet<>(Arrays.asList(
                new BlockPos(40, 41, -8), new BlockPos(45, 41, -5),
                new BlockPos(50, 41, 4), new BlockPos(55, 41, 7)));
        assertEquals(expected, findPlaced(world, marker, 40, 55, -8, 7, 41));
    }

    @Test
    void surfaceBlockPopulatorResetsCounterAcrossCallsAndSkipsZeroMax() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        prepareColumn(world, 16, 16, 40, Blocks.STONE.getDefaultState(), Blocks.AIR.getDefaultState());
        OreDepositDefinition def = new OreDepositDefinition("test:surface_reset");
        GridEntryInfo info = mock(GridEntryInfo.class);
        when(info.getCenterPos(def)).thenReturn(new BlockPos(16, 40, 16));

        SurfaceBlockPopulator zero = new SurfaceBlockPopulator(Blocks.GOLD_BLOCK.getDefaultState(), 0, 0);
        zero.populateChunk(world, 0, 0, new Random(1L), def, info);
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(new BlockPos(16, 41, 16)));

        SurfaceBlockPopulator pop = new SurfaceBlockPopulator(Blocks.GOLD_BLOCK.getDefaultState(), 1, 3);
        pop.populateChunk(world, 5, 5, new Random(1L), def, info);
        assertEquals(Blocks.GOLD_BLOCK.getDefaultState(), world.getBlockState(new BlockPos(16, 41, 16)));
        world.setBlockState(new BlockPos(16, 41, 16), Blocks.AIR.getDefaultState(), 16);
        pop.populateChunk(world, 6, 6, new Random(2L), def, info);
        assertEquals(Blocks.GOLD_BLOCK.getDefaultState(), world.getBlockState(new BlockPos(16, 41, 16)));
    }

    private static Set<BlockPos> findPlaced(LongDistanceTestWorld world, IBlockState marker,
                                            int minX, int maxX, int minZ, int maxZ, int y) {
        Set<BlockPos> found = new HashSet<>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos pos = new BlockPos(x, y, z);
                if (marker.equals(world.getBlockState(pos))) {
                    found.add(pos);
                }
            }
        }
        return found;
    }

    private static void prepareColumn(LongDistanceTestWorld world, int x, int z, int groundY,
                                      IBlockState ground, IBlockState above) {
        world.setBlockState(new BlockPos(x, groundY, z), ground, 16);
        if (above != Blocks.AIR.getDefaultState()) {
            world.setBlockState(new BlockPos(x, groundY + 1, z), above, 16);
        }
        world.setBlockState(new BlockPos(x, groundY + 18, z), Blocks.LEAVES.getDefaultState(), 16);
    }
}
