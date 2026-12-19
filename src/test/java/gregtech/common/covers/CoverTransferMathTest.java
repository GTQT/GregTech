package gregtech.common.covers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoverTransferMathTest {

    @Test
    void clampRateAndAdjustRateRespectBoundsWithoutOverflow() {
        assertEquals(1, CoverTransferMath.clampRate(0L, 64));
        assertEquals(1, CoverTransferMath.clampRate(-50L, 0));
        assertEquals(1, CoverTransferMath.clampRate(5L, -10));
        assertEquals(32, CoverTransferMath.clampRate(32L, 64));
        assertEquals(64, CoverTransferMath.clampRate(100L, 64));
        assertEquals(Integer.MAX_VALUE, CoverTransferMath.clampRate(Long.MAX_VALUE, Integer.MAX_VALUE));

        assertEquals(Integer.MAX_VALUE, CoverTransferMath.adjustRate(Integer.MAX_VALUE - 2, 10, Integer.MAX_VALUE));
        assertEquals(1, CoverTransferMath.adjustRate(5, Integer.MIN_VALUE, 64));
        assertEquals(12, CoverTransferMath.adjustRate(10, 2, 64));
        assertEquals(8, CoverTransferMath.adjustRate(10, -2, 64));
    }

    @Test
    void saturatingAddAndUpdateTimeNormalizeEdgeInputs() {
        assertEquals(10, CoverTransferMath.saturatingAddInt(10, 0));
        assertEquals(10, CoverTransferMath.saturatingAddInt(10, -5));
        assertEquals(15, CoverTransferMath.saturatingAddInt(10, 5));
        assertEquals(Integer.MAX_VALUE, CoverTransferMath.saturatingAddInt(Integer.MAX_VALUE - 3, 10));
        assertEquals(Integer.MAX_VALUE, CoverTransferMath.saturatingAddInt(10, Integer.MAX_VALUE));

        assertEquals(5, CoverTransferMath.normalizeUpdateTime(0, 5));
        assertEquals(5, CoverTransferMath.normalizeUpdateTime(-12, 5));
        assertEquals(1, CoverTransferMath.normalizeUpdateTime(1, 5));
        assertEquals(40, CoverTransferMath.normalizeUpdateTime(40, 5));
        assertEquals(100, CoverTransferMath.normalizeUpdateTime(100, 5));
        assertEquals(100, CoverTransferMath.normalizeUpdateTime(250, 5));
    }

    @Test
    void pumpRateConversionsAndBucketAlignmentAvoidDoubleMultiplyAndOverflow() {
        assertEquals(3000, CoverTransferMath.toRawPumpRateMb(3, true, 5120));
        assertEquals(5120, CoverTransferMath.toRawPumpRateMb(6, true, 5120));
        assertEquals(10_000_000, CoverTransferMath.toRawPumpRateMb(Integer.MAX_VALUE, true, 10_000_000));
        assertEquals(1, CoverTransferMath.toRawPumpRateMb(0, true, 5120));
        assertEquals(250, CoverTransferMath.toRawPumpRateMb(250, false, 5120));

        assertEquals(3, CoverTransferMath.fromRawPumpRateMb(3500, true));
        assertEquals(3500, CoverTransferMath.fromRawPumpRateMb(3500, false));

        assertEquals(5000, CoverTransferMath.adjustRawPumpRateMb(3000, 2, true, 10_000));
        assertEquals(1, CoverTransferMath.adjustRawPumpRateMb(1500, -5, true, 10_000));
        assertEquals(10_000_000, CoverTransferMath.adjustRawPumpRateMb(5_000_000, Integer.MAX_VALUE, true, 10_000_000));
        assertEquals(3005, CoverTransferMath.adjustRawPumpRateMb(3000, 5, false, 10_000));

        assertEquals(2000, CoverTransferMath.alignPumpRateToBucketMb(2500, 5120));
        assertEquals(1, CoverTransferMath.alignPumpRateToBucketMb(500, 5120));
        assertEquals(2_148_000, CoverTransferMath.alignPumpRateToBucketMb(2_148_500, 5_000_000));
    }

    @Test
    void parseAndFormatFilterFluidRateClampAndRejectInvalidText() {
        assertEquals(1, CoverTransferMath.parseFilterFluidRate("0", false));
        assertEquals(1, CoverTransferMath.parseFilterFluidRate("-9", true));
        assertEquals(250, CoverTransferMath.parseFilterFluidRate("250", false));
        assertEquals(Integer.MAX_VALUE, CoverTransferMath.parseFilterFluidRate("2147483647", false));
        assertEquals(Integer.MAX_VALUE, CoverTransferMath.parseFilterFluidRate("2147483648", false));
        assertEquals(2_147_483_000, CoverTransferMath.parseFilterFluidRate("2147483", true));
        assertEquals(Integer.MAX_VALUE, CoverTransferMath.parseFilterFluidRate("2147484", true));
        assertThrows(NumberFormatException.class, () -> CoverTransferMath.parseFilterFluidRate("abc", false));

        assertEquals("4", CoverTransferMath.formatFilterFluidRate(4500, true));
        assertEquals("4500", CoverTransferMath.formatFilterFluidRate(4500, false));
    }

    @Test
    void computeOverflowToVoidClampsNegativeKeepLimitAndExcess() {
        assertEquals(6, CoverTransferMath.computeOverflowToVoid(10, 4));
        assertEquals(0, CoverTransferMath.computeOverflowToVoid(4, 4));
        assertEquals(0, CoverTransferMath.computeOverflowToVoid(3, 4));
        assertEquals(10, CoverTransferMath.computeOverflowToVoid(10, 0));
        assertEquals(10, CoverTransferMath.computeOverflowToVoid(10, -5));
        assertEquals(0, CoverTransferMath.computeOverflowToVoid(0, 0));
    }

    @ParameterizedTest
    @CsvSource({
            "true,  true,  false, false, false",
            "true,  true,  true,  true,  false",
            "true,  false, false, false, true",
            "true,  false, true,  false, false",
            "true,  false, true,  true,  true",
            "false, true,  false, false, true",
            "false, true,  true,  false, false",
            "false, true,  true,  true,  true"
    })
    void manualInsertAndExtractShareSymmetricDirectionalTruthTable(
            boolean opposingDir, boolean disabled, boolean filtered, boolean matches, boolean expected) {
        assertEquals(expected, CoverTransferMath.allowsManualInsert(opposingDir, disabled, filtered, matches));
        assertEquals(expected, CoverTransferMath.allowsManualExtract(opposingDir, disabled, filtered, matches));
    }

    @ParameterizedTest
    @CsvSource({
            "true,  true,  false, true",
            "true,  false, true,  false",
            "false, true,  false, false",
            "false, false, true,  true"
    })
    void filteredInsertAndExtractRouteByOppositeModeAndAllowFlow(
            boolean oppositeMode, boolean allowFlow, boolean matches, boolean expected) {
        assertEquals(expected, CoverTransferMath.allowsFilteredInsert(oppositeMode, allowFlow, matches));
        assertEquals(expected, CoverTransferMath.allowsFilteredExtract(oppositeMode, allowFlow, matches));
    }
}
