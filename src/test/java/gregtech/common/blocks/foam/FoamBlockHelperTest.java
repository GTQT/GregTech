package gregtech.common.blocks.foam;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FoamBlockHelperTest {

    @Test
    void foamTranslationKeyAndSandConsumptionFollowModeFlags() {
        assertEquals("gt.foam", FoamBlockHelper.foamTranslationKey(false));
        assertEquals("gt.reinforced_foam", FoamBlockHelper.foamTranslationKey(true));
        assertEquals("sand", FoamBlockHelper.SAND_ORE_DICT);
        assertEquals(16, FoamBlockHelper.SKY_DAYTIME_LIGHT_LEVEL);
        assertEquals(20, FoamBlockHelper.PETRIFICATION_LIGHT_OFFSET);

        assertTrue(FoamBlockHelper.shouldConsumeSand(false));
        assertFalse(FoamBlockHelper.shouldConsumeSand(true));
    }

    @Test
    void petrificationRollBoundAndTriggerEvaluateBoundariesSafely() {
        assertEquals(20, FoamBlockHelper.petrificationRollBound(0));
        assertEquals(5, FoamBlockHelper.petrificationRollBound(15));
        assertEquals(4, FoamBlockHelper.petrificationRollBound(FoamBlockHelper.SKY_DAYTIME_LIGHT_LEVEL));
        assertEquals(2, FoamBlockHelper.petrificationRollBound(18));
        assertEquals(1, FoamBlockHelper.petrificationRollBound(19));
        assertEquals(1, FoamBlockHelper.petrificationRollBound(20));
        assertEquals(1, FoamBlockHelper.petrificationRollBound(32));

        assertTrue(FoamBlockHelper.shouldPetrifyOnRoll(0));
        assertFalse(FoamBlockHelper.shouldPetrifyOnRoll(1));
        assertFalse(FoamBlockHelper.shouldPetrifyOnRoll(-1));
    }

    @Test
    void petrifiedFoamStatsDistinguishReinforcedFromStandard() {
        assertEquals("gt.petrified_foam", FoamBlockHelper.petrifiedTranslationKey(false));
        assertEquals("gt.reinforced_stone", FoamBlockHelper.petrifiedTranslationKey(true));

        assertEquals(4.0f, FoamBlockHelper.petrifiedResistance(false));
        assertEquals(16.0f, FoamBlockHelper.petrifiedResistance(true));

        assertEquals(1.0f, FoamBlockHelper.petrifiedHardness(false));
        assertEquals(4.0f, FoamBlockHelper.petrifiedHardness(true));

        assertEquals(1, FoamBlockHelper.petrifiedHarvestLevel(false));
        assertEquals(2, FoamBlockHelper.petrifiedHarvestLevel(true));
    }

    @Property(tries = 120)
    void petrificationRollBoundIsAlwaysPositiveForAnyLightLevel(
            @ForAll @IntRange(min = -50, max = 100) int lightLevel) {
        int bound = FoamBlockHelper.petrificationRollBound(lightLevel);
        assertTrue(bound >= 1);
        if (lightLevel <= 19) {
            assertEquals(20 - lightLevel, bound);
        } else {
            assertEquals(1, bound);
        }
    }
}
