package gregtech.common.metatileentities.multi;

import net.minecraftforge.common.BiomeDictionary;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MultiblockAuxiliaryHelperMathTest {

    @ParameterizedTest
    @CsvSource({
            "-2147483648, 20",
            "0, 20",
            "19, 20",
            "20, 20",
            "55, 55",
            "100, 100",
            "101, 100",
            "2147483647, 100"
    })
    void clampThrottleEnforcesInclusiveBounds(int input, int expected) {
        assertEquals(expected, MultiblockAuxiliaryHelper.clampThrottle(input));
    }

    @ParameterizedTest
    @CsvSource({
            "'', 50, 50",
            "'   ', 5, 20",
            "'%', 150, 100",
            "' % ', 60, 60",
            "'abc', 42, 42",
            "'50%%', 42, 42",
            "'9999999999999999999999', 42, 42",
            "'19', 50, 20",
            "'20', 50, 20",
            "' 65% ', 50, 65",
            "'100%', 50, 100",
            "'101', 50, 100",
            "'-10', 50, 20",
            "'9999999999', 50, 100",
            "'-9999999999', 50, 20"
    })
    void parseThrottleInputHandlesSuffixBoundsAndFallback(String raw, int fallback, int expected) {
        assertEquals(expected, MultiblockAuxiliaryHelper.parseThrottleInput(raw, fallback));
    }

    @Test
    void parseThrottleInputAndValidateTextHandleNullWithoutThrowing() {
        assertEquals(70, MultiblockAuxiliaryHelper.parseThrottleInput(null, 70));
        assertEquals(20, MultiblockAuxiliaryHelper.parseThrottleInput(null, 10));
        assertEquals("70%", MultiblockAuxiliaryHelper.validateThrottleText(null, "70%"));
        assertEquals("70%", MultiblockAuxiliaryHelper.validateThrottleText("", "70%"));
        assertEquals("70%", MultiblockAuxiliaryHelper.validateThrottleText("%", "70%"));
    }

    @ParameterizedTest
    @CsvSource({
            "'   ', '60%', '60%'",
            "' % ', '60%', '60%'",
            "'abc', '60%', '60%'",
            "'50%%', '60%', '60%'",
            "'19', '60%', '20'",
            "'20', '60%', '20'",
            "' 45% ', '60%', '45'",
            "'100%', '60%', '100'",
            "'101', '60%', '100'",
            "'-5%', '60%', '20'"
    })
    void validateThrottleTextClampsValidAndKeepsFallbackOnInvalid(String raw, String fallback, String expected) {
        assertEquals(expected, MultiblockAuxiliaryHelper.validateThrottleText(raw, fallback));
    }

    @ParameterizedTest
    @CsvSource({
            "false, 0, 100",
            "false, 40, 100",
            "true, 0, 20",
            "true, 19, 20",
            "true, 20, 20",
            "true, 75, 75",
            "true, 100, 100",
            "true, 150, 100"
    })
    void readThrottleFromNbtDefaultsWhenMissingAndClampsWhenPresent(boolean hasKey, int raw, int expected) {
        assertEquals(expected, MultiblockAuxiliaryHelper.readThrottleFromNbt(hasKey, raw));
    }

    @Test
    void computeMaxTransferRateSaturatesWithoutOverflow() {
        assertEquals(0L, MultiblockAuxiliaryHelper.computeMaxTransferRate(0L, 100L));
        assertEquals(0L, MultiblockAuxiliaryHelper.computeMaxTransferRate(-1L, 100L));
        assertEquals(0L, MultiblockAuxiliaryHelper.computeMaxTransferRate(100L, 0L));
        assertEquals(0L, MultiblockAuxiliaryHelper.computeMaxTransferRate(100L, -5L));
        assertEquals(128L, MultiblockAuxiliaryHelper.computeMaxTransferRate(32L, 4L));
        assertEquals(Long.MAX_VALUE - 1L, MultiblockAuxiliaryHelper.computeMaxTransferRate(Long.MAX_VALUE / 2L, 2L));
        assertEquals(Long.MAX_VALUE, MultiblockAuxiliaryHelper.computeMaxTransferRate(Long.MAX_VALUE / 2L + 1L, 2L));
        assertEquals(Long.MAX_VALUE, MultiblockAuxiliaryHelper.computeMaxTransferRate(Long.MAX_VALUE, 1L));
    }

    @Test
    void accumulateNetIOAndComputeAverageIOClampAndSaturate() {
        assertEquals(0L, MultiblockAuxiliaryHelper.accumulateNetIO(0L, 0L));
        assertEquals(0L, MultiblockAuxiliaryHelper.accumulateNetIO(-10L, 0L));
        assertEquals(50L, MultiblockAuxiliaryHelper.accumulateNetIO(50L, -5L));
        assertEquals(25L, MultiblockAuxiliaryHelper.accumulateNetIO(-10L, 25L));
        assertEquals(350L, MultiblockAuxiliaryHelper.accumulateNetIO(100L, 250L));
        assertEquals(Long.MAX_VALUE, MultiblockAuxiliaryHelper.accumulateNetIO(Long.MAX_VALUE - 10L, 10L));
        assertEquals(Long.MAX_VALUE, MultiblockAuxiliaryHelper.accumulateNetIO(Long.MAX_VALUE - 10L, 11L));
        assertEquals(0L, MultiblockAuxiliaryHelper.computeAverageIO(0L, 20));
        assertEquals(0L, MultiblockAuxiliaryHelper.computeAverageIO(-20L, 20));
        assertEquals(0L, MultiblockAuxiliaryHelper.computeAverageIO(100L, 0));
        assertEquals(0L, MultiblockAuxiliaryHelper.computeAverageIO(100L, -5));
        assertEquals(0L, MultiblockAuxiliaryHelper.computeAverageIO(19L, 20));
        assertEquals(1L, MultiblockAuxiliaryHelper.computeAverageIO(20L, 20));
        assertEquals(5L, MultiblockAuxiliaryHelper.computeAverageIO(105L, 20));
    }

    @Test
    void computeBiomeWaterModifierFollowsPriorityAndDisablesInNether() {
        Set<BiomeDictionary.Type> waterAndSwamp = typeSet(BiomeDictionary.Type.WATER, BiomeDictionary.Type.SWAMP);
        assertEquals(-1, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(true, waterAndSwamp));
        assertEquals(-1, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                typeSet(BiomeDictionary.Type.NETHER, BiomeDictionary.Type.WATER)));
        assertEquals(1000, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false, waterAndSwamp));
        assertEquals(800, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                typeSet(BiomeDictionary.Type.SWAMP, BiomeDictionary.Type.JUNGLE)));
        assertEquals(800, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                Collections.singleton(BiomeDictionary.Type.WET)));
        assertEquals(350, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                typeSet(BiomeDictionary.Type.JUNGLE, BiomeDictionary.Type.SNOWY)));
        assertEquals(300, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                typeSet(BiomeDictionary.Type.SNOWY, BiomeDictionary.Type.PLAINS)));
        assertEquals(250, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                typeSet(BiomeDictionary.Type.PLAINS, BiomeDictionary.Type.COLD)));
        assertEquals(250, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                Collections.singleton(BiomeDictionary.Type.FOREST)));
    }

    @Test
    void computeBiomeWaterModifierHandlesColdBeachAndDefault() {
        assertEquals(175, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                typeSet(BiomeDictionary.Type.COLD, BiomeDictionary.Type.BEACH)));
        assertEquals(170, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                Collections.singleton(BiomeDictionary.Type.BEACH)));
        assertEquals(100, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false,
                Collections.singleton(BiomeDictionary.Type.END)));
        assertEquals(100, MultiblockAuxiliaryHelper.computeBiomeWaterModifier(false, Collections.emptySet()));
    }

    private static Set<BiomeDictionary.Type> typeSet(BiomeDictionary.Type... types) {
        return new HashSet<>(Arrays.asList(types));
    }

    @Test
    void computeHatchModifierAndWaterProductionHandleBoundaries() {
        assertEquals(1, MultiblockAuxiliaryHelper.computeHatchModifier(true, 8000));
        assertEquals(1, MultiblockAuxiliaryHelper.computeHatchModifier(true, 16000));
        assertEquals(2, MultiblockAuxiliaryHelper.computeHatchModifier(false, 8000));
        assertEquals(4, MultiblockAuxiliaryHelper.computeHatchModifier(false, 7999));
        assertEquals(4, MultiblockAuxiliaryHelper.computeHatchModifier(false, 16000));
        assertEquals(0, MultiblockAuxiliaryHelper.computeWaterProduction(-1, 2, false));
        assertEquals(0, MultiblockAuxiliaryHelper.computeWaterProduction(-1, 2, true));
        assertEquals(0, MultiblockAuxiliaryHelper.computeWaterProduction(0, 2, true));
        assertEquals(0, MultiblockAuxiliaryHelper.computeWaterProduction(100, 0, false));
        assertEquals(0, MultiblockAuxiliaryHelper.computeWaterProduction(100, -1, true));
        assertEquals(100, MultiblockAuxiliaryHelper.computeWaterProduction(100, 1, false));
        assertEquals(150, MultiblockAuxiliaryHelper.computeWaterProduction(100, 1, true));
        assertEquals(262, MultiblockAuxiliaryHelper.computeWaterProduction(175, 1, true));
        assertEquals(Integer.MAX_VALUE, MultiblockAuxiliaryHelper.computeWaterProduction(Integer.MAX_VALUE, 1, false));
        assertEquals(Integer.MAX_VALUE, MultiblockAuxiliaryHelper.computeWaterProduction(Integer.MAX_VALUE, 1, true));
        assertEquals(Integer.MAX_VALUE, MultiblockAuxiliaryHelper.computeWaterProduction(1_000_000_000, 3, false));
    }
}
