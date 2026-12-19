package gregtech.common.metatileentities.storage;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StorageCapacityMathTest {

    @ParameterizedTest
    @CsvSource({
            "-3, 2, 4",
            "0, 2, 4",
            "1, 3, 9",
            "9, 11, 121",
            "14, 11, 121"
    })
    void bufferGridSideAndItemSlotsClampToUlvThroughUhv(int tier, int expectedSide, int expectedSlots) {
        assertEquals(expectedSide, StorageCapacityMath.bufferGridSide(tier));
        assertEquals(expectedSlots, StorageCapacityMath.bufferItemSlots(tier));
        assertEquals(2 + Math.min(GTValues.UHV, Math.max(0, tier)), StorageCapacityMath.bufferGridSide(tier));
        int side = StorageCapacityMath.bufferGridSide(tier);
        assertEquals(side * side, StorageCapacityMath.bufferItemSlots(tier));
    }

    @Test
    void bufferAndHugeBufferTankCapacitiesScaleAndSaturate() {
        assertEquals(2000, StorageCapacityMath.bufferTankCapacity(-2));
        assertEquals(2000, StorageCapacityMath.bufferTankCapacity(0));
        assertEquals(4000, StorageCapacityMath.bufferTankCapacity(1));
        assertEquals(2000 << 20, StorageCapacityMath.bufferTankCapacity(20));
        assertEquals(Integer.MAX_VALUE, StorageCapacityMath.bufferTankCapacity(21));
        assertEquals(Integer.MAX_VALUE, StorageCapacityMath.bufferTankCapacity(50));

        assertEquals(8000, StorageCapacityMath.hugeBufferTankCapacity(-1));
        assertEquals(8000, StorageCapacityMath.hugeBufferTankCapacity(0));
        assertEquals(16000, StorageCapacityMath.hugeBufferTankCapacity(1));
        assertEquals(8000 << 18, StorageCapacityMath.hugeBufferTankCapacity(18));
        assertEquals(Integer.MAX_VALUE, StorageCapacityMath.hugeBufferTankCapacity(19));
        assertEquals(Integer.MAX_VALUE, StorageCapacityMath.hugeBufferTankCapacity(40));
    }

    @Test
    void hugeBufferSlotCapacityAvoidsOverflowAtTierThirteen() {
        assertEquals(64, StorageCapacityMath.hugeBufferSlotCapacity(-5));
        assertEquals(64, StorageCapacityMath.hugeBufferSlotCapacity(0));
        assertEquals(256, StorageCapacityMath.hugeBufferSlotCapacity(1));
        assertEquals(1024, StorageCapacityMath.hugeBufferSlotCapacity(2));
        assertEquals(64 << 24, StorageCapacityMath.hugeBufferSlotCapacity(12));
        assertEquals(Integer.MAX_VALUE, StorageCapacityMath.hugeBufferSlotCapacity(13));
        assertEquals(Integer.MAX_VALUE, StorageCapacityMath.hugeBufferSlotCapacity(20));
        assertEquals(Integer.MAX_VALUE, StorageCapacityMath.hugeBufferSlotCapacity(Integer.MAX_VALUE));
    }

    @Test
    void facingIndexAndClampsHandleBoundariesAndNegatives() {
        assertEquals(0, StorageCapacityMath.safeFacingIndex(-1));
        assertEquals(0, StorageCapacityMath.safeFacingIndex(Integer.MIN_VALUE));
        assertEquals(0, StorageCapacityMath.safeFacingIndex(0));
        assertEquals(5, StorageCapacityMath.safeFacingIndex(5));
        assertEquals(0, StorageCapacityMath.safeFacingIndex(6));
        assertEquals(0, StorageCapacityMath.safeFacingIndex(Integer.MAX_VALUE));

        assertEquals(0, StorageCapacityMath.clampCreativeTier(5, 0));
        assertEquals(0, StorageCapacityMath.clampCreativeTier(5, -3));
        assertEquals(0, StorageCapacityMath.clampCreativeTier(-2, 14));
        assertEquals(0, StorageCapacityMath.clampCreativeTier(0, 14));
        assertEquals(7, StorageCapacityMath.clampCreativeTier(7, 14));
        assertEquals(14, StorageCapacityMath.clampCreativeTier(14, 14));
        assertEquals(14, StorageCapacityMath.clampCreativeTier(25, 14));

        assertEquals(0L, StorageCapacityMath.clampNonNegative(-1L));
        assertEquals(0L, StorageCapacityMath.clampNonNegative(Long.MIN_VALUE));
        assertEquals(0L, StorageCapacityMath.clampNonNegative(0L));
        assertEquals(42L, StorageCapacityMath.clampNonNegative(42L));
        assertEquals(0, StorageCapacityMath.clampNonNegativeInt(-1));
        assertEquals(0, StorageCapacityMath.clampNonNegativeInt(Integer.MIN_VALUE));
        assertEquals(0, StorageCapacityMath.clampNonNegativeInt(0));
        assertEquals(99, StorageCapacityMath.clampNonNegativeInt(99));
    }

    @Test
    void saturatingEnergyIOHandlesZeroNegativesAndLongOverflow() {
        assertEquals(10L, StorageCapacityMath.saturatingAddEnergyIO(10L, 0L));
        assertEquals(10L, StorageCapacityMath.saturatingAddEnergyIO(10L, -5L));
        assertEquals(5L, StorageCapacityMath.saturatingAddEnergyIO(-10L, 5L));
        assertEquals(15L, StorageCapacityMath.saturatingAddEnergyIO(10L, 5L));
        assertEquals(Long.MAX_VALUE, StorageCapacityMath.saturatingAddEnergyIO(Long.MAX_VALUE - 4L, 4L));
        assertEquals(Long.MAX_VALUE, StorageCapacityMath.saturatingAddEnergyIO(Long.MAX_VALUE - 4L, 5L));

        assertEquals(10L, StorageCapacityMath.saturatingMultiplyEnergyIO(10L, 0L, 100L));
        assertEquals(10L, StorageCapacityMath.saturatingMultiplyEnergyIO(10L, -2L, 100L));
        assertEquals(10L, StorageCapacityMath.saturatingMultiplyEnergyIO(10L, 2L, 0L));
        assertEquals(10L, StorageCapacityMath.saturatingMultiplyEnergyIO(10L, 2L, -5L));
        assertEquals(200L, StorageCapacityMath.saturatingMultiplyEnergyIO(-3L, 2L, 100L));
        assertEquals(210L, StorageCapacityMath.saturatingMultiplyEnergyIO(10L, 2L, 100L));
        assertEquals(Long.MAX_VALUE - 1L,
                StorageCapacityMath.saturatingMultiplyEnergyIO(0L, Long.MAX_VALUE / 2L, 2L));
        assertEquals(Long.MAX_VALUE, StorageCapacityMath.saturatingMultiplyEnergyIO(0L, Long.MAX_VALUE, 2L));
        assertEquals(Long.MAX_VALUE, StorageCapacityMath.saturatingMultiplyEnergyIO(10L, Long.MAX_VALUE / 2L, 2L));
    }
}
