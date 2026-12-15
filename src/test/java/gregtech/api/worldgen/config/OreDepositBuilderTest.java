package gregtech.api.worldgen.config;

import gregtech.api.util.WorldBlockPredicate;
import gregtech.api.worldgen.generator.WorldHeightCompat;
import gregtech.api.worldgen.shape.ShapeGenerator;
import gregtech.api.worldgen.shape.SingleBlockGenerator;
import gregtech.api.worldgen.shape.SlabGenerator;

import net.minecraft.block.state.IBlockState;
import net.minecraft.world.WorldProviderEnd;
import net.minecraft.world.WorldProviderHell;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.biome.Biome;

import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class OreDepositBuilderTest {

    @Test
    void verifyPropertiesRejectsMissingWeightDensityFillerOrGenerator() {
        IBlockState state = mock(IBlockState.class);

        IllegalStateException noWeight = assertThrows(IllegalStateException.class, () ->
                OreDepositBuilder.definitionBuilder("test:no_weight")
                        .density(0.25f).simpleFill(state).singleBlockGeneration(1, 2).build());
        assertTrue(noWeight.getMessage().contains("weight"));

        IllegalStateException noDensity = assertThrows(IllegalStateException.class, () ->
                OreDepositBuilder.definitionBuilder("test:no_density")
                        .weight(10).simpleFill(state).singleBlockGeneration(1, 2).build());
        assertTrue(noDensity.getMessage().contains("density"));

        IllegalStateException noFiller = assertThrows(IllegalStateException.class, () ->
                OreDepositBuilder.definitionBuilder("test:no_filler")
                        .weight(10).density(0.25f).singleBlockGeneration(1, 2).build());
        assertTrue(noFiller.getMessage().contains("filler"));

        IllegalStateException noGenerator = assertThrows(IllegalStateException.class, () ->
                OreDepositBuilder.definitionBuilder("test:no_gen")
                        .weight(10).density(0.25f).simpleFill(state).build());
        assertTrue(noGenerator.getMessage().contains("generator"));
    }

    @Test
    void defaultDeepHeightLimitScalesFromVanillaBoundsAndPreservesSentinels() {
        OreDepositDefinition unbounded = minimalBuilder("test:unbounded").build();
        assertArrayEquals(new int[] { Integer.MIN_VALUE, Integer.MAX_VALUE }, unbounded.getHeightLimit(false));
        assertArrayEquals(new int[] { Integer.MIN_VALUE, Integer.MAX_VALUE }, unbounded.getHeightLimit(true));

        OreDepositDefinition bounded = minimalBuilder("test:bounded").minHeight(10).maxHeight(80).build();
        assertArrayEquals(new int[] { 10, 80 }, bounded.getHeightLimit(false));
        assertArrayEquals(
                new int[] { WorldHeightCompat.scaleToExtendedHeight(10), WorldHeightCompat.scaleToExtendedHeight(80) },
                bounded.getHeightLimit(true));
        assertEquals(10, bounded.getMinimumHeight());
        assertEquals(80, bounded.getMaximumHeight());
        assertFalse(bounded.checkInHeightLimit(9));
        assertTrue(bounded.checkInHeightLimit(10));
        assertTrue(bounded.checkInHeightLimit(80));
        assertFalse(bounded.checkInHeightLimit(81));

        OreDepositDefinition minOnly = minimalBuilder("test:min_only").minHeight(64).build();
        assertArrayEquals(new int[] { 32, Integer.MAX_VALUE }, minOnly.getDeepHeightLimit());

        OreDepositDefinition maxOnly = minimalBuilder("test:max_only").maxHeight(128).build();
        assertArrayEquals(new int[] { Integer.MIN_VALUE, 128 }, maxOnly.getDeepHeightLimit());
    }

    @Test
    void explicitDeepYieldsOverridesAutoScalingRegardlessOfCallOrder() {
        OreDepositDefinition deepAfter = minimalBuilder("test:explicit")
                .minHeight(10).maxHeight(80).deepYields(-30, 0).build();
        OreDepositDefinition deepBefore = minimalBuilder("test:explicit")
                .deepYields(-30, 0).minHeight(10).maxHeight(80).build();
        OreDepositDefinition autoScaled = minimalBuilder("test:explicit")
                .minHeight(10).maxHeight(80).build();

        assertArrayEquals(new int[] { 10, 80 }, deepAfter.getHeightLimit(false));
        assertArrayEquals(new int[] { -30, 0 }, deepAfter.getHeightLimit(true));
        assertArrayEquals(new int[] { -30, 0 }, deepBefore.getDeepHeightLimit());
        assertEquals(deepAfter, deepBefore);
        assertEquals(deepAfter.hashCode(), deepBefore.hashCode());
        assertNotEquals(deepAfter, autoScaled);
    }

    @Test
    void defaultsAndMetadataOverridesPropagateToDefinition() {
        OreDepositDefinition defaults = minimalBuilder("test:defaults").build();
        assertEquals("test:defaults", defaults.getDepositName());
        assertEquals(40, defaults.getWeight());
        assertEquals(0.25f, defaults.getDensity());
        assertEquals(0, defaults.getPriority());
        assertTrue(defaults.isVein());
        assertNull(defaults.getAssignedName());
        assertNull(defaults.getDescription());
        assertNull(defaults.getVeinPopulator());
        assertSame(OreDepositDefinition.NO_BIOME_INFLUENCE, defaults.getBiomeWeightModifier());
        assertSame(OreDepositDefinition.PREDICATE_SURFACE_WORLD, defaults.getDimensionFilter());
        assertSame(OreDepositDefinition.PREDICATE_STONE_TYPE, defaults.getGenerationPredicate());

        Function<Biome, Integer> biomeMod = b -> 15;
        WorldBlockPredicate predicate = (state, world, pos) -> false;
        ShapeGenerator customShape = new SingleBlockGenerator(3, 5);
        OreDepositDefinition custom = minimalBuilder("test:custom")
                .translationKey("ore.vein.custom")
                .description("Custom vein")
                .weight(85)
                .density(0.75f)
                .priority(7)
                .countAsVein(false)
                .biomeWeightModifier(biomeMod)
                .generationPredicate(predicate)
                .slabGeneration(4, 8, 2)
                .shapeGenerator(customShape)
                .build();

        assertEquals("ore.vein.custom", custom.getAssignedName());
        assertEquals("Custom vein", custom.getDescription());
        assertEquals(85, custom.getWeight());
        assertEquals(0.75f, custom.getDensity());
        assertEquals(7, custom.getPriority());
        assertFalse(custom.isVein());
        assertSame(biomeMod, custom.getBiomeWeightModifier());
        assertSame(predicate, custom.getGenerationPredicate());
        assertSame(customShape, custom.getShapeGenerator());

        OreDepositDefinition anyPred = minimalBuilder("test:any").generationPredicateAny().build();
        assertTrue(anyPred.getGenerationPredicate().test(null, null, null));
    }

    @Test
    void dimensionFilterHelpersRouteOverworldNetherEndAndMultiDimensionIds() {
        WorldProviderSurface surface = new WorldProviderSurface();
        WorldProviderHell nether = new WorldProviderHell();
        nether.setDimension(-1);
        WorldProviderEnd end = new WorldProviderEnd();
        end.setDimension(41);

        OreDepositDefinition ow = minimalBuilder("test:ow").overworldOnly().build();
        assertTrue(ow.getDimensionFilter().test(surface));
        assertFalse(ow.getDimensionFilter().test(nether));

        OreDepositDefinition hell = minimalBuilder("test:hell").netherOnly().build();
        assertTrue(hell.getDimensionFilter().test(nether));
        assertFalse(hell.getDimensionFilter().test(surface));

        OreDepositDefinition theEnd = minimalBuilder("test:end").endOnly().build();
        assertTrue(theEnd.getDimensionFilter().test(end));
        assertFalse(theEnd.getDimensionFilter().test(surface));

        OreDepositDefinition multi = minimalBuilder("test:multi").dimensionId(0, 41).build();
        assertTrue(multi.getDimensionFilter().test(surface));
        assertTrue(multi.getDimensionFilter().test(end));
        assertFalse(multi.getDimensionFilter().test(nether));

        OreDepositDefinition none = minimalBuilder("test:none").dimensionId().build();
        assertFalse(none.getDimensionFilter().test(surface));
        assertFalse(none.getDimensionFilter().test(end));
    }

    @Test
    void slabGenerationValidatesRadiusAndThicknessBoundaries() {
        OreDepositDefinition slab = minimalBuilder("test:slab").slabGeneration(4, 48, 3).build();
        assertEquals(3, ((SlabGenerator) slab.getShapeGenerator()).getYRadius());

        assertThrows(IllegalArgumentException.class, () -> minimalBuilder("test:bad").slabGeneration(0, 4));
        assertThrows(IllegalArgumentException.class, () -> minimalBuilder("test:bad").slabGeneration(8, 4));
        assertThrows(IllegalArgumentException.class, () -> minimalBuilder("test:bad").slabGeneration(4, 49));
        assertThrows(IllegalArgumentException.class, () -> minimalBuilder("test:bad").slabGeneration(4, 8, 0));
    }

    private static OreDepositBuilder minimalBuilder(String name) {
        return OreDepositBuilder.definitionBuilder(name)
                .weight(40)
                .density(0.25f)
                .simpleFill(mock(IBlockState.class))
                .singleBlockGeneration(1, 2);
    }
}
