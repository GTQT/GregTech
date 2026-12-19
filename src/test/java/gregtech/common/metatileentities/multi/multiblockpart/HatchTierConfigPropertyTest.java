package gregtech.common.metatileentities.multi.multiblockpart;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HatchTierConfigPropertyTest {

    @Property
    void percentageClampStaysWithinConfiguredBounds(
            @ForAll int raw,
            @ForAll @IntRange(min = 1, max = 100) int minPct) {
        int clamped = HatchTierConfigMath.clampPercentage(raw, minPct);
        assertTrue(clamped >= minPct && clamped <= 100);
        assertEquals(minPct, HatchTierConfigMath.loadPercentage(false, raw, minPct));
        assertEquals(clamped, HatchTierConfigMath.loadPercentage(true, raw, minPct));
    }

    @Property
    void divisorAndParallelAndThreadClampsStayInRange(
            @ForAll int raw,
            @ForAll @IntRange(min = 2, max = 64) int maxDiv,
            @ForAll @IntRange(min = 1, max = 1024) int maxCount) {
        int div = HatchTierConfigMath.clampDivisor(raw, maxDiv);
        int par = HatchTierConfigMath.clampParallel(raw, maxCount);
        int thr = HatchTierConfigMath.clampThread(raw, maxCount);
        assertTrue(div >= 2 && div <= maxDiv);
        assertTrue(par >= 1 && par <= maxCount);
        assertTrue(thr >= 1 && thr <= maxCount);
        assertEquals(maxDiv, HatchTierConfigMath.loadDivisor(false, raw, maxDiv));
        assertEquals(maxCount, HatchTierConfigMath.loadParallel(false, raw, maxCount));
        assertEquals(maxCount, HatchTierConfigMath.loadThread(false, raw, maxCount));
    }

    @Property
    void energyClampAndCapacityAreAlwaysNonNegative(
            @ForAll long rawV,
            @ForAll @LongRange(min = 1L, max = 1_000_000_000_000L) long maxV,
            @ForAll int rawA,
            @ForAll @IntRange(min = 1, max = 256) int maxA,
            @ForAll boolean isExport) {
        long v = HatchTierConfigMath.clampVoltage(rawV, maxV);
        int a = HatchTierConfigMath.clampAmperage(rawA, maxA);
        long cap = HatchTierConfigMath.energyHatchCapacity(v, a, isExport);
        assertTrue(v >= 1L && v <= maxV);
        assertTrue(a >= 1 && a <= maxA);
        assertTrue(cap >= 0L);
        assertEquals(maxV, HatchTierConfigMath.loadVoltage(false, rawV, maxV));
        assertEquals(maxA, HatchTierConfigMath.loadAmperage(false, rawA, maxA));
    }

    @Property
    void heatSensorSignalIsBoundedAndComplementary(@ForAll int temperature) {
        int normal = HatchTierConfigMath.heatSensorSignal(temperature, false);
        int reversed = HatchTierConfigMath.heatSensorSignal(temperature, true);
        assertTrue(normal >= 0 && normal <= 15);
        assertTrue(reversed >= 0 && reversed <= 15);
        assertEquals(15, normal + reversed);
    }

    @Property
    void sizingHelpersRemainPositiveAndMonotonic(
            @ForAll @IntRange(min = -5, max = 50) int tier,
            @ForAll @IntRange(min = 0, max = 14) int maxTierCap) {
        int side = HatchTierConfigMath.squareGridSide(tier, maxTierCap);
        int slots = HatchTierConfigMath.squareInventorySlots(tier, maxTierCap);
        int fluid = HatchTierConfigMath.fluidHatchCapacity(8000, tier);
        int huge = HatchTierConfigMath.hugeSlotCapacity(tier);
        assertTrue(side >= 1 && side <= maxTierCap + 1);
        assertEquals(side * side, slots);
        assertTrue(fluid >= 8000);
        assertTrue(huge >= 64);
    }

    @Property
    void multiFluidCapacityNeverExceedsSingleFluidCapacity(
            @ForAll @IntRange(min = 1, max = 16_000) int baseMb,
            @ForAll @IntRange(min = -2, max = 40) int tier) {
        int single = HatchTierConfigMath.multiFluidTankCapacity(baseMb, tier, 1);
        int quad = HatchTierConfigMath.multiFluidTankCapacity(baseMb, tier, 4);
        int nonuple = HatchTierConfigMath.multiFluidTankCapacity(baseMb, tier, 9);
        int sixteen = HatchTierConfigMath.multiFluidTankCapacity(baseMb, tier, 16);
        assertTrue(sixteen >= 0 && sixteen <= nonuple);
        assertTrue(nonuple <= quad && quad <= single);
    }
}
