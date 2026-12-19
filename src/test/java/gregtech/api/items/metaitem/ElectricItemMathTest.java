package gregtech.api.items.metaitem;

import gregtech.api.capability.IElectricItem;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

class ElectricItemMathTest {

    @Test
    void remainingDurationUnitsAndColorMatchThresholds() {
        assertEquals(0L, ElectricItemMath.remainingSeconds(0L, 32L));
        assertEquals(0L, ElectricItemMath.remainingSeconds(1000L, 0L));
        assertEquals(180L, ElectricItemMath.remainingSeconds(180L * 32L * 20L, 32L));
        assertEquals(0, ElectricItemMath.durationUnitCode(-10L));
        assertEquals(0, ElectricItemMath.durationUnitCode(180L));
        assertEquals(1, ElectricItemMath.durationUnitCode(181L));
        assertEquals(1, ElectricItemMath.durationUnitCode(10800L));
        assertEquals(1, ElectricItemMath.durationUnitCode(10801L));
        assertEquals(2, ElectricItemMath.durationUnitCode(10860L));
        assertEquals(180L, ElectricItemMath.durationDisplayValue(180L));
        assertEquals(3L, ElectricItemMath.durationDisplayValue(181L));
        assertEquals(3L, ElectricItemMath.durationDisplayValue(10860L));
        assertEquals(Long.MAX_VALUE / 32L / 20L, ElectricItemMath.remainingSeconds(Long.MAX_VALUE, 32L));
        assertEquals('c', ElectricItemMath.chargeColorChar(0L, 100L));
        assertEquals('c', ElectricItemMath.chargeColorChar(10L, 0L));
        assertEquals('c', ElectricItemMath.chargeColorChar(29L, 100L));
        assertEquals('e', ElectricItemMath.chargeColorChar(30L, 100L));
        assertEquals('e', ElectricItemMath.chargeColorChar(59L, 100L));
        assertEquals('a', ElectricItemMath.chargeColorChar(60L, 100L));
        assertEquals('a', ElectricItemMath.chargeColorChar(150L, 100L));
    }

    @Test
    void modelIndexBurnTimeTierAndEuTransferClampSafely() {
        assertEquals(0, ElectricItemMath.modelIndex(50L, 0L, 8));
        assertEquals(0, ElectricItemMath.modelIndex(50L, 100L, 0));
        assertEquals(0, ElectricItemMath.modelIndex(-1L, 100L, 8));
        assertEquals(8, ElectricItemMath.modelIndex(150L, 100L, 8));
        assertEquals(4, ElectricItemMath.modelIndex(50L, 100L, 8));
        assertEquals(0, ElectricItemMath.scaledBurnTime(0L, 10L, 10L));
        assertEquals(0, ElectricItemMath.scaledBurnTime(10L, 0L, 10L));
        assertEquals(0, ElectricItemMath.scaledBurnTime(10L, 10L, 0L));
        assertEquals(200, ElectricItemMath.scaledBurnTime(400L, 1814400L, 3628800L));
        assertEquals(Integer.MAX_VALUE, ElectricItemMath.scaledBurnTime(Long.MAX_VALUE, 100L, 1L));
        assertEquals(2, ElectricItemMath.scaledBurnTime(Long.MAX_VALUE, 2L, Long.MAX_VALUE));
        assertEquals(0, ElectricItemMath.clampedTierIndex(-1, 10));
        assertEquals(0, ElectricItemMath.clampedTierIndex(3, 0));
        assertEquals(9, ElectricItemMath.clampedTierIndex(20, 10));
        assertEquals(0L, ElectricItemMath.clampedEuToTransfer(100, 0, 32L));
        assertEquals(0L, ElectricItemMath.clampedEuToTransfer(100, 4, 0L));
        assertEquals(25L, ElectricItemMath.clampedEuToTransfer(100, 4, 32L));
        assertEquals(10L, ElectricItemMath.clampedEuToTransfer(100, 4, 10L));
    }

    @Test
    void transferElectricItemUsesConsistentExternalFlagAndGuardsZeroes() {
        IElectricItem src = Mockito.mock(IElectricItem.class);
        IElectricItem dst = Mockito.mock(IElectricItem.class);
        assertEquals(0L, ElectricItemMath.transferElectricItem(0L, src, dst, false));
        assertEquals(0L, ElectricItemMath.transferElectricItem(100L, null, dst, false));
        assertEquals(0L, ElectricItemMath.transferElectricItem(100L, src, null, false));
        when(dst.chargeable()).thenReturn(false);
        assertEquals(0L, ElectricItemMath.transferElectricItem(100L, src, dst, false));
        when(dst.chargeable()).thenReturn(true);
        when(src.getTier()).thenReturn(2);
        when(src.discharge(100L, 2, false, true, true)).thenReturn(80L);
        when(dst.charge(80L, 2, false, true)).thenReturn(50L);
        when(src.discharge(50L, 2, false, true, false)).thenReturn(50L);
        assertEquals(50L, ElectricItemMath.transferElectricItem(100L, src, dst, false));
        when(src.discharge(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyBoolean())).thenReturn(0L);
        assertEquals(0L, ElectricItemMath.transferElectricItem(100L, src, dst, false));
    }

    @Property
    void scaledBurnTimeMatchesClampedBigInteger(@ForAll long burn, @ForAll long amt, @ForAll long unit) {
        int actual = ElectricItemMath.scaledBurnTime(burn, amt, unit);
        if (burn <= 0L || amt <= 0L || unit <= 0L) {
            assertEquals(0, actual);
            return;
        }
        BigInteger expected = BigInteger.valueOf(burn).multiply(BigInteger.valueOf(amt))
                .divide(BigInteger.valueOf(unit));
        int clamped = expected.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) >= 0 ?
                Integer.MAX_VALUE : expected.intValue();
        assertEquals(clamped, actual);
    }

    @Property
    void modelIndexAlwaysWithinBounds(@ForAll long charge, @ForAll long maxCharge,
                                      @ForAll @IntRange(min = -3, max = 64) int maxIndex) {
        int idx = ElectricItemMath.modelIndex(charge, maxCharge, maxIndex);
        assertTrue(idx >= 0 && idx <= Math.max(0, maxIndex));
    }
}
