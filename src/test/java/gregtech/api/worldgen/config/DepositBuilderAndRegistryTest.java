package gregtech.api.worldgen.config;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler;
import gregtech.api.worldgen.filler.BlacklistedBlockFiller;
import gregtech.api.worldgen.filler.FillerEntry;
import gregtech.api.worldgen.filler.LayeredBlockFiller;
import gregtech.api.worldgen.filler.SimpleBlockFiller;
import gregtech.api.worldgen.populator.FluidBallPopulator;
import gregtech.api.worldgen.populator.FluidSpringPopulator;
import gregtech.api.worldgen.populator.SurfaceBlockPopulator;
import gregtech.api.worldgen.populator.SurfaceRockPopulator;
import gregtech.api.worldgen.shape.EllipsoidGenerator;
import gregtech.api.worldgen.shape.LayeredGenerator;
import gregtech.api.worldgen.shape.PlateGenerator;
import gregtech.api.worldgen.shape.SlabGenerator;
import gregtech.api.worldgen.shape.SphereGenerator;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.world.WorldProviderEnd;
import net.minecraftforge.fluids.Fluid;

import org.apache.commons.lang3.tuple.Pair;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DepositBuilderAndRegistryTest {

    private static IModuleManager prevModuleManager;
    private static Fluid testFluid;

    @BeforeAll
    static void initRegistries() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        testFluid = RecipeUnitTestFixtures.testFluid("ut_builder_registry_fluid");
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void oreBuilderConfiguresPopulatorsShapesAndFillers() {
        FillerEntry stone = FillerEntry.createSimpleFiller(Blocks.STONE.getDefaultState());
        OreDepositDefinition layered = baseOre("ut:layered").surfaceRock(null)
                .layeredGeneration(2, 4).layeredFill(stone, stone, stone, stone, 4, 3, 2).build();
        assertInstanceOf(SurfaceRockPopulator.class, layered.getVeinPopulator());
        assertInstanceOf(LayeredGenerator.class, layered.getShapeGenerator());
        assertInstanceOf(LayeredBlockFiller.class, layered.getBlockFiller());

        OreDepositDefinition sphere = baseOre("ut:sphere").surfaceBlock(Blocks.STONE.getDefaultState())
                .sphereGeneration(2, 4).vanillaStoneSphereFill(Blocks.STONE.getDefaultState()).build();
        assertInstanceOf(SurfaceBlockPopulator.class, sphere.getVeinPopulator());
        assertInstanceOf(SphereGenerator.class, sphere.getShapeGenerator());
        assertInstanceOf(BlacklistedBlockFiller.class, sphere.getBlockFiller());

        OreDepositDefinition spring = baseOre("ut:spring").fluidSpring(Blocks.WATER.getDefaultState(), 0.5f)
                .ellipsoidGeneration(2, 4).weightRandomFill(Collections.singletonList(Pair.of(5, stone))).build();
        assertInstanceOf(FluidSpringPopulator.class, spring.getVeinPopulator());
        assertInstanceOf(EllipsoidGenerator.class, spring.getShapeGenerator());
        assertInstanceOf(SimpleBlockFiller.class, spring.getBlockFiller());

        OreDepositDefinition plate = baseOre("ut:plate").fluidBall(Blocks.WATER.getDefaultState(), 0.2f)
                .plateGeneration(1, 2, 1, 2, 1, 2).build();
        assertInstanceOf(FluidBallPopulator.class, plate.getVeinPopulator());
        assertInstanceOf(PlateGenerator.class, plate.getShapeGenerator());

        OreDepositDefinition slab = baseOre("ut:slab").slabGeneration(2, 4).build();
        assertInstanceOf(SlabGenerator.class, slab.getShapeGenerator());
    }

    @Test
    void fluidBuilderClampsChanceCopiesMetadataAndRegistersInRegistry() {
        Map<BedrockFluidDepositDefinition, Integer> prevVeins = new LinkedHashMap<>(BedrockFluidVeinHandler.veinList);
        WorldGenRegistry registry = new WorldGenRegistry();
        try {
            BedrockFluidDepositBuilder.definitionBuilder("ut:neg_chance")
                    .fluid(testFluid).weight(10).depletion(1, -15, 2)
                    .translationKey("ut.fluid.key").description("ut fluid desc")
                    .dimensionId(0).dimensionName("the_end")
                    .biomeWeightModifierDictionary(Collections.singletonMap("sandy", 10))
                    .biomeWeightModifierMap(Collections.singletonMap("minecraft:plains", 20))
                    .buildAndRegister(registry);
            BedrockFluidDepositDefinition built = BedrockFluidVeinHandler.veinList.keySet().stream()
                    .filter(d -> d.getDepositName().equals("ut:neg_chance")).findFirst().get();
            assertEquals(10, BedrockFluidVeinHandler.veinList.get(built));
            assertEquals(0, built.getDepletionChance());
            assertEquals(2, built.getDepletedYield());
            assertEquals("ut.fluid.key", built.getAssignedName());
            assertEquals("ut fluid desc", built.getDescription());
            assertTrue(built.getDimensionFilter().test(new WorldProviderEnd()));
            assertEquals(20, built.getBiomeWeightModifier().apply(Biomes.PLAINS));
            assertTrue(registry.getRegisteredBedrockVeinDeposits().contains(built));
        } finally {
            BedrockFluidVeinHandler.veinList.clear();
            BedrockFluidVeinHandler.veinList.putAll(prevVeins);
            BedrockFluidVeinHandler.recalculateChances(true);
        }
    }

    @Test
    void depositBuilderSupportsCustomDefinitionAndDimensionFilter() {
        CustomBuilder custom = new CustomBuilder("x");
        assertEquals("x", custom.weight(5).dimensionFilter(wp -> true).build().getDepositName());
        assertTrue(custom.dimensionFilter.test(new WorldProviderEnd()));
    }

    private static OreDepositBuilder baseOre(String name) {
        return OreDepositBuilder.definitionBuilder(name)
                .weight(10)
                .density(0.5f)
                .simpleFill(Blocks.STONE.getDefaultState())
                .singleBlockGeneration(1, 2);
    }

    private static final class CustomBuilder extends DepositBuilder<CustomBuilder, IWorldgenDefinition> {

        private CustomBuilder(String depositName) {
            super(depositName);
        }

        @Override public CustomBuilder getThis() { return this; }
        @Override public IWorldgenDefinition createDefinition() { return () -> depositName; }
        @Override public void verifyProperties() {}
    }
}
