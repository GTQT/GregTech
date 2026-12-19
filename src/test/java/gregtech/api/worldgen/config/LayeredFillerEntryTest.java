package gregtech.api.worldgen.config;

import gregtech.api.modules.IModuleManager;
import gregtech.api.worldgen.config.FillerConfigUtils.LayeredFillerEntry;
import gregtech.api.worldgen.filler.FillerEntry;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayeredFillerEntryTest {

    private static IModuleManager prevModuleManager;
    private static IBlockState primary;
    private static IBlockState secondary;
    private static IBlockState between;
    private static IBlockState sporadic;
    private static IBlockState source;

    @BeforeAll
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        primary = Blocks.IRON_ORE.getDefaultState();
        secondary = Blocks.GOLD_ORE.getDefaultState();
        between = Blocks.COAL_ORE.getDefaultState();
        sporadic = Blocks.REDSTONE_ORE.getDefaultState();
        source = Blocks.STONE.getDefaultState();
    }

    @AfterAll
    static void restoreModuleManager() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    @Test
    void constructorsValidateBoundsAndExposeLayerGetters() {
        FillerEntry p = FillerEntry.createSimpleFiller(primary);
        FillerEntry s = FillerEntry.createSimpleFiller(secondary);
        FillerEntry b = FillerEntry.createSimpleFiller(between);
        FillerEntry sp = FillerEntry.createSimpleFiller(sporadic);
        LayeredFillerEntry defaults = new LayeredFillerEntry(p, s, b, sp);
        assertEquals(4, defaults.getPrimaryLayers());
        assertEquals(3, defaults.getSecondaryLayers());
        assertEquals(3, defaults.getBetweenLayers());
        assertSame(p, defaults.getPrimary());
        assertSame(s, defaults.getSecondary());
        assertSame(b, defaults.getBetween());
        assertSame(sp, defaults.getSporadic());
        assertEquals(4, defaults.getPossibleResults().size());
        assertTrue(defaults.getEntries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new LayeredFillerEntry(p, s, b, sp, 2, 2, 5));
        assertEquals(4, new LayeredFillerEntry(p, s, b, sp, 2, 2, 4).getBetweenLayers());
    }

    @Test
    void fourArgConstructorMatchesExactLayerAndDensityBoundaries() {
        LayeredFillerEntry entry = new LayeredFillerEntry(
                FillerEntry.createSimpleFiller(primary), FillerEntry.createSimpleFiller(secondary),
                FillerEntry.createSimpleFiller(between), FillerEntry.createSimpleFiller(sporadic));
        assertEquals(secondary, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.25f), 1));
        assertEquals(between, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.25f), 2));
        assertEquals(secondary, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.2501f, 0.5f), 2));
        assertEquals(primary, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.2501f, 0.5f), 3));
        assertEquals(between, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.25f), 4));
        assertEquals(primary, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.25f), 5));
        assertEquals(sporadic, entry.apply(source, null, BlockPos.ORIGIN, 0.75, seqRandom(0.9f, 0.125f), 0));
        assertEquals(source, entry.apply(source, null, BlockPos.ORIGIN, 0.75, seqRandom(0.9f, 0.1251f), 0));
    }

    @Test
    void sevenArgAsymmetricConstructorMatchesExactLayerAndSporadicBoundaries() {
        LayeredFillerEntry entry = new LayeredFillerEntry(
                FillerEntry.createSimpleFiller(primary), FillerEntry.createSimpleFiller(secondary),
                FillerEntry.createSimpleFiller(between), FillerEntry.createSimpleFiller(sporadic), 3, 4, 2);
        assertEquals(secondary, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.25f), 2));
        assertEquals(between, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.25f), 3));
        assertEquals(secondary, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.2501f, 0.5f), 3));
        assertEquals(between, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.25f), 4));
        assertEquals(primary, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.2501f, 0.5f), 4));
        assertEquals(primary, entry.apply(source, null, BlockPos.ORIGIN, 0.5, seqRandom(0.25f), 5));
        assertEquals(sporadic, entry.apply(source, null, BlockPos.ORIGIN, 0.75, seqRandom(0.9f, 0.125f), 0));
        assertEquals(source, entry.apply(source, null, BlockPos.ORIGIN, 0.75, seqRandom(0.9f, 0.1251f), 0));
        assertEquals(4, entry.getPossibleResults().size());
    }

    @Test
    void threeArgApplyAndZeroDensityFallbackWorkCleanly() {
        FillerEntry f = FillerEntry.createSimpleFiller(primary);
        LayeredFillerEntry entry = new LayeredFillerEntry(f, f, f, f);
        assertEquals(primary, entry.apply(source, null, BlockPos.ORIGIN));
        assertEquals(source, entry.apply(source, null, BlockPos.ORIGIN, 0.0, seqRandom(0.1f, 0.1f, 0.1f), 5));
    }

    private static Random seqRandom(float... values) {
        return new Random(0L) {
            private int idx;
            @Override public float nextFloat() { return values[idx++]; }
        };
    }
}
