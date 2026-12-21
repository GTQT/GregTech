package gregtech.common.blocks;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockLampHelperTest {

    @Test
    void bitmaskEncodeAndDecodeRoundTripAcrossAllSixteenStates() {
        for (int meta = 0; meta < 16; meta++) {
            boolean bloom = BlockLampHelper.isBloomEnabled(meta);
            boolean light = BlockLampHelper.isLightEnabled(meta);
            boolean inverted = BlockLampHelper.isInverted(meta);
            boolean powered = BlockLampHelper.isPowered(meta);

            assertEquals((meta & 1) == 0, bloom);
            assertEquals((meta & 2) == 0, light);
            assertEquals((meta & 4) != 0, inverted);
            assertEquals((meta & 8) != 0, powered);
            assertEquals(meta, BlockLampHelper.encodeMeta(bloom, light, inverted, powered));
        }
    }

    @Test
    void damageDroppedClearsPoweredBitAndPreservesItemFlags() {
        for (int meta = 0; meta < 16; meta++) {
            int dropped = BlockLampHelper.damageDropped(meta);
            assertEquals(meta & 7, dropped);
            assertFalse(BlockLampHelper.isPowered(dropped));
            assertEquals(BlockLampHelper.isBloomEnabled(meta), BlockLampHelper.isBloomEnabled(dropped));
            assertEquals(BlockLampHelper.isLightEnabled(meta), BlockLampHelper.isLightEnabled(dropped));
            assertEquals(BlockLampHelper.isInverted(meta), BlockLampHelper.isInverted(dropped));
        }
        assertEquals(8, BlockLampHelper.ITEM_METADATA_STATES);
    }

    @Test
    void lightActivityAndValueFollowInvertedXorAndLightFlag() {
        assertTrue(BlockLampHelper.isLightActive(false, false));
        assertFalse(BlockLampHelper.isLightActive(false, true));
        assertFalse(BlockLampHelper.isLightActive(true, false));
        assertTrue(BlockLampHelper.isLightActive(true, true));

        assertEquals(15, BlockLampHelper.getLightValue(true, false, false));
        assertEquals(0, BlockLampHelper.getLightValue(true, false, true));
        assertEquals(0, BlockLampHelper.getLightValue(true, true, false));
        assertEquals(15, BlockLampHelper.getLightValue(true, true, true));
        assertEquals(0, BlockLampHelper.getLightValue(false, false, false));
        assertEquals(0, BlockLampHelper.getLightValue(false, true, true));
    }

    @Test
    void setBlockStateFlagsIncludeLightRecheckOnlyWhenLightEnabled() {
        int lightFlags = BlockLampHelper.getSetBlockStateFlags(true);
        int noLightFlags = BlockLampHelper.getSetBlockStateFlags(false);

        assertEquals(10, lightFlags);
        assertEquals(2, noLightFlags);
        assertEquals(BlockLampHelper.FLAG_CLIENT_UPDATE | BlockLampHelper.FLAG_LIGHT_RECHECK, lightFlags);
        assertEquals(BlockLampHelper.FLAG_CLIENT_UPDATE, noLightFlags);
        assertEquals(4, BlockLampHelper.UNPOWER_DELAY_TICKS);
    }

    @Test
    void redstoneTransitionsHandleBlockAddedNeighborChangedAndUpdateTick() {
        assertEquals(BlockLampHelper.ACTION_NONE, BlockLampHelper.resolveBlockAddedAction(false, false));
        assertEquals(BlockLampHelper.ACTION_NONE, BlockLampHelper.resolveBlockAddedAction(true, true));
        assertEquals(BlockLampHelper.ACTION_SET_POWERED, BlockLampHelper.resolveBlockAddedAction(false, true));
        assertEquals(BlockLampHelper.ACTION_SET_UNPOWERED, BlockLampHelper.resolveBlockAddedAction(true, false));

        assertEquals(BlockLampHelper.ACTION_NONE, BlockLampHelper.resolveNeighborChangedAction(false, false));
        assertEquals(BlockLampHelper.ACTION_SET_POWERED, BlockLampHelper.resolveNeighborChangedAction(false, true));
        assertEquals(BlockLampHelper.ACTION_NONE, BlockLampHelper.resolveNeighborChangedAction(true, true));
        assertEquals(BlockLampHelper.ACTION_SCHEDULE_UNPOWER,
                BlockLampHelper.resolveNeighborChangedAction(true, false));

        assertEquals(BlockLampHelper.ACTION_NONE, BlockLampHelper.resolveUpdateTickAction(false, false));
        assertEquals(BlockLampHelper.ACTION_NONE, BlockLampHelper.resolveUpdateTickAction(false, true));
        assertEquals(BlockLampHelper.ACTION_NONE, BlockLampHelper.resolveUpdateTickAction(true, true));
        assertEquals(BlockLampHelper.ACTION_SET_UNPOWERED, BlockLampHelper.resolveUpdateTickAction(true, false));
    }

    @Test
    void bloomRenderActiveRequiresBothActiveLightAndBloomFlag() {
        assertTrue(BlockLampHelper.isBloomRenderActive(true, false, false));
        assertTrue(BlockLampHelper.isBloomRenderActive(true, true, true));
        assertFalse(BlockLampHelper.isBloomRenderActive(true, false, true));
        assertFalse(BlockLampHelper.isBloomRenderActive(true, true, false));
        assertFalse(BlockLampHelper.isBloomRenderActive(false, false, false));
        assertFalse(BlockLampHelper.isBloomRenderActive(false, false, true));
        assertFalse(BlockLampHelper.isBloomRenderActive(false, true, false));
        assertFalse(BlockLampHelper.isBloomRenderActive(false, true, true));
    }

    @Test
    void appendTooltipKeysEmitsExactKeysInOrderForDisabledFlagsAndInverted() {
        List<String> none = new ArrayList<>();
        BlockLampHelper.appendTooltipKeys(false, true, true, none::add);
        assertEquals(Collections.emptyList(), none);

        List<String> all = new ArrayList<>();
        BlockLampHelper.appendTooltipKeys(true, false, false, all::add);
        assertEquals(Arrays.asList(
                BlockLampHelper.TOOLTIP_INVERTED,
                BlockLampHelper.TOOLTIP_NO_BLOOM,
                BlockLampHelper.TOOLTIP_NO_LIGHT), all);

        List<String> noBloomOnly = new ArrayList<>();
        BlockLampHelper.appendTooltipKeys(false, false, true, noBloomOnly::add);
        assertEquals(Collections.singletonList(BlockLampHelper.TOOLTIP_NO_BLOOM), noBloomOnly);

        List<String> noLightOnly = new ArrayList<>();
        BlockLampHelper.appendTooltipKeys(false, true, false, noLightOnly::add);
        assertEquals(Collections.singletonList(BlockLampHelper.TOOLTIP_NO_LIGHT), noLightOnly);
    }
}
