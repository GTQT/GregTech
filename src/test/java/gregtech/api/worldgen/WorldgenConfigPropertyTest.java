package gregtech.api.worldgen;

import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler;
import gregtech.api.worldgen.bedrockFluids.BedrockFluidVeinHandler.FluidVeinWorldEntry;
import gregtech.api.worldgen.bedrockFluids.BedrockSpringLayout;
import gregtech.api.worldgen.bedrockFluids.ChunkPosDimension;
import gregtech.api.worldgen.bedrockOres.OreEntry;
import gregtech.api.worldgen.bedrockOres.OreVeinHandler.OreVeinWorldEntry;
import gregtech.api.worldgen.config.BedrockFluidDepositDefinition;

import net.minecraft.nbt.NBTTagCompound;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.NotEmpty;
import net.jqwik.api.constraints.Size;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldgenConfigPropertyTest {

    @Property
    void chunkPosDimensionEqualsHashCodeAndNbtRoundTrip(@ForAll int dim, @ForAll int x, @ForAll int z) {
        ChunkPosDimension a = new ChunkPosDimension(dim, x, z);
        ChunkPosDimension b = new ChunkPosDimension(dim, x, z);
        assertEquals(a, a);
        assertEquals(a, b);
        assertEquals(b, a);
        assertEquals(a.hashCode(), b.hashCode());
        ChunkPosDimension restored = ChunkPosDimension.readFromNBT(a.writeToNBT());
        assertEquals(a, restored);
        assertEquals(a.hashCode(), restored.hashCode());
    }

    @Property
    void bedrockSpringOffsetsAreUniqueAndInBounds(
            @ForAll long seed, @ForAll @IntRange(min = 12, max = 16) int count) {
        long[] offsets = BedrockSpringLayout.generateUniqueOffsets(new Random(seed), count);
        assertEquals(count, offsets.length);
        LongSet seen = new LongOpenHashSet();
        for (long packed : offsets) {
            int dx = BedrockSpringLayout.unpackDx(packed);
            int dz = BedrockSpringLayout.unpackDz(packed);
            assertTrue(dx >= -7 && dx <= 7);
            assertTrue(dz >= -7 && dz <= 7);
            assertTrue(seen.add(packed));
        }
    }

    @Property
    void effectiveWeightClampsNegativeToZeroAndMatchesExactSum(
            @ForAll @IntRange(min = -100000, max = 100000) int weight,
            @ForAll @IntRange(min = -100000, max = 100000) int modifier) {
        int expected = Math.max(0, weight + modifier);
        assertEquals(expected, VeinSelection.effectiveWeight(weight, modifier));
    }

    @Property
    void oreVeinPickOreAlwaysReturnsMemberAndRespectsFloorMod(
            @ForAll @Size(min = 1, max = 8) List<@IntRange(min = 1, max = 500) Integer> weights,
            @ForAll int rand) {
        List<OreEntry> entries = new ArrayList<>(weights.size());
        int total = 0;
        for (int i = 0; i < weights.size(); i++) {
            entries.add(new OreEntry("ore_" + i, weights.get(i)));
            total += weights.get(i);
        }
        OreVeinWorldEntry vein = new OreVeinWorldEntry(null, entries, 10, 100);
        int cursor = Math.floorMod(rand, total);
        OreEntry expected = entries.get(entries.size() - 1);
        for (OreEntry entry : entries) {
            cursor -= entry.weight;
            if (cursor < 0) {
                expected = entry;
                break;
            }
        }
        assertEquals(expected.oreName, vein.pickOre(rand).oreName);
    }

    @Property(tries = 100)
    void fluidVeinUnresolvedNameSurvivesRepeatedNbtRoundTrips(
            @ForAll("unknownVeinNames") @NotEmpty String name, @ForAll int yield, @ForAll int ops) {
        Map<BedrockFluidDepositDefinition, Integer> prev =
                new LinkedHashMap<>(BedrockFluidVeinHandler.veinList);
        try {
            BedrockFluidVeinHandler.veinList.clear();
            NBTTagCompound tag = new NBTTagCompound();
            tag.setString("vein", "missing/" + name);
            tag.setInteger("fluidYield", yield);
            tag.setInteger("operationsRemaining", ops);
            FluidVeinWorldEntry first = FluidVeinWorldEntry.readFromNBT(tag);
            first.decreaseOperations(10);
            NBTTagCompound saved1 = first.writeToNBT();
            FluidVeinWorldEntry second = FluidVeinWorldEntry.readFromNBT(saved1);
            NBTTagCompound saved2 = second.writeToNBT();
            assertNull(second.getDefinition());
            assertEquals("missing/" + name, saved2.getString("vein"));
            assertEquals(yield, saved2.getInteger("fluidYield"));
            assertEquals(ops, saved2.getInteger("operationsRemaining"));
        } finally {
            BedrockFluidVeinHandler.veinList.clear();
            BedrockFluidVeinHandler.veinList.putAll(prev);
        }
    }

    @Provide
    Arbitrary<String> unknownVeinNames() {
        return Arbitraries.strings().alpha().numeric().ofMinLength(1).ofMaxLength(24);
    }
}
