package gregtech.common.metatileentities.multi.multiblockpart;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HatchSizingMathTest {

    @Test
    void squareGridSideAndSlotsRespectBoundsAndCap() {
        assertEquals(1, HatchTierConfigMath.squareGridSide(-2, 9));
        assertEquals(1, HatchTierConfigMath.squareGridSide(0, 9));
        assertEquals(5, HatchTierConfigMath.squareGridSide(4, 9));
        assertEquals(10, HatchTierConfigMath.squareGridSide(9, 9));
        assertEquals(10, HatchTierConfigMath.squareGridSide(14, 9));
        assertEquals(1, HatchTierConfigMath.squareGridSide(5, -1));
        assertEquals(1, HatchTierConfigMath.squareInventorySlots(-1, 9));
        assertEquals(1, HatchTierConfigMath.squareInventorySlots(0, 9));
        assertEquals(16, HatchTierConfigMath.squareInventorySlots(3, 9));
        assertEquals(100, HatchTierConfigMath.squareInventorySlots(9, 9));
        assertEquals(100, HatchTierConfigMath.squareInventorySlots(14, 9));
    }

    @Test
    void fluidHatchCapacityHandlesNonPositiveAndOverflow() {
        assertEquals(0, HatchTierConfigMath.fluidHatchCapacity(0, 2));
        assertEquals(0, HatchTierConfigMath.fluidHatchCapacity(-8000, 2));
        assertEquals(8000, HatchTierConfigMath.fluidHatchCapacity(8000, -1));
        assertEquals(8000, HatchTierConfigMath.fluidHatchCapacity(8000, 0));
        assertEquals(16_000, HatchTierConfigMath.fluidHatchCapacity(8000, 1));
        assertEquals(64_000, HatchTierConfigMath.fluidHatchCapacity(8000, 3));
        assertEquals(2_097_152_000, HatchTierConfigMath.fluidHatchCapacity(8000, 18));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.fluidHatchCapacity(8000, 19));
        assertEquals(1_073_741_824, HatchTierConfigMath.fluidHatchCapacity(1, 30));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.fluidHatchCapacity(1, 31));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.fluidHatchCapacity(8000, 63));
    }

    @Test
    void multiFluidTankCapacityAppliesSlotDivisors() {
        assertEquals(0, HatchTierConfigMath.multiFluidTankCapacity(0, 2, 4));
        assertEquals(0, HatchTierConfigMath.multiFluidTankCapacity(-100, 2, 9));
        assertEquals(2000, HatchTierConfigMath.multiFluidTankCapacity(8000, 0, 4));
        assertEquals(8000, HatchTierConfigMath.multiFluidTankCapacity(8000, 2, 4));
        assertEquals(1000, HatchTierConfigMath.multiFluidTankCapacity(8000, 0, 9));
        assertEquals(8000, HatchTierConfigMath.multiFluidTankCapacity(8000, 3, 9));
        assertEquals(500, HatchTierConfigMath.multiFluidTankCapacity(8000, 0, 16));
        assertEquals(8000, HatchTierConfigMath.multiFluidTankCapacity(8000, 4, 16));
        assertEquals(8000, HatchTierConfigMath.multiFluidTankCapacity(8000, 0, 6));
        assertEquals(16_000, HatchTierConfigMath.multiFluidTankCapacity(8000, 1, 6));
    }

    @Test
    void multiFluidTankCapacityClampsNegativeTierAndOverflow() {
        assertEquals(2000, HatchTierConfigMath.multiFluidTankCapacity(8000, -2, 4));
        assertEquals(1_073_741_824, HatchTierConfigMath.multiFluidTankCapacity(1, 34, 16));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.multiFluidTankCapacity(1, 35, 16));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.multiFluidTankCapacity(8000, 25, 4));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.multiFluidTankCapacity(Integer.MAX_VALUE, 34, 16));
    }

    @Test
    void hugeSlotCapacityPreventsIntOverflowAtHighTiers() {
        assertEquals(64, HatchTierConfigMath.hugeSlotCapacity(-1));
        assertEquals(64, HatchTierConfigMath.hugeSlotCapacity(0));
        assertEquals(256, HatchTierConfigMath.hugeSlotCapacity(1));
        assertEquals(1024, HatchTierConfigMath.hugeSlotCapacity(2));
        assertEquals(1_073_741_824, HatchTierConfigMath.hugeSlotCapacity(12));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.hugeSlotCapacity(13));
        assertEquals(Integer.MAX_VALUE, HatchTierConfigMath.hugeSlotCapacity(20));
    }
}
