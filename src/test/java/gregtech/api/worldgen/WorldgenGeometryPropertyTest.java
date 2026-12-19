package gregtech.api.worldgen;

import gregtech.api.worldgen.generator.GridGenerationMath;
import gregtech.api.worldgen.shape.SphereGenerator;
import gregtech.common.worldgen.LootTableHelper;
import gregtech.worldgen.impl.RubberTreeLayout;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.items.ItemStackHandler;

import net.jqwik.api.Assume;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldgenGeometryPropertyTest {

    @Property
    void blockIndexPackUnpackRoundTripsIncludingNegativeY(
            @ForAll @IntRange(min = 0, max = 15) int localX,
            @ForAll @IntRange(min = 0, max = 15) int localZ,
            @ForAll @IntRange(min = 0, max = 65535) int offsetY,
            @ForAll boolean extended,
            @ForAll int index) {
        int minY = extended ? -64 : 0;
        int worldY = minY + offsetY;
        long packed = GridGenerationMath.packBlockIndex(localX, worldY, localZ, minY, index);
        assertEquals(localX, GridGenerationMath.unpackLocalX(packed));
        assertEquals(localZ, GridGenerationMath.unpackLocalZ(packed));
        assertEquals(worldY, GridGenerationMath.unpackWorldY(packed, minY));
        assertEquals(index, GridGenerationMath.unpackBlockIndex(packed));
    }

    @Property
    void chunkKeyPackSeparatesDistinctCoords(
            @ForAll int cx1, @ForAll int cz1, @ForAll int cx2, @ForAll int cz2) {
        Assume.that(cx1 != cx2 || cz1 != cz2);
        assertNotEquals(GridGenerationMath.packChunkKey(cx1, cz1), GridGenerationMath.packChunkKey(cx2, cz2));
    }

    @Property
    void leanOreProbabilityIsMonotonicFromInnerToOuterBox(
            @ForAll @IntRange(min = 2, max = 30) int outerHalf,
            @ForAll @IntRange(min = 0, max = 29) int r1,
            @ForAll @IntRange(min = 0, max = 29) int r2) {
        int inner = outerHalf / 2;
        assertEquals(-1.0, GridGenerationMath.computeLeanOreProbability(
                r1 % (inner + 1), r2 % (inner + 1), 0, outerHalf, outerHalf, outerHalf));
        int span = outerHalf - inner;
        int d1 = inner + 1 + (r1 % span);
        int d2 = inner + 1 + (r2 % span);
        int lo = Math.min(d1, d2);
        int hi = Math.max(d1, d2);
        double pLo = GridGenerationMath.computeLeanOreProbability(lo, 0, 0, outerHalf, outerHalf, outerHalf);
        double pHi = GridGenerationMath.computeLeanOreProbability(hi, 0, 0, outerHalf, outerHalf, outerHalf);
        assertTrue(pLo >= pHi);
        assertTrue(pLo < GridGenerationMath.LEAN_ORE_PROB_NEAR);
        assertTrue(pHi >= GridGenerationMath.LEAN_ORE_PROB_FAR - 1e-12);
    }

    @Property
    void sphereGeneratorPointsStayWithinSquaredRadius(@ForAll @IntRange(min = 0, max = 8) int radius) {
        int[] count = { 0 };
        new SphereGenerator(radius, radius).generate(new Random(1L), (x, y, z, r) -> {
            assertTrue(x * x + y * y + z * z <= radius * radius);
            count[0]++;
            return true;
        });
        int expected = 0;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + y * y + z * z <= radius * radius) expected++;
                }
            }
        }
        assertEquals(expected, count[0]);
    }

    @Property
    void shuffledHorizontalsIsPermutationWithoutMutatingVanillaArray(@ForAll long seed) {
        EnumFacing[] expected = { EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.NORTH, EnumFacing.EAST };
        EnumFacing[] result = RubberTreeLayout.shuffledHorizontals(new Random(seed));
        assertArrayEquals(expected, EnumFacing.HORIZONTALS);
        assertEquals(4, result.length);
        assertEquals(EnumSet.copyOf(Arrays.asList(expected)), EnumSet.copyOf(Arrays.asList(result)));
    }

    @Property
    void lootFillInventoryConservesTotalItemsWhenSlotsSufficient(
            @ForAll @IntRange(min = 1, max = 27) int slots,
            @ForAll @IntRange(min = 1, max = 4) int inputStacks,
            @ForAll @IntRange(min = 1, max = 64) int stackSize,
            @ForAll long seed) {
        Assume.that(slots >= inputStacks);
        Bootstrap.register();
        ItemStackHandler inv = new ItemStackHandler(slots);
        List<ItemStack> loot = new ArrayList<>();
        for (int i = 0; i < inputStacks; i++) {
            loot.add(new ItemStack(Items.IRON_INGOT, stackSize));
        }
        LootTableHelper.fillInventory(inv, new Random(seed), loot);
        int total = 0;
        for (int i = 0; i < slots; i++) {
            total += inv.getStackInSlot(i).getCount();
        }
        assertEquals(inputStacks * stackSize, total);
    }
}
