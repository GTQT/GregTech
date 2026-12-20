package gregtech.api.util;

import gregtech.api.GTValues;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GTUtilityMathCoreTest {

    @Test
    void colorPackingConvertsBetweenClMcAndArgbFormats() {
        assertEquals(0x112233FF, GTUtilityMath.convertRGBtoOpaqueRGBA_CL(0x112233));
        assertEquals(0x11223380, GTUtilityMath.convertRGBtoRGBA_CL(0x112233, 0x180));
        assertEquals(0x00112233, GTUtilityMath.convertOpaqueRGBA_CLtoRGB(0x11223380));
        assertEquals(0xFF112233, GTUtilityMath.convertRGBtoOpaqueRGBA_MC(0x112233));
        assertEquals(0x40112233, GTUtilityMath.convertRGBtoOpaqueRGBA_MC(0x112233, 0x40));
        assertEquals(0xFF112233, GTUtilityMath.convertRGBtoARGB(0x112233));
        assertEquals(0x20112233, GTUtilityMath.convertRGBtoARGB(0x20112233, 0xFF));
        assertEquals(0x80112233, GTUtilityMath.convertRGBtoARGB(0x112233, 0x80));
    }

    @Test
    void voltageTierAndExplosionPowerMatchExactBoundaries() {
        assertEquals(GTValues.ULV, GTUtilityMath.getOCTierByVoltage(-1L));
        assertEquals(GTValues.ULV, GTUtilityMath.getOCTierByVoltage(GTValues.V[GTValues.ULV]));
        assertEquals(GTValues.LV, GTUtilityMath.getOCTierByVoltage(GTValues.V[GTValues.ULV] + 1));
        assertEquals(GTValues.LV, GTUtilityMath.getOCTierByVoltage(GTValues.V[GTValues.LV]));
        assertEquals(GTValues.MV, GTUtilityMath.getOCTierByVoltage(GTValues.V[GTValues.LV] + 1));
        assertEquals(GTValues.MAX, GTUtilityMath.getTierByVoltage(GTValues.V[GTValues.MAX]));
        assertEquals(GTValues.MAX, GTUtilityMath.getTierByVoltage(Long.MAX_VALUE));
        assertEquals(GTValues.MAX_TRUE, GTUtilityMath.getOCTierByVoltage(Long.MAX_VALUE));
        assertEquals(GTValues.ULV, GTUtilityMath.getFloorTierByVoltage(GTValues.V[GTValues.LV] - 1));
        assertEquals(GTValues.LV, GTUtilityMath.getFloorTierByVoltage(GTValues.V[GTValues.LV]));
        assertEquals(GTValues.HV, GTUtilityMath.getFloorTierByVoltage(1024L));
        assertEquals(GTValues.HV, GTUtilityMath.getFloorTierByVoltage(512L));
        assertEquals(GTValues.MAX_TRUE, GTUtilityMath.getFloorTierByVoltage(GTValues.VOC[GTValues.MAX_TRUE]));
        assertEquals(GTValues.LV + 1, GTUtilityMath.getExplosionPower(GTValues.V[GTValues.LV]));
    }

    @Test
    void scaleVoltageHandlesDefaultAlreadyScaledLowAndFourFoldPaths() {
        assertEquals(12L, GTUtilityMath.scaleVoltage(12L, GTValues.LV));
        assertEquals(100L, GTUtilityMath.scaleVoltage(100L, GTValues.MV));
        assertEquals(GTValues.V[GTValues.LV] + 1, GTUtilityMath.scaleVoltage(GTValues.V[GTValues.LV] + 1, GTValues.MV));
        assertEquals(GTValues.VHA[GTValues.MV], GTUtilityMath.scaleVoltage(16L, GTValues.MV));
        assertEquals(128L, GTUtilityMath.scaleVoltage(128L, GTValues.MV));
        assertEquals(GTValues.VHA[GTValues.HV], GTUtilityMath.scaleVoltage(2L, GTValues.HV));
        assertEquals(96L, GTUtilityMath.scaleVoltage(24L, GTValues.MV));
        assertEquals(GTValues.VA[GTValues.MV], GTUtilityMath.scaleVoltage(32L, GTValues.MV));
        assertEquals(GTValues.VHA[GTValues.ULV], GTUtilityMath.scaleVoltage(8L, GTValues.ULV));
    }

    @Test
    void tankSizeFunctionsCoverEveryTierAndPreventShiftOverflow() {
        assertEquals(8000, GTUtilityMath.defaultTankSize(GTValues.ULV));
        assertEquals(8000, GTUtilityMath.defaultTankSize(GTValues.LV));
        assertEquals(12000, GTUtilityMath.defaultTankSize(GTValues.MV));
        assertEquals(16000, GTUtilityMath.defaultTankSize(GTValues.HV));
        assertEquals(32000, GTUtilityMath.defaultTankSize(GTValues.EV));
        assertEquals(64000, GTUtilityMath.defaultTankSize(GTValues.IV));
        assertEquals(8000, GTUtilityMath.hvCappedTankSize(GTValues.LV));
        assertEquals(12000, GTUtilityMath.hvCappedTankSize(GTValues.MV));
        assertEquals(16000, GTUtilityMath.hvCappedTankSize(GTValues.HV));
        assertEquals(32000, GTUtilityMath.largeTankSize(GTValues.LV));
        assertEquals(48000, GTUtilityMath.largeTankSize(GTValues.MV));
        assertEquals(64000, GTUtilityMath.largeTankSize(GTValues.HV));
        assertEquals(16000, GTUtilityMath.steamGeneratorTankSize(0));
        assertEquals(16000, GTUtilityMath.steamGeneratorTankSize(1));
        assertEquals(32000, GTUtilityMath.steamGeneratorTankSize(2));
        assertEquals(64000, GTUtilityMath.steamGeneratorTankSize(19));
        assertEquals(4000, GTUtilityMath.genericGeneratorTankSize(0));
        assertEquals(4000, GTUtilityMath.genericGeneratorTankSize(1));
        assertEquals(8000, GTUtilityMath.genericGeneratorTankSize(2));
        assertEquals(16000, GTUtilityMath.genericGeneratorTankSize(19));
    }

    @Test
    void generatorEfficiencyAndOffsetFollowTierTable() {
        assertEquals(1.00, GTUtilityMath.genericGeneratorEfficiency(0));
        assertEquals(0.95, GTUtilityMath.genericGeneratorEfficiency(1));
        assertEquals(0.90, GTUtilityMath.genericGeneratorEfficiency(2));
        assertEquals(0.85, GTUtilityMath.genericGeneratorEfficiency(3));
        assertEquals(0.80, GTUtilityMath.genericGeneratorEfficiency(4));
        assertEquals(0.60, GTUtilityMath.genericGeneratorEfficiency(5));
        assertEquals(1.00, GTUtilityMath.genericGeneratorEfficiency(6));
        assertEquals(1.00, GTUtilityMath.genericGeneratorEfficiency(-1));
        assertEquals(0.90, GTUtilityMath.genericGeneratorEfficiencyWithOffset(7, 5));
        assertEquals(1.00, GTUtilityMath.genericGeneratorEfficiencyWithOffset(4, 5));
    }

    @Test
    void saturatedCastAndMultiplicationClampAtTypeBounds() {
        assertEquals(Integer.MAX_VALUE, GTUtilityMath.safeCastLongToInt(Integer.MAX_VALUE + 1L));
        assertEquals(Integer.MIN_VALUE, GTUtilityMath.safeCastLongToInt(Integer.MIN_VALUE - 1L));
        assertEquals(42, GTUtilityMath.safeCastLongToInt(42L));
        assertEquals(Integer.MAX_VALUE, GTUtilityMath.multiplySaturated(Integer.MAX_VALUE, 2));
        assertEquals(Integer.MIN_VALUE, GTUtilityMath.multiplySaturated(Integer.MIN_VALUE, 2));
        assertEquals(Long.MAX_VALUE, GTUtilityMath.multiplySaturated(Long.MAX_VALUE, 2L));
        assertEquals(Long.MAX_VALUE, GTUtilityMath.multiplySaturated(Long.MIN_VALUE, -2L));
        assertEquals(Long.MIN_VALUE, GTUtilityMath.multiplySaturated(Long.MAX_VALUE, -2L));
        assertEquals(Long.MIN_VALUE, GTUtilityMath.multiplySaturated(-2L, Long.MAX_VALUE));
        assertEquals(0L, GTUtilityMath.multiplySaturated(0L, Long.MIN_VALUE));
        assertEquals(0L, GTUtilityMath.multiplySaturated(Long.MIN_VALUE, 0L));
        assertEquals(-12L, GTUtilityMath.multiplySaturated(-3L, 4L));
        assertEquals(12L, GTUtilityMath.multiplySaturated(-3L, -4L));
    }
}
