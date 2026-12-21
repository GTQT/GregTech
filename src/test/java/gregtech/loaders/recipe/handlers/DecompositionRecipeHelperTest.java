package gregtech.loaders.recipe.handlers;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DecompositionRecipeHelperTest {

    @Test
    void canDecomposeValidatesComponentBoundsFlagsAndMaterialForms() {
        assertTrue(DecompositionRecipeHelper.canDecompose(1, true, false, false, true, false));
        assertTrue(DecompositionRecipeHelper.canDecompose(6, false, true, false, false, true));
        assertFalse(DecompositionRecipeHelper.canDecompose(0, true, true, false, true, true));
        assertFalse(DecompositionRecipeHelper.canDecompose(-1, true, true, false, true, true));
        assertFalse(DecompositionRecipeHelper.canDecompose(7, true, true, false, true, true));
        assertFalse(DecompositionRecipeHelper.canDecompose(2, false, false, false, true, true));
        assertFalse(DecompositionRecipeHelper.canDecompose(2, true, false, true, true, true));
        assertFalse(DecompositionRecipeHelper.canDecompose(2, true, false, false, false, false));
    }

    @Test
    void amountAccumulationClampingAndFluidMbPreventOverflow() {
        assertEquals(10, DecompositionRecipeHelper.accumulateAmount(10, 0L));
        assertEquals(10, DecompositionRecipeHelper.accumulateAmount(10, -5L));
        assertEquals(17, DecompositionRecipeHelper.accumulateAmount(10, 7L));
        assertEquals(Integer.MAX_VALUE, DecompositionRecipeHelper.accumulateAmount(Integer.MAX_VALUE - 2, 10L));

        assertEquals(0, DecompositionRecipeHelper.clampComponentCount(0L));
        assertEquals(0, DecompositionRecipeHelper.clampComponentCount(-3L));
        assertEquals(42, DecompositionRecipeHelper.clampComponentCount(42L));
        assertEquals(Integer.MAX_VALUE, DecompositionRecipeHelper.clampComponentCount((long) Integer.MAX_VALUE + 5L));

        assertEquals(0, DecompositionRecipeHelper.computeFluidAmountMb(0L));
        assertEquals(0, DecompositionRecipeHelper.computeFluidAmountMb(-2L));
        assertEquals(3000, DecompositionRecipeHelper.computeFluidAmountMb(3L));
        assertEquals(Integer.MAX_VALUE, DecompositionRecipeHelper.computeFluidAmountMb(Integer.MAX_VALUE / 1000L + 1L));
        assertEquals((Integer.MAX_VALUE / 1000) * 1000,
                DecompositionRecipeHelper.computeFluidAmountMb(Integer.MAX_VALUE / 1000L));
    }

    @Test
    void reductionDivisorComputesExactGcdAndHandlesInvalidEntries() {
        assertEquals(1, DecompositionRecipeHelper.computeReductionDivisor(1, Collections.singletonList(2)));
        assertEquals(1, DecompositionRecipeHelper.computeReductionDivisor(0, Collections.singletonList(2)));
        assertEquals(1, DecompositionRecipeHelper.computeReductionDivisor(6, null));
        assertEquals(1, DecompositionRecipeHelper.computeReductionDivisor(6, Collections.emptyList()));
        assertEquals(1, DecompositionRecipeHelper.computeReductionDivisor(6, Arrays.asList(4, null)));
        assertEquals(1, DecompositionRecipeHelper.computeReductionDivisor(6, Arrays.asList(4, 0)));
        assertEquals(1, DecompositionRecipeHelper.computeReductionDivisor(6, Arrays.asList(4, -2)));
        assertEquals(1, DecompositionRecipeHelper.computeReductionDivisor(6, Arrays.asList(4, 3)));
        assertEquals(2, DecompositionRecipeHelper.computeReductionDivisor(6, Arrays.asList(4, 2)));
        assertEquals(6, DecompositionRecipeHelper.computeReductionDivisor(12, Arrays.asList(18, 24, 6)));
    }

    @Test
    void electrolyzerAndCentrifugeTimingAndVoltageMatchFormulas() {
        assertEquals(1, DecompositionRecipeHelper.computeElectrolyzerDuration(0L, 4));
        assertEquals(1, DecompositionRecipeHelper.computeElectrolyzerDuration(10L, 0));
        assertEquals(120, DecompositionRecipeHelper.computeElectrolyzerDuration(15L, 4));
        assertEquals(Integer.MAX_VALUE,
                DecompositionRecipeHelper.computeElectrolyzerDuration(Integer.MAX_VALUE / 2L, 2));
        assertEquals(Integer.MAX_VALUE - 1,
                DecompositionRecipeHelper.computeElectrolyzerDuration(Integer.MAX_VALUE / 2L, 1));

        assertEquals(30L, DecompositionRecipeHelper.computeElectrolyzerEUt(1, 30L));
        assertEquals(30L, DecompositionRecipeHelper.computeElectrolyzerEUt(2, 30L));
        assertEquals(60L, DecompositionRecipeHelper.computeElectrolyzerEUt(3, 30L));

        assertEquals(1, DecompositionRecipeHelper.computeCentrifugeDuration(0L, 5));
        assertEquals(1, DecompositionRecipeHelper.computeCentrifugeDuration(5L, 0));
        assertEquals(2, DecompositionRecipeHelper.computeCentrifugeDuration(1L, 1));
        assertEquals(8, DecompositionRecipeHelper.computeCentrifugeDuration(5L, 1));
        assertEquals(Integer.MAX_VALUE, DecompositionRecipeHelper.computeCentrifugeDuration(Integer.MAX_VALUE, 2));
    }

    @Property
    void reductionDivisorAlwaysDividesInputAndAllOutputsEvenly(
            @ForAll @IntRange(min = 1, max = 200) int input,
            @ForAll @IntRange(min = 1, max = 200) int outA,
            @ForAll @IntRange(min = 1, max = 200) int outB) {
        List<Integer> outputs = Arrays.asList(outA, outB);
        int div = DecompositionRecipeHelper.computeReductionDivisor(input, outputs);
        assertTrue(div >= 1);
        assertEquals(0, input % div);
        assertEquals(0, outA % div);
        assertEquals(0, outB % div);
    }
}
