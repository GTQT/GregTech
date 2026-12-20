package gregtech.api.unification.material;

import gregtech.api.unification.stack.MaterialStack;

import net.minecraft.util.ResourceLocation;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialCalculationPropertyTest {

    private static Material coloredMat(String name, int rgb) {
        Material m = new Material(new ResourceLocation("test", name)) {};
        m.setMaterialRGB(rgb);
        return m;
    }

    @Property
    void averageRgbStaysWithinChannelBoundsAndFixesUniformColors(
            @ForAll @IntRange(min = 0, max = 0xFFFFFF) int c1,
            @ForAll @IntRange(min = 0, max = 0xFFFFFF) int c2,
            @ForAll @LongRange(min = 1, max = 1_000_000_000L) long w1,
            @ForAll @LongRange(min = 1, max = 1_000_000_000L) long w2) {
        Material m1 = coloredMat("p_c_one", c1);
        Material m2 = coloredMat("p_c_two", c2);
        List<MaterialStack> uniform = Arrays.asList(new MaterialStack(m1, w1), new MaterialStack(m1, w2));
        assertEquals(c1, MaterialCalculationHelper.calculateAverageRGB(uniform));

        int mixed = MaterialCalculationHelper.calculateAverageRGB(
                Arrays.asList(new MaterialStack(m1, w1), new MaterialStack(m2, w2)));
        for (int shift = 0; shift <= 16; shift += 8) {
            int ch1 = (c1 >> shift) & 0xFF;
            int ch2 = (c2 >> shift) & 0xFF;
            int out = (mixed >> shift) & 0xFF;
            assertTrue(out >= Math.min(ch1, ch2) && out <= Math.max(ch1, ch2));
        }
    }

    @Property
    void weightedAverageAlwaysStaysWithinInputRange(
            @ForAll @LongRange(min = 0, max = 1_000_000_000_000L) long v1,
            @ForAll @LongRange(min = 0, max = 1_000_000_000_000L) long v2,
            @ForAll @LongRange(min = 1, max = Long.MAX_VALUE / 4) long w1,
            @ForAll @LongRange(min = 1, max = Long.MAX_VALUE / 4) long w2) {
        Material m1 = coloredMat("p_w_one", 0);
        Material m2 = coloredMat("p_w_two", 0);
        long result = MaterialCalculationHelper.calculateWeightedAverage(
                Arrays.asList(new MaterialStack(m1, w1), new MaterialStack(m2, w2)),
                m -> m == m1 ? v1 : v2, -1L);
        assertTrue(result >= Math.min(v1, v2) && result <= Math.max(v1, v2));
    }

    @Property
    void workingTierAcceptsZeroToFourteenAndRejectsOutside(@ForAll @IntRange(min = -20, max = 40) int tier) {
        ResourceLocation id = new ResourceLocation("test", "tier_mat");
        if (tier >= 0 && tier <= 14) {
            MaterialCalculationHelper.validateWorkingTier(tier, id);
        } else {
            assertThrows(IllegalArgumentException.class,
                    () -> MaterialCalculationHelper.validateWorkingTier(tier, id));
        }
    }
}
