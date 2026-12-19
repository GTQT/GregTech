package gregtech.api.worldgen.populator;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.generator.GridEntryInfo;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FluidPopulatorTest {

    private static IModuleManager prevModules;
    private static BlockFluidBase testFluidBlock;

    @BeforeAll
    static void registerVanilla() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        Fluid fluid = RecipeUnitTestFixtures.testFluid("test_gt_pop_fluid");
        testFluidBlock = new BlockFluidClassic(fluid, Material.WATER);
    }

    @AfterAll
    static void restoreModules() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    @Test
    void fluidBallNormalizesSourceLevelAndReturnsRequestedIndexLevel() {
        IBlockState flowing = testFluidBlock.getDefaultState().withProperty(BlockFluidBase.LEVEL, 4);
        FluidBallPopulator pop = new FluidBallPopulator(flowing, 0.5f);
        assertEquals(0, pop.getFluidState().getValue(BlockFluidBase.LEVEL));
        assertEquals(2, pop.getBlockByIndex(null, BlockPos.ORIGIN, 2).getValue(BlockFluidBase.LEVEL));
    }

    @Test
    void fluidBallSkipsWhenChanceCheckFails() {
        FluidBallPopulator pop = new FluidBallPopulator(testFluidBlock.getDefaultState(), 0.0f);
        Random fail = new Random() {
            @Override
            public float nextFloat() {
                return 0.1f;
            }
        };
        List<BlockPos> placed = new ArrayList<>();
        pop.populateBlockBuffer(fail, mock(GridEntryInfo.class), (x, y, z, idx) -> placed.add(new BlockPos(x, y, z)),
                new OreDepositDefinition("test:ball_skip"));
        assertTrue(placed.isEmpty());
    }

    @Test
    void fluidBallPlacesRelativeSphereWithoutDoubleAddingCenterY() {
        OreDepositDefinition def = new OreDepositDefinition("test:ball");
        GridEntryInfo info = mock(GridEntryInfo.class);
        when(info.getCenterPos(def)).thenReturn(new BlockPos(10, 45, 20));
        FluidBallPopulator pop = new FluidBallPopulator(testFluidBlock.getDefaultState(), 1.0f);
        Random radius3 = new Random() {
            @Override
            public float nextFloat() {
                return 0.0f;
            }

            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        Set<BlockPos> placed = new HashSet<>();
        pop.populateBlockBuffer(radius3, info, (x, y, z, idx) -> {
            assertEquals(0, idx);
            return placed.add(new BlockPos(x, y, z));
        }, def);
        assertEquals(123, placed.size());
        assertTrue(placed.contains(new BlockPos(0, 0, 0)));
        assertTrue(placed.stream().allMatch(p -> p.getX() * p.getX() + p.getY() * p.getY() + p.getZ() * p.getZ() <= 9));
        assertTrue(placed.stream().noneMatch(p -> p.getY() > 3 || p.getY() < -3));
    }

    @Test
    void fluidSpringNormalizesSourceLevelAndSkipsWhenChanceFails() {
        IBlockState flowing = testFluidBlock.getDefaultState().withProperty(BlockFluidBase.LEVEL, 5);
        FluidSpringPopulator pop = new FluidSpringPopulator(flowing, 0.0f);
        assertEquals(0, pop.getFluidState().getValue(BlockFluidBase.LEVEL));
        assertEquals(3, pop.getBlockByIndex(null, BlockPos.ORIGIN, 3).getValue(BlockFluidBase.LEVEL));
        Random fail = new Random() {
            @Override
            public float nextFloat() {
                return 0.5f;
            }
        };
        List<BlockPos> placed = new ArrayList<>();
        pop.populateBlockBuffer(fail, mock(GridEntryInfo.class), (x, y, z, idx) -> placed.add(new BlockPos(x, y, z)),
                new OreDepositDefinition("test:spring_skip"));
        assertTrue(placed.isEmpty());
    }

    @Test
    void fluidSpringBuildsUndergroundCrossAndAboveGroundColumn() {
        OreDepositDefinition def = new OreDepositDefinition("test:spring");
        GridEntryInfo info = mock(GridEntryInfo.class);
        when(info.getTerrainHeight()).thenReturn(63);
        when(info.getCenterPos(def)).thenReturn(new BlockPos(0, 60, 0));
        FluidSpringPopulator pop = new FluidSpringPopulator(testFluidBlock.getDefaultState(), 1.0f);
        Random minHeight = new Random() {
            @Override
            public float nextFloat() {
                return 0.0f;
            }

            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        Set<BlockPos> placed = new HashSet<>();
        pop.populateBlockBuffer(minHeight, info, (x, y, z, idx) -> {
            assertEquals(0, idx);
            return placed.add(new BlockPos(x, y, z));
        }, def);
        // underground=3 -> 3*5 = 15 blocks; above=6 -> 6 blocks; total = 21
        assertEquals(21, placed.size());
        assertTrue(placed.contains(new BlockPos(1, 3, 0)));
        assertTrue(placed.contains(new BlockPos(0, 9, 0)));
        assertTrue(placed.stream().noneMatch(p -> p.getY() > 3 && (p.getX() != 0 || p.getZ() != 0)));
    }

    @Test
    void fluidBallAndSpringAcceptExactChanceBoundaryAndMaxRoll() {
        Random exactHalfMaxRoll = new Random() {
            @Override public float nextFloat() { return 0.5f; }
            @Override public int nextInt(int bound) { return bound - 1; }
        };
        OreDepositDefinition def = new OreDepositDefinition("test:ball_max");
        GridEntryInfo info = mock(GridEntryInfo.class);
        when(info.getTerrainHeight()).thenReturn(63);
        when(info.getCenterPos(def)).thenReturn(new BlockPos(0, 60, 0));

        Set<BlockPos> ballPlaced = new HashSet<>();
        new FluidBallPopulator(testFluidBlock.getDefaultState(), 0.5f)
                .populateBlockBuffer(exactHalfMaxRoll, info, (x, y, z, idx) -> ballPlaced.add(new BlockPos(x, y, z)), def);
        assertTrue(ballPlaced.contains(new BlockPos(5, 0, 0)));
        assertTrue(ballPlaced.contains(new BlockPos(0, -5, 0)));
        assertTrue(ballPlaced.stream().allMatch(p -> p.getX() * p.getX() + p.getY() * p.getY() + p.getZ() * p.getZ() <= 25));

        Set<BlockPos> springPlaced = new HashSet<>();
        new FluidSpringPopulator(testFluidBlock.getDefaultState(), 0.5f)
                .populateBlockBuffer(exactHalfMaxRoll, info, (x, y, z, idx) -> springPlaced.add(new BlockPos(x, y, z)), def);
        // underground=3 -> 3*5=15; above=6+2=8; total=23, top y=11
        assertEquals(23, springPlaced.size());
        assertTrue(springPlaced.contains(new BlockPos(0, 11, 0)));
        assertFalse(springPlaced.contains(new BlockPos(0, 12, 0)));
    }
}
