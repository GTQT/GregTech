package gregtech.worldgen;

import gregtech.common.ConfigHolder;
import gregtech.worldgen.impl.RubberTreeLayout;

import net.minecraft.util.EnumFacing;
import net.minecraftforge.event.terraingen.OreGenEvent;
import net.minecraftforge.fml.common.eventhandler.Event;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RubberTreeAndModuleTest {

    @Test
    void fitsVerticallyAndClearanceRadiusRespectHeightBoundaries() {
        assertFalse(RubberTreeLayout.fitsVertically(1, 10, 256));
        assertTrue(RubberTreeLayout.fitsVertically(2, 10, 256));
        assertFalse(RubberTreeLayout.fitsVertically(246, 10, 256));
        assertTrue(RubberTreeLayout.fitsVertically(245, 10, 256));
        assertFalse(RubberTreeLayout.fitsVertically(Integer.MAX_VALUE - 2, 10, Integer.MAX_VALUE));

        assertEquals(0, RubberTreeLayout.clearanceRadius(64, 64, 70));
        assertEquals(1, RubberTreeLayout.clearanceRadius(69, 64, 70));
        assertEquals(2, RubberTreeLayout.clearanceRadius(70, 64, 70));
    }

    @Test
    void smallAndBigLeafHelpersFollowExactThresholds() {
        assertTrue(RubberTreeLayout.shouldPlaceLeavesAtHeight(3, 0));
        assertFalse(RubberTreeLayout.shouldPlaceLeavesAtHeight(4, 1));
        assertTrue(RubberTreeLayout.shouldPlaceLeavesAtHeight(4, 2));
        assertFalse(RubberTreeLayout.shouldPlaceLeavesAtHeight(6, 1));
        assertTrue(RubberTreeLayout.shouldPlaceLeavesAtHeight(6, 2));
        assertFalse(RubberTreeLayout.shouldPlaceLeavesAtHeight(7, 2));
        assertTrue(RubberTreeLayout.shouldPlaceLeavesAtHeight(7, 3));

        Random alwaysZero = fixedRandom(0, 0.49f);
        Random alwaysOne = fixedRandom(1, 0.5f);
        assertTrue(RubberTreeLayout.shouldPlaceSmallLeaf(1, 1, 5, alwaysZero));
        assertTrue(RubberTreeLayout.shouldPlaceSmallLeaf(1, 1, 5, alwaysOne));
        assertTrue(RubberTreeLayout.shouldPlaceSmallLeaf(1, 2, 5, alwaysZero));
        assertFalse(RubberTreeLayout.shouldPlaceSmallLeaf(1, 2, 5, alwaysOne));
        assertTrue(RubberTreeLayout.shouldPlaceSmallLeaf(2, 1, 5, alwaysZero));
        assertFalse(RubberTreeLayout.shouldPlaceSmallLeaf(2, 1, 5, alwaysOne));
        assertFalse(RubberTreeLayout.shouldPlaceSmallLeaf(2, 2, 5, alwaysZero));

        assertEquals(5, RubberTreeLayout.bigLeafLayerRadius(4, 0));
        assertEquals(2, RubberTreeLayout.bigLeafLayerRadius(4, 3));
        assertTrue(RubberTreeLayout.shouldPlaceBigLeaf(1, 1, 2, alwaysZero));
        assertFalse(RubberTreeLayout.shouldPlaceBigLeaf(2, 2, 2, alwaysZero));
        assertFalse(RubberTreeLayout.shouldPlaceBigLeaf(2, 1, 2, alwaysZero));
        assertTrue(RubberTreeLayout.shouldPlaceBigLeaf(2, 1, 2, alwaysOne));
    }

    private static Random fixedRandom(int nextIntValue, float nextFloatValue) {
        return new Random() {
            @Override
            public int nextInt(int bound) {
                return nextIntValue;
            }

            @Override
            public float nextFloat() {
                return nextFloatValue;
            }
        };
    }

    @Test
    void shuffledHorizontalsReturnsPermutationWithoutMutatingVanillaArray() {
        EnumFacing[] expected = { EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.NORTH, EnumFacing.EAST };
        assertArrayEquals(expected, EnumFacing.HORIZONTALS);
        EnumFacing[] shuffled = RubberTreeLayout.shuffledHorizontals(new Random(99L));
        assertArrayEquals(expected, EnumFacing.HORIZONTALS);
        assertFalse(Arrays.equals(expected, shuffled));
        assertEquals(4, shuffled.length);
        Set<EnumFacing> set = EnumSet.copyOf(Arrays.asList(shuffled));
        assertEquals(EnumSet.copyOf(Arrays.asList(expected)), set);
    }

    @Test
    void computeRubberTreeAmountCombinesBiomeTypesAndRateIncrease() {
        Random zero = new Random() {
            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        assertEquals(0, RubberTreeLayout.computeRubberTreeAmount(false, false, 4.0, zero));
        assertEquals(5, RubberTreeLayout.computeRubberTreeAmount(true, false, 2.0, zero));
        assertEquals(1, RubberTreeLayout.computeRubberTreeAmount(false, true, 2.0, zero));
        assertEquals(3, RubberTreeLayout.computeRubberTreeAmount(true, true, 1.0, zero));
    }

    @Test
    void worldgenModuleDeniesVanillaOresOnlyWhenConfigEnabledAndExposesMetadata() {
        boolean prev = ConfigHolder.worldgen.disableVanillaOres;
        try {
            ConfigHolder.worldgen.disableVanillaOres = true;
            OreGenEvent.GenerateMinable coal = new OreGenEvent.GenerateMinable(
                    null, null, null, null, OreGenEvent.GenerateMinable.EventType.COAL);
            WorldgenModule.onGenerateMineable(coal);
            assertEquals(Event.Result.DENY, coal.getResult());

            OreGenEvent.GenerateMinable custom = new OreGenEvent.GenerateMinable(
                    null, null, null, null, OreGenEvent.GenerateMinable.EventType.CUSTOM);
            WorldgenModule.onGenerateMineable(custom);
            assertEquals(Event.Result.DEFAULT, custom.getResult());

            ConfigHolder.worldgen.disableVanillaOres = false;
            OreGenEvent.GenerateMinable iron = new OreGenEvent.GenerateMinable(
                    null, null, null, null, OreGenEvent.GenerateMinable.EventType.IRON);
            WorldgenModule.onGenerateMineable(iron);
            assertEquals(Event.Result.DEFAULT, iron.getResult());
        } finally {
            ConfigHolder.worldgen.disableVanillaOres = prev;
        }
        WorldgenModule module = new WorldgenModule();
        assertNotNull(module.getLogger());
        assertEquals(Collections.singletonList(WorldgenModule.class), module.getTerrainGenBusSubscribers());
        assertEquals(Collections.singletonList(WorldgenModule.class), module.getOreGenBusSubscribers());
    }
}
