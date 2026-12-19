package gregtech.common.metatileentities.storage;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StorageCapacityPropertyTest {

    @Property
    void gridSideAndTankCapacitiesStayPositiveAndMonotone(
            @ForAll @IntRange(min = -5, max = 30) int tier) {
        int side = StorageCapacityMath.bufferGridSide(tier);
        int slots = StorageCapacityMath.bufferItemSlots(tier);
        int bufTank = StorageCapacityMath.bufferTankCapacity(tier);
        int hugeTank = StorageCapacityMath.hugeBufferTankCapacity(tier);
        int hugeSlot = StorageCapacityMath.hugeBufferSlotCapacity(tier);

        assertTrue(side >= 2 && side <= 11);
        assertEquals(side * side, slots);
        assertTrue(bufTank >= 2000 && bufTank <= Integer.MAX_VALUE);
        assertTrue(hugeTank >= 8000 && hugeTank <= Integer.MAX_VALUE);
        assertTrue(hugeSlot >= 64 && hugeSlot <= Integer.MAX_VALUE);
        assertTrue(hugeTank >= bufTank);
    }

    @Property
    void facingIndexAndCreativeTierAlwaysStayInBounds(
            @ForAll int rawFacing,
            @ForAll @IntRange(min = -5, max = 25) int rawTier,
            @ForAll @IntRange(min = -2, max = 20) int maxTier) {
        int idx = StorageCapacityMath.safeFacingIndex(rawFacing);
        if (rawFacing >= 0 && rawFacing < 6) {
            assertEquals(rawFacing, idx);
        } else {
            assertEquals(0, idx);
        }
        int clamped = StorageCapacityMath.clampCreativeTier(rawTier, maxTier);
        if (maxTier <= 0) {
            assertEquals(0, clamped);
        } else {
            assertTrue(clamped >= 0 && clamped <= maxTier);
        }
    }

    @Property
    void saturatingAddAndMultiplyMatchClampedBigInteger(
            @ForAll @LongRange(min = -100, max = Long.MAX_VALUE) long current,
            @ForAll @LongRange(min = -10, max = Long.MAX_VALUE) long amps,
            @ForAll @LongRange(min = -10, max = Long.MAX_VALUE) long voltage) {
        BigInteger base = BigInteger.valueOf(Math.max(0L, current));
        BigInteger max = BigInteger.valueOf(Long.MAX_VALUE);
        BigInteger expectedAdd = amps > 0L ? base.add(BigInteger.valueOf(amps)).min(max) : base;
        assertEquals(expectedAdd.longValueExact(), StorageCapacityMath.saturatingAddEnergyIO(current, amps));

        BigInteger expectedMul = amps > 0L && voltage > 0L
                ? base.add(BigInteger.valueOf(amps).multiply(BigInteger.valueOf(voltage))).min(max)
                : base;
        assertEquals(expectedMul.longValueExact(),
                StorageCapacityMath.saturatingMultiplyEnergyIO(current, amps, voltage));
    }
}
