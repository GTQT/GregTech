package gregtech.common.blocks.explosive;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExplosiveBlockHelperTest {

    @Test
    void chainFuseCalculationMatchesExplosivePresetsAndGuardsSmallFuses() {
        assertEquals(10, ExplosiveBlockHelper.chainFuseRandomBound(40));
        assertEquals(5, ExplosiveBlockHelper.chainFuseBase(40));
        assertEquals(14, ExplosiveBlockHelper.computeChainFuse(40, 9));

        assertEquals(25, ExplosiveBlockHelper.chainFuseRandomBound(100));
        assertEquals(12, ExplosiveBlockHelper.chainFuseBase(100));
        assertEquals(36, ExplosiveBlockHelper.computeChainFuse(100, 24));

        assertEquals(1, ExplosiveBlockHelper.chainFuseRandomBound(4));
        assertEquals(0, ExplosiveBlockHelper.chainFuseRandomBound(3));
        assertEquals(0, ExplosiveBlockHelper.chainFuseRandomBound(-16));
        assertEquals(1, ExplosiveBlockHelper.chainFuseBase(8));
        assertEquals(0, ExplosiveBlockHelper.chainFuseBase(7));
        assertEquals(0, ExplosiveBlockHelper.computeChainFuse(3, 0));
    }

    @Test
    void ignitionActionHandlesEmptyFlintFireChargeCreativeAndOtherItems() {
        assertEquals(ExplosiveBlockHelper.IGNITE_ACTION_NONE,
                ExplosiveBlockHelper.resolveIgnitionAction(true, true, true, false));
        assertEquals(ExplosiveBlockHelper.IGNITE_ACTION_DAMAGE_FLINT,
                ExplosiveBlockHelper.resolveIgnitionAction(false, true, false, false));
        assertEquals(ExplosiveBlockHelper.IGNITE_ACTION_DAMAGE_FLINT,
                ExplosiveBlockHelper.resolveIgnitionAction(false, true, false, true));
        assertEquals(ExplosiveBlockHelper.IGNITE_ACTION_CONSUME_FIRE_CHARGE,
                ExplosiveBlockHelper.resolveIgnitionAction(false, false, true, false));
        assertEquals(ExplosiveBlockHelper.IGNITE_ACTION_NO_ITEM_COST,
                ExplosiveBlockHelper.resolveIgnitionAction(false, false, true, true));
        assertEquals(ExplosiveBlockHelper.IGNITE_ACTION_NONE,
                ExplosiveBlockHelper.resolveIgnitionAction(false, false, false, false));
    }

    @Test
    void harvestPrimeAndTooltipKeysFollowMineAndRedstoneFlags() {
        assertTrue(ExplosiveBlockHelper.shouldPrimeOnHarvest(true, false));
        assertFalse(ExplosiveBlockHelper.shouldPrimeOnHarvest(true, true));
        assertFalse(ExplosiveBlockHelper.shouldPrimeOnHarvest(false, false));
        assertFalse(ExplosiveBlockHelper.shouldPrimeOnHarvest(false, true));

        assertEquals(ExplosiveBlockHelper.BREAKING_TOOLTIP_KEY, ExplosiveBlockHelper.breakingTooltipKey(true));
        assertNull(ExplosiveBlockHelper.breakingTooltipKey(false));
        assertEquals(ExplosiveBlockHelper.LIGHTING_TOOLTIP_KEY, ExplosiveBlockHelper.lightingTooltipKey(false));
        assertNull(ExplosiveBlockHelper.lightingTooltipKey(true));
    }

    @Property(tries = 120)
    void chainFuseBoundAndBaseAreAlwaysNonNegative(
            @ForAll @IntRange(min = -1000, max = 10_000) int fuseLength) {
        int bound = ExplosiveBlockHelper.chainFuseRandomBound(fuseLength);
        int base = ExplosiveBlockHelper.chainFuseBase(fuseLength);

        assertTrue(bound >= 0);
        assertTrue(base >= 0);
        assertEquals(base, ExplosiveBlockHelper.computeChainFuse(fuseLength, 0));
        if (fuseLength >= 4) {
            assertEquals(fuseLength / 4, bound);
            assertEquals(base + bound - 1, ExplosiveBlockHelper.computeChainFuse(fuseLength, bound - 1));
        }
    }
}
