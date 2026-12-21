package gregtech.common.blocks;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockMoltenCoriumHelperTest {

    @Test
    void registrationHelpersAndLavaCheckComputeExpectedValues() {
        assertEquals(30, BlockMoltenCoriumHelper.computeTickRate(6000));
        assertEquals(0, BlockMoltenCoriumHelper.computeTickRate(199));
        assertEquals(1, BlockMoltenCoriumHelper.computeTickRate(200));

        assertEquals("fluid.corium", BlockMoltenCoriumHelper.buildFluidRegistryPath("corium"));
        assertEquals("fluid.molten_fuel", BlockMoltenCoriumHelper.buildFluidRegistryPath("molten_fuel"));

        assertEquals(Boolean.TRUE, BlockMoltenCoriumHelper.isEntityInsideLava(true));
        assertNull(BlockMoltenCoriumHelper.isEntityInsideLava(false));
    }

    @Test
    void canBlockBurnRespectsLoadedCheckWithinHeightZeroToTwoFiftyFive() {
        StubFireWorld world = new StubFireWorld(256);
        world.flammable.add(key(1, 10, 1));
        assertTrue(BlockMoltenCoriumHelper.canBlockBurn(world, 1, 10, 1));
        assertFalse(BlockMoltenCoriumHelper.canBlockBurn(world, 2, 10, 2));

        world.unloaded.add(key(1, 10, 1));
        assertFalse(BlockMoltenCoriumHelper.canBlockBurn(world, 1, 10, 1));

        world.unloaded.add(key(1, 0, 1));
        world.flammable.add(key(1, 0, 1));
        assertFalse(BlockMoltenCoriumHelper.canBlockBurn(world, 1, 0, 1));

        world.unloaded.add(key(1, -1, 1));
        world.flammable.add(key(1, -1, 1));
        assertTrue(BlockMoltenCoriumHelper.canBlockBurn(world, 1, -1, 1));

        world.unloaded.add(key(1, 256, 1));
        world.flammable.add(key(1, 256, 1));
        assertTrue(BlockMoltenCoriumHelper.canBlockBurn(world, 1, 256, 1));
    }

    @Test
    void isSurroundingFlammableChecksAllSixCardinalNeighbors() {
        int[][] offsets = {
                { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 }
        };
        assertFalse(BlockMoltenCoriumHelper.isSurroundingFlammable(new StubFireWorld(256), 10, 64, 10));

        for (int[] off : offsets) {
            StubFireWorld world = new StubFireWorld(256);
            world.flammable.add(key(10 + off[0], 64 + off[1], 10 + off[2]));
            assertTrue(BlockMoltenCoriumHelper.isSurroundingFlammable(world, 10, 64, 10));
        }
    }

    @Test
    void spreadFireVerticalIgnitesFirstFlammableAirAndExitsCleanlyWhenNoneFlammable() {
        StubFireWorld world = new StubFireWorld(256);
        world.kinds.put(key(10, 65, 10), BlockMoltenCoriumHelper.BLOCK_NON_BLOCKING);
        world.kinds.put(key(11, 66, 9), BlockMoltenCoriumHelper.BLOCK_AIR);
        world.flammable.add(key(12, 66, 9));
        BlockMoltenCoriumHelper.spreadFire(world, 10, 64, 10, new SequenceRandom(2, 1, 1, 2, 0));
        assertEquals(1, world.ignitions.size());
        assertEquals("11,66,9<-10,64,10", world.ignitions.get(0));

        StubFireWorld calmAir = new StubFireWorld(256);
        calmAir.kinds.put(key(10, 65, 10), BlockMoltenCoriumHelper.BLOCK_AIR);
        BlockMoltenCoriumHelper.spreadFire(calmAir, 10, 64, 10, new SequenceRandom(1, 1, 1));
        assertTrue(calmAir.ignitions.isEmpty());
    }

    @Test
    void spreadFireVerticalStopsOnSolidBlockOrUnloadedChunk() {
        StubFireWorld solidWorld = new StubFireWorld(256);
        solidWorld.kinds.put(key(10, 65, 10), BlockMoltenCoriumHelper.BLOCK_SOLID);
        solidWorld.kinds.put(key(10, 66, 10), BlockMoltenCoriumHelper.BLOCK_AIR);
        solidWorld.flammable.add(key(10, 67, 10));
        BlockMoltenCoriumHelper.spreadFire(solidWorld, 10, 64, 10, new SequenceRandom(2, 1, 1, 1, 1));
        assertTrue(solidWorld.ignitions.isEmpty());

        StubFireWorld unloadedWorld = new StubFireWorld(256);
        unloadedWorld.unloaded.add(key(10, 0, 10));
        unloadedWorld.kinds.put(key(10, 0, 10), BlockMoltenCoriumHelper.BLOCK_AIR);
        unloadedWorld.flammable.add(key(10, 1, 10));
        BlockMoltenCoriumHelper.spreadFire(unloadedWorld, 10, -1, 10, new SequenceRandom(1, 1, 1));
        assertTrue(unloadedWorld.ignitions.isEmpty());
    }

    @Test
    void spreadFireLateralTriesThreeOffsetsSkipsNonAirOrNonBurnableAndStopsIfUnloaded() {
        StubFireWorld world = new StubFireWorld(256);
        world.airAbove.add(key(9, 65, 10));
        world.flammable.add(key(9, 64, 10));
        world.airAbove.add(key(10, 65, 10)); // air above, base not flammable
        world.flammable.add(key(11, 64, 11)); // flammable base, no air above

        BlockMoltenCoriumHelper.spreadFire(world, 10, 64, 10, new SequenceRandom(0, 0, 1, 1, 1, 2, 2));
        assertEquals(1, world.ignitions.size());
        assertEquals("9,65,10<-10,64,10", world.ignitions.get(0));

        StubFireWorld unloaded = new StubFireWorld(256);
        unloaded.unloaded.add(key(9, 0, 10));
        unloaded.airAbove.add(key(11, 1, 11));
        unloaded.flammable.add(key(11, 0, 11));
        BlockMoltenCoriumHelper.spreadFire(unloaded, 10, 0, 10, new SequenceRandom(0, 0, 1, 2, 2, 2, 2));
        assertTrue(unloaded.ignitions.isEmpty());
    }

    @Test
    void spreadFireHandlesOutOfBoundsYAboveAndBelowWithoutUnloadedBailout() {
        StubFireWorld highVert = new StubFireWorld(128);
        highVert.unloaded.add(key(10, 128, 10));
        highVert.kinds.put(key(10, 128, 10), BlockMoltenCoriumHelper.BLOCK_AIR);
        highVert.flammable.add(key(10, 129, 10));
        BlockMoltenCoriumHelper.spreadFire(highVert, 10, 127, 10, new SequenceRandom(1, 1, 1));
        assertEquals(1, highVert.ignitions.size());

        StubFireWorld lowVert = new StubFireWorld(128);
        lowVert.unloaded.add(key(10, -1, 10));
        lowVert.kinds.put(key(10, -1, 10), BlockMoltenCoriumHelper.BLOCK_AIR);
        lowVert.flammable.add(key(10, -2, 10));
        BlockMoltenCoriumHelper.spreadFire(lowVert, 10, -2, 10, new SequenceRandom(1, 1, 1));
        assertEquals(1, lowVert.ignitions.size());

        StubFireWorld lowLat = new StubFireWorld(256);
        lowLat.unloaded.add(key(10, -1, 10));
        lowLat.airAbove.add(key(10, 0, 10));
        lowLat.flammable.add(key(10, -1, 10));
        BlockMoltenCoriumHelper.spreadFire(lowLat, 10, -1, 10, new SequenceRandom(0, 1, 1, 1, 1, 1, 1));
        assertEquals(3, lowLat.ignitions.size());

        StubFireWorld highLat = new StubFireWorld(256);
        highLat.unloaded.add(key(10, 256, 10));
        highLat.airAbove.add(key(10, 257, 10));
        highLat.flammable.add(key(10, 256, 10));
        BlockMoltenCoriumHelper.spreadFire(highLat, 10, 256, 10, new SequenceRandom(0, 1, 1, 1, 1, 1, 1));
        assertEquals(3, highLat.ignitions.size());
    }

    private static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    private static final class SequenceRandom extends Random {

        private final int[] values;
        private int index;

        private SequenceRandom(int... values) {
            this.values = values;
        }

        @Override
        public int nextInt(int bound) {
            return values[index++];
        }
    }

    private static final class StubFireWorld implements BlockMoltenCoriumHelper.CoriumFireWorld {

        private final int height;
        private final Set<String> unloaded = new HashSet<>();
        private final Map<String, Integer> kinds = new HashMap<>();
        private final Set<String> airAbove = new HashSet<>();
        private final Set<String> flammable = new HashSet<>();
        private final List<String> ignitions = new ArrayList<>();

        private StubFireWorld(int height) {
            this.height = height;
        }

        @Override public int getWorldHeight() { return height; }
        @Override public boolean isBlockLoaded(int x, int y, int z) { return !unloaded.contains(key(x, y, z)); }
        @Override public int classifyBlock(int x, int y, int z) {
            return kinds.getOrDefault(key(x, y, z), BlockMoltenCoriumHelper.BLOCK_SOLID);
        }
        @Override public boolean isAirBlock(int x, int y, int z) { return airAbove.contains(key(x, y, z)); }
        @Override public boolean isMaterialFlammable(int x, int y, int z) { return flammable.contains(key(x, y, z)); }
        @Override public void ignite(int tx, int ty, int tz, int sx, int sy, int sz) {
            ignitions.add(key(tx, ty, tz) + "<-" + key(sx, sy, sz));
        }
    }
}
