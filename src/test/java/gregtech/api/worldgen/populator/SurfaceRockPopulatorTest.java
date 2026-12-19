package gregtech.api.worldgen.populator;

import gregtech.api.unification.material.Material;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.generator.GridEntryInfo;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldType;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SurfaceRockPopulatorTest {

    @BeforeAll
    static void registerVanilla() {
        Bootstrap.register();
    }

    @Test
    void findSpawnHeightRequiresTenAirOrFoliageBlocksAboveSolidSurface() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        // Solid stone at y=40, leaves at y=55 (sets top segment above y=55, 14 gap blocks)
        world.setBlockState(new BlockPos(4, 40, 4), Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(new BlockPos(4, 55, 4), Blocks.LEAVES.getDefaultState(), 16);
        assertEquals(new BlockPos(4, 41, 4), SurfaceRockPopulator.findSpawnHeight(world, new BlockPos(4, 0, 4)));

        // Overhang at y=45 leaves >=10 air/vine blocks above y=45 -> returns y=46
        world.setBlockState(new BlockPos(5, 40, 5), Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(new BlockPos(5, 45, 5), Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(new BlockPos(5, 60, 5), Blocks.VINE.getDefaultState(), 16);
        assertEquals(new BlockPos(5, 46, 5), SurfaceRockPopulator.findSpawnHeight(world, new BlockPos(5, 0, 5)));

        // Completely empty column stops at y=20
        assertEquals(new BlockPos(6, 20, 6), SurfaceRockPopulator.findSpawnHeight(world, new BlockPos(6, 0, 6)));
    }

    @Test
    void findSpawnHeightEnforcesExactNineVersusTenAirBlockBoundary() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        // Chunk (2, 0): topFilledSegment = 32, scan starts at 48 -> stone at 47, air 46..38 (9 blocks)
        world.setBlockState(new BlockPos(32, 37, 0), Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(new BlockPos(32, 47, 0), Blocks.STONE.getDefaultState(), 16);
        assertEquals(new BlockPos(32, 20, 0), SurfaceRockPopulator.findSpawnHeight(world, new BlockPos(32, 0, 0)));

        // Chunk (3, 0): stone at 47, air 46..37 (10 blocks) -> stops on stone at 36 and returns 37
        world.setBlockState(new BlockPos(48, 36, 0), Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(new BlockPos(48, 47, 0), Blocks.STONE.getDefaultState(), 16);
        assertEquals(new BlockPos(48, 37, 0), SurfaceRockPopulator.findSpawnHeight(world, new BlockPos(48, 0, 0)));
    }

    @Test
    void surfaceRockPopulatorExposesMaterialAndRejectsY20Y21LeavesAndActualHeight() throws Exception {
        Material mat = mock(Material.class);
        SurfaceRockPopulator pop = new SurfaceRockPopulator(mat);
        assertSame(mat, pop.getMaterial());

        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        Field netherField = WorldProvider.class.getDeclaredField("nether");
        netherField.setAccessible(true);
        netherField.setBoolean(world.provider, true); // getActualHeight() == 128

        // y == 20 rejected
        world.setBlockState(new BlockPos(10, 19, 10), Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(new BlockPos(10, 20, 10), Blocks.WATER.getDefaultState(), 16);
        pop.generateSurfaceRock(world, new BlockPos(10, 0, 10));
        assertEquals(Blocks.WATER.getDefaultState(), world.getBlockState(new BlockPos(10, 20, 10)));

        // y == 21 passes <= 20 guard, rejected by non-replaceable leaves
        world.setBlockState(new BlockPos(11, 20, 10), Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(new BlockPos(11, 21, 10), Blocks.LEAVES.getDefaultState(), 16);
        world.setBlockState(new BlockPos(11, 38, 10), Blocks.LEAVES.getDefaultState(), 16);
        pop.generateSurfaceRock(world, new BlockPos(11, 0, 10));
        assertEquals(Blocks.LEAVES.getDefaultState(), world.getBlockState(new BlockPos(11, 21, 10)));

        // y == 128 rejected by >= actualHeight
        world.setBlockState(new BlockPos(12, 127, 10), Blocks.STONE.getDefaultState(), 16);
        world.setBlockState(new BlockPos(12, 145, 10), Blocks.LEAVES.getDefaultState(), 16);
        pop.generateSurfaceRock(world, new BlockPos(12, 0, 10));
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(new BlockPos(12, 128, 10)));
    }

    @Test
    void surfaceRockPopulatorExitsEarlyForFlatEmptyOrNonOreBlocks() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        OreDepositDefinition def = new OreDepositDefinition("test:rock");
        GridEntryInfo info = mock(GridEntryInfo.class);
        SurfaceRockPopulator pop = new SurfaceRockPopulator(null);

        when(info.getGeneratedBlocks(def, 0, 0)).thenReturn(Collections.emptyList());
        pop.populateChunk(world, 0, 0, new Random(1L), def, info);

        when(info.getGeneratedBlocks(def, 0, 0)).thenReturn(
                Arrays.asList(Blocks.STONE.getDefaultState(), Blocks.WATER.getDefaultState()));
        pop.populateChunk(world, 0, 0, new Random(1L), def, info);

        world.getWorldInfo().setTerrainType(WorldType.FLAT);
        pop.populateChunk(world, 0, 0, new Random(1L), def, info);
        pop.generateSurfaceRock(world, new BlockPos(6, 0, 6));
        assertEquals(Blocks.AIR.getDefaultState(), world.getBlockState(new BlockPos(6, 20, 6)));
    }
}
