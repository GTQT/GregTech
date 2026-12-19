package gregtech.api.worldgen.config;

import gregtech.api.modules.IModuleManager;
import gregtech.api.util.WorldBlockPredicate;
import gregtech.api.worldgen.filler.BlockFiller;
import gregtech.api.worldgen.populator.IVeinPopulator;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fluids.Fluid;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

class DepositDefinitionEqualsTest {

    private static IModuleManager prevModuleManager;
    private static Fluid fluidA;
    private static Fluid fluidB;

    @BeforeAll
    static void initFluids() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        fluidA = RecipeUnitTestFixtures.testFluid("ut_def_eq_a");
        fluidB = RecipeUnitTestFixtures.testFluid("ut_def_eq_b");
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void oreDepositEqualsDistinguishesCoreScalarAndRangeFields() {
        OreDepositDefinition base = baseOre();
        assertEquals(base, base);
        assertNotEquals(0, base.hashCode());
        assertNotEquals(base, null);
        assertNotEquals(base, new BedrockFluidDepositDefinition("ore_a"));
        assertDiffers(base, d -> d.setWeight(99));
        assertDiffers(base, d -> d.setDensity(0.9f));
        assertDiffers(base, d -> d.setPriority(3));
        assertDiffers(base, d -> d.setCountAsVein(false));
        assertDiffers(base, d -> d.setHeightLimit(12, 80));
        assertDiffers(base, d -> d.setDeepHeightLimit(-30, 120));
        assertDiffers(base, d -> d.setAssignedName("other.key"));
        assertDiffers(base, d -> d.setDescription("other desc"));
    }

    @Test
    void oreDepositEqualsDistinguishesNameCallbacksAndExposesGetters() {
        OreDepositDefinition base = baseOre();
        OreDepositDefinition otherName = baseOreWithName("ore_b");
        assertNotEquals(base, otherName);
        assertDiffers(base, d -> d.setBiomeWeightModifier(b -> 7));
        assertDiffers(base, d -> d.setDimensionFilter(wp -> false));
        assertDiffers(base, d -> d.setGenerationPredicate((s, w, p) -> false));
        assertDiffers(base, d -> d.setVeinPopulator(mock(IVeinPopulator.class)));

        OreDepositDefinition copy = baseOre();
        assertEquals(base, copy);
        assertEquals(base.hashCode(), copy.hashCode());
        assertArrayEquals(new int[] { 10, 80 }, base.getHeightLimit());
        assertEquals(0, OreDepositDefinition.NO_BIOME_INFLUENCE.apply(null));
        BlockFiller filler = mock(BlockFiller.class);
        base.setBlockFiller(filler);
        assertSame(filler, base.getBlockFiller());
    }

    @Test
    void fluidDepositEqualsDistinguishesAllFieldsAndExposesYieldArray() {
        BedrockFluidDepositDefinition base = baseFluid("fluid_a");
        BedrockFluidDepositDefinition copy = baseFluid("fluid_a");
        assertEquals(base, base);
        assertEquals(base, copy);
        assertEquals(base.hashCode(), copy.hashCode());
        assertNotEquals(0, base.hashCode());
        assertNotEquals(base, null);
        assertNotEquals(base, baseOre());
        assertNotEquals(base, baseFluid("fluid_b"));
        assertArrayEquals(new int[] { 10, 20 }, base.getYields());
        assertFluidDiffers(base, d -> d.setWeight(2));
        assertFluidDiffers(base, d -> d.setYields(11, 20));
        assertFluidDiffers(base, d -> d.setDepletionAmount(9));
        assertFluidDiffers(base, d -> d.setDepletionChance(55));
        assertFluidDiffers(base, d -> d.setStoredFluid(fluidB));
        assertFluidDiffers(base, d -> d.setAssignedName("other"));
        assertFluidDiffers(base, d -> d.setDescription("other"));
        assertFluidDiffers(base, d -> d.setDepletedYield(9));
        assertFluidDiffers(base, d -> d.setBiomeWeightModifier(b -> 1));
        assertFluidDiffers(base, d -> d.setDimensionFilter(wp -> false));
    }

    private static OreDepositDefinition baseOre() {
        return baseOreWithName("ore_a");
    }

    private static OreDepositDefinition baseOreWithName(String name) {
        Function<Biome, Integer> mod = OreDepositDefinition.NO_BIOME_INFLUENCE;
        Predicate<WorldProvider> dim = OreDepositDefinition.PREDICATE_SURFACE_WORLD;
        WorldBlockPredicate pred = OreDepositDefinition.PREDICATE_STONE_TYPE;
        OreDepositDefinition d = new OreDepositDefinition(name);
        d.setWeight(10);
        d.setDensity(0.5f);
        d.setPriority(1);
        d.setCountAsVein(true);
        d.setHeightLimit(10, 80);
        d.setDeepHeightLimit(-32, 120);
        d.setAssignedName("key");
        d.setDescription("desc");
        d.setBiomeWeightModifier(mod);
        d.setDimensionFilter(dim);
        d.setGenerationPredicate(pred);
        return d;
    }

    private static BedrockFluidDepositDefinition baseFluid(String name) {
        BedrockFluidDepositDefinition d = new BedrockFluidDepositDefinition(name);
        d.setWeight(10);
        d.setYields(10, 20);
        d.setDepletionAmount(3);
        d.setDepletionChance(25);
        d.setStoredFluid(fluidA);
        d.setAssignedName("key");
        d.setDescription("desc");
        d.setDepletedYield(4);
        d.setBiomeWeightModifier(OreDepositDefinition.NO_BIOME_INFLUENCE);
        d.setDimensionFilter(OreDepositDefinition.PREDICATE_SURFACE_WORLD);
        return d;
    }

    private static void assertDiffers(OreDepositDefinition base, Consumer<OreDepositDefinition> mutator) {
        OreDepositDefinition copy = baseOre();
        mutator.accept(copy);
        assertNotEquals(base, copy);
        assertNotEquals(base.hashCode(), copy.hashCode());
    }

    private static void assertFluidDiffers(BedrockFluidDepositDefinition base,
                                           Consumer<BedrockFluidDepositDefinition> mutator) {
        BedrockFluidDepositDefinition copy = baseFluid("fluid_a");
        mutator.accept(copy);
        assertNotEquals(base, copy);
        assertNotEquals(base.hashCode(), copy.hashCode());
    }
}
