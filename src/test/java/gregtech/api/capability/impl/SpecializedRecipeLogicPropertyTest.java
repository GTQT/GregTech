package gregtech.api.capability.impl;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpecializedRecipeLogicPropertyTest {

    @Property
    void clampHeatBonusTierIsBoundedAndMonotone(@ForAll int tempA, @ForAll int tempB,
                                                @ForAll @IntRange(min = 0, max = 30) int maxIdx) {
        int lo = Math.min(tempA, tempB);
        int hi = Math.max(tempA, tempB);
        int tierLo = SpecializedRecipeLogicMath.clampHeatBonusTier(lo, maxIdx);
        int tierHi = SpecializedRecipeLogicMath.clampHeatBonusTier(hi, maxIdx);
        assertTrue(tierLo >= 0 && tierLo <= maxIdx);
        assertTrue(tierHi >= 0 && tierHi <= maxIdx);
        assertTrue(tierLo <= tierHi);
    }

    @Property
    void fluidDrillYieldMatchesBigIntegerClamped(@ForAll int regularYield, @ForAll int remainingOps,
                                                 @ForAll int maxOps) {
        int actual = SpecializedRecipeLogicMath.computeFluidDrillYield(regularYield, remainingOps, maxOps);
        if (maxOps <= 0 || regularYield <= 0 || remainingOps <= 0) {
            assertEquals(0, actual);
            return;
        }
        BigInteger scaled = BigInteger.valueOf(regularYield)
                .multiply(BigInteger.valueOf(remainingOps))
                .divide(BigInteger.valueOf(maxOps));
        BigInteger maxInt = BigInteger.valueOf(Integer.MAX_VALUE);
        int expected = scaled.min(maxInt).intValue();
        assertEquals(expected, actual);
    }

    @Property
    void saturatedBurnEnergyAndProgressAddNeverWrap(@ForAll int a, @ForAll int b) {
        long burn = SpecializedRecipeLogicMath.saturatedBurnEnergy(a, b);
        if (a <= 0 || b <= 0) {
            assertEquals(0L, burn);
        } else {
            assertEquals(BigInteger.valueOf(a).multiply(BigInteger.valueOf(b)).longValueExact(), burn);
        }
        BigInteger sum = BigInteger.valueOf(a).add(BigInteger.valueOf(b));
        int expectedAdd = sum.compareTo(BigInteger.ZERO) <= 0 ? 0 :
                sum.min(BigInteger.valueOf(Integer.MAX_VALUE)).intValue();
        assertEquals(expectedAdd, SpecializedRecipeLogicMath.saturatedProgressAdd(a, b));
    }

    @Property
    void safeFacingIndexAndParallelDivideAlwaysRespectBounds(@ForAll int raw, @ForAll int value,
                                                             @ForAll int parallel) {
        int facing = SpecializedRecipeLogicMath.safeFacingIndex(raw);
        assertTrue(facing >= 0 && facing <= 5);
        int divided = SpecializedRecipeLogicMath.safeParallelDivide(value, parallel);
        assertTrue(divided >= 0);
        if (value <= 0) {
            assertEquals(0, divided);
        } else if (parallel <= 1) {
            assertEquals(value, divided);
        } else {
            assertEquals(value / parallel, divided);
        }
    }

    @Property
    void canApplyHeatDeltaMatchesBigInteger(@ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long stored,
                                            @ForAll @LongRange(min = 0L, max = Long.MAX_VALUE) long capacity,
                                            @ForAll long delta) {
        boolean actual = SpecializedRecipeLogicMath.canApplyHeatDelta(stored, capacity, delta);
        BigInteger next = BigInteger.valueOf(stored).add(BigInteger.valueOf(delta));
        boolean expected = stored <= capacity &&
                next.compareTo(BigInteger.ZERO) >= 0 &&
                next.compareTo(BigInteger.valueOf(capacity)) <= 0;
        assertEquals(expected, actual);
    }

    @Property
    void clampRecipeHeatAndTotalCapacityNeverOverflow(@ForAll long eut, @ForAll int c1, @ForAll int c2) {
        int heat = SpecializedRecipeLogicMath.clampRecipeHeat(eut);
        assertTrue(heat >= 7);
        if (eut >= Integer.MAX_VALUE) {
            assertEquals(Integer.MAX_VALUE, heat);
        }
        int total = SpecializedRecipeLogicMath.addTankCapacity(c1, c2);
        long expected = Math.max(0L, c1) + Math.max(0L, c2);
        assertEquals((int) Math.min(Integer.MAX_VALUE, expected), total);
        assertTrue(total >= 0);
    }
}
