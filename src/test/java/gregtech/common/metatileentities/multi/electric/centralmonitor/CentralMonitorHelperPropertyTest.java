package gregtech.common.metatileentities.multi.electric.centralmonitor;

import net.minecraft.util.EnumFacing;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CentralMonitorHelperPropertyTest {

    @Property(tries = 200)
    void computeScreenXIsSymmetricAroundController(
            @ForAll EnumFacing front,
            @ForAll EnumFacing spin,
            @ForAll @IntRange(min = -1000, max = 1000) int dx,
            @ForAll @IntRange(min = -1000, max = 1000) int dy,
            @ForAll @IntRange(min = -1000, max = 1000) int dz) {
        int ctrlX = 12;
        int ctrlY = -34;
        int ctrlZ = 56;
        int posX = CentralMonitorHelper.computeScreenX(front, spin, ctrlX, ctrlY, ctrlZ,
                ctrlX + dx, ctrlY + dy, ctrlZ + dz);
        int negX = CentralMonitorHelper.computeScreenX(front, spin, ctrlX, ctrlY, ctrlZ,
                ctrlX - dx, ctrlY - dy, ctrlZ - dz);
        assertEquals(posX, negX);
        assertTrue(posX >= -1);
    }

    @Property(tries = 250)
    void sanitizeConfigSlotAndScaleAlwaysProduceValidIdempotentOutputs(
            @ForAll int requestedSlot,
            @ForAll int currentSlot,
            @ForAll("edgeFloats") float requestedScale,
            @ForAll("edgeFloats") float currentScale) {
        int slot = CentralMonitorHelper.sanitizeConfigSlot(requestedSlot, currentSlot);
        float scale = CentralMonitorHelper.sanitizeConfigScale(requestedScale, currentScale);
        assertTrue(slot >= 0);
        assertEquals(slot, CentralMonitorHelper.sanitizeConfigSlot(slot, currentSlot));
        assertTrue(Float.isFinite(scale));
        assertTrue(scale >= 1.0f && scale <= 8.0f);
        assertEquals(scale, CentralMonitorHelper.sanitizeConfigScale(scale, currentScale));
    }

    @Property(tries = 200)
    void clampModeOrdinalAlwaysStaysInBoundsAndIsIdempotent(
            @ForAll int rawOrdinal,
            @ForAll @IntRange(min = 1, max = 64) int modeCount) {
        int clamped = CentralMonitorHelper.clampModeOrdinal(rawOrdinal, modeCount);
        assertTrue(clamped >= 0 && clamped < modeCount);
        assertEquals(clamped, CentralMonitorHelper.clampModeOrdinal(clamped, modeCount));
        if (rawOrdinal >= 0 && rawOrdinal < modeCount) {
            assertEquals(rawOrdinal, clamped);
        }
    }

    @Property(tries = 200)
    void resolvePreviewHeightMatchesRangeContract(
            @ForAll int requestedHeight,
            @ForAll int fallbackHeight) {
        int resolved = CentralMonitorHelper.resolvePreviewHeight(requestedHeight, fallbackHeight);
        if (requestedHeight >= 2 && requestedHeight <= 9) {
            assertEquals(requestedHeight, resolved);
        } else {
            assertEquals(fallbackHeight, resolved);
        }
    }

    @Property(tries = 250)
    void computeMonitorEnergyCostNeverOverflowsOrGoesNegative(
            @ForAll long energyCostPerPart,
            @ForAll int partCount) {
        long actual = CentralMonitorHelper.computeMonitorEnergyCost(energyCostPerPart, partCount);
        assertTrue(actual >= 0L);
        if (energyCostPerPart <= 0L || partCount <= 0) {
            assertEquals(0L, actual);
        } else {
            BigInteger exact = BigInteger.valueOf(energyCostPerPart).multiply(BigInteger.valueOf(partCount));
            BigInteger expected = exact.min(BigInteger.valueOf(Long.MAX_VALUE));
            assertEquals(expected, BigInteger.valueOf(actual));
        }
    }

    @Provide
    Arbitrary<Float> edgeFloats() {
        return Arbitraries.oneOf(
                Arbitraries.floats(),
                Arbitraries.of(0.0f, -0.0f, 0.9999f, 1.0f, 8.0f, 8.0001f,
                        Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY));
    }
}
