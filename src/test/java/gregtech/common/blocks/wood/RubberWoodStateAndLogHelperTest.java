package gregtech.common.blocks.wood;

import gregtech.common.blocks.wood.BlockRubberLog.RubberWoodState;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RubberWoodStateAndLogHelperTest {

    @Test
    void rubberWoodStateTransitionsAreIdempotentAndLocaleIndependent() {
        Locale previousLocale = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("plain_y", RubberWoodState.PLAIN_Y.getName());
            assertEquals("plain_x", RubberWoodState.PLAIN_X.getName());
            assertEquals("plain_z", RubberWoodState.PLAIN_Z.getName());
            assertEquals("dry_north", RubberWoodState.DRY_NORTH.getName());
            assertEquals("wet_east", RubberWoodState.WET_EAST.getName());
        } finally {
            Locale.setDefault(previousLocale);
        }

        assertTrue(RubberWoodState.PLAIN_Y.isPlain());
        assertFalse(RubberWoodState.PLAIN_Y.canRegenerate());
        assertSame(RubberWoodState.PLAIN_Y, RubberWoodState.PLAIN_Y.getWet());
        assertSame(RubberWoodState.PLAIN_Y, RubberWoodState.PLAIN_Y.getDry());
    }

    @Test
    void dryAndWetStatesRoundTripAndIdempotentlyAvoidOutOfBounds() {
        RubberWoodState[] dryStates = {
                RubberWoodState.DRY_NORTH, RubberWoodState.DRY_SOUTH,
                RubberWoodState.DRY_WEST, RubberWoodState.DRY_EAST
        };
        RubberWoodState[] wetStates = {
                RubberWoodState.WET_NORTH, RubberWoodState.WET_SOUTH,
                RubberWoodState.WET_WEST, RubberWoodState.WET_EAST
        };
        for (int i = 0; i < dryStates.length; i++) {
            RubberWoodState dry = dryStates[i];
            RubberWoodState wet = wetStates[i];
            assertFalse(dry.isPlain());
            assertTrue(dry.canRegenerate());
            assertFalse(wet.canRegenerate());
            assertSame(wet, dry.getWet());
            assertSame(wet, wet.getWet());
            assertSame(dry, wet.getDry());
            assertSame(dry, dry.getDry());
        }
    }

    @Test
    void plainAndWetStateFactoriesHandleAllAxesFacingsAndDefaults() {
        assertSame(RubberWoodState.PLAIN_X, RubberWoodState.getPlainState(EnumFacing.Axis.X));
        assertSame(RubberWoodState.PLAIN_Y, RubberWoodState.getPlainState(EnumFacing.Axis.Y));
        assertSame(RubberWoodState.PLAIN_Z, RubberWoodState.getPlainState(EnumFacing.Axis.Z));
        assertSame(RubberWoodState.PLAIN_Y, RubberWoodState.getPlainState(null));

        assertSame(RubberWoodState.WET_NORTH, RubberWoodState.getWetState(EnumFacing.NORTH));
        assertSame(RubberWoodState.WET_SOUTH, RubberWoodState.getWetState(EnumFacing.SOUTH));
        assertSame(RubberWoodState.WET_WEST, RubberWoodState.getWetState(EnumFacing.WEST));
        assertSame(RubberWoodState.WET_EAST, RubberWoodState.getWetState(EnumFacing.EAST));
        assertSame(RubberWoodState.WET_NORTH, RubberWoodState.getWetState(EnumFacing.UP));
        assertSame(RubberWoodState.WET_NORTH, RubberWoodState.getWetState(EnumFacing.DOWN));
        assertSame(RubberWoodState.WET_NORTH, RubberWoodState.getWetState(null));
    }

    @Test
    void logHelperMetadataPlacementAndOutOfRangeFallbackStaySafe() {
        RubberWoodState[] all = RubberWoodState.values();
        for (int meta = 0; meta < all.length; meta++) {
            assertSame(all[meta], RubberLogHelper.stateFromMeta(meta));
            assertEquals(meta, RubberLogHelper.metaFromState(all[meta]));
        }
        assertSame(RubberWoodState.PLAIN_Y, RubberLogHelper.stateFromMeta(-1));
        assertSame(RubberWoodState.PLAIN_Y, RubberLogHelper.stateFromMeta(11));
        assertSame(RubberWoodState.PLAIN_Y, RubberLogHelper.stateFromMeta(15));
        assertSame(RubberWoodState.PLAIN_Y, RubberLogHelper.stateFromMeta(Integer.MIN_VALUE));

        assertSame(RubberWoodState.PLAIN_X, RubberLogHelper.placementStateForFacing(EnumFacing.EAST));
        assertSame(RubberWoodState.PLAIN_Y, RubberLogHelper.placementStateForFacing(EnumFacing.UP));
        assertSame(RubberWoodState.PLAIN_Z, RubberLogHelper.placementStateForFacing(EnumFacing.NORTH));
    }

    @Test
    void logHelperRollAndInteractionGuardsMatchOriginalRules() {
        assertEquals(6, RubberLogHelper.DROP_RESIN_CHANCE_BOUND);
        assertEquals(7, RubberLogHelper.REGEN_CHANCE_BOUND);
        assertTrue(RubberLogHelper.passesResinDropRoll(0));
        assertFalse(RubberLogHelper.passesResinDropRoll(1));
        assertTrue(RubberLogHelper.passesRegenRoll(0));
        assertFalse(RubberLogHelper.passesRegenRoll(6));

        assertTrue(RubberLogHelper.shouldAttemptTapPlacement(true, true));
        assertFalse(RubberLogHelper.shouldAttemptTapPlacement(true, false));
        assertFalse(RubberLogHelper.shouldAttemptTapPlacement(false, true));
        assertTrue(RubberLogHelper.shouldAttemptResinHarvest(true, true));
        assertFalse(RubberLogHelper.shouldAttemptResinHarvest(true, false));
        assertFalse(RubberLogHelper.shouldAttemptResinHarvest(false, true));
        assertTrue(RubberLogHelper.shouldConsumeOrDamageTool(false));
        assertFalse(RubberLogHelper.shouldConsumeOrDamageTool(true));
    }

    @Property(tries = 120)
    void stateFromMetaNeverThrowsAndRoundTripsInValidRange(@ForAll int meta) {
        RubberWoodState state = RubberLogHelper.stateFromMeta(meta);
        assertNotNull(state);
        if (meta >= 0 && meta < RubberWoodState.values().length) {
            assertEquals(meta, RubberLogHelper.metaFromState(state));
        } else {
            assertSame(RubberWoodState.PLAIN_Y, state);
        }
    }
}
