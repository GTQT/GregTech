package gregtech.common.covers;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverDigitalInterfaceHelperTest {

    @Test
    void modeSubscriptionAndSyncGuardsCoverAllOrdinals() {
        assertTrue(CoverDigitalInterfaceHelper.isSubscribableModeOrdinal(0));
        assertTrue(CoverDigitalInterfaceHelper.isSubscribableModeOrdinal(3));
        assertFalse(CoverDigitalInterfaceHelper.isSubscribableModeOrdinal(-1));
        assertFalse(CoverDigitalInterfaceHelper.isSubscribableModeOrdinal(4));

        int[] proxy = new int[] { 1, 0, 2, 0 };
        assertTrue(CoverDigitalInterfaceHelper.shouldSyncMode(0, proxy, 0));
        assertFalse(CoverDigitalInterfaceHelper.shouldSyncMode(1, proxy, 0));
        assertTrue(CoverDigitalInterfaceHelper.shouldSyncMode(4, proxy, 0));
        assertFalse(CoverDigitalInterfaceHelper.shouldSyncMode(4, proxy, 1));
        assertFalse(CoverDigitalInterfaceHelper.shouldSyncMode(4, proxy, 4));
    }

    @Test
    void modeUpdateIgnoreAndNextSlotPreserveExistingSlotWhenNegative() {
        assertTrue(CoverDigitalInterfaceHelper.shouldIgnoreModeUpdate(1, 3, 2, 1, 3, 2));
        assertTrue(CoverDigitalInterfaceHelper.shouldIgnoreModeUpdate(1, 3, 2, 1, -1, 2));
        assertFalse(CoverDigitalInterfaceHelper.shouldIgnoreModeUpdate(1, 3, 2, 0, -1, 2));
        assertFalse(CoverDigitalInterfaceHelper.shouldIgnoreModeUpdate(1, 3, 2, 1, 0, 2));
        assertFalse(CoverDigitalInterfaceHelper.shouldIgnoreModeUpdate(1, 3, 2, 1, 4, 2));
        assertFalse(CoverDigitalInterfaceHelper.shouldIgnoreModeUpdate(1, 3, 2, 1, 3, 5));

        assertEquals(3, CoverDigitalInterfaceHelper.resolveNextSlot(3, -1));
        assertEquals(0, CoverDigitalInterfaceHelper.resolveNextSlot(3, 0));
        assertEquals(7, CoverDigitalInterfaceHelper.resolveNextSlot(3, 7));
    }

    @Test
    void resolveSlotArrowClickWrapsSafelyOnAllHorizontalSides() {
        assertEquals(4, CoverDigitalInterfaceHelper.resolveSlotArrowClick(0, 5, 3, 2.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(0, CoverDigitalInterfaceHelper.resolveSlotArrowClick(4, 5, 3, 14.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(0, CoverDigitalInterfaceHelper.resolveSlotArrowClick(0, 0, 3, 2.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(0, CoverDigitalInterfaceHelper.resolveSlotArrowClick(
                Integer.MAX_VALUE, Integer.MAX_VALUE, 3, 14.0 / 16.0, 14.0 / 16.0, 0.0));

        assertEquals(1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 2, 14.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 4, 0.0, 14.0 / 16.0, 2.0 / 16.0));
        assertEquals(1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 5, 0.0, 14.0 / 16.0, 14.0 / 16.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 1, 2.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 8.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 2.0 / 16.0, 2.0 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 2.0 / 16.0, 15.5 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 2.0 / 16.0, 15.0 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 2.0 / 16.0, 12.0 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 1.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 4.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 12.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(-1, CoverDigitalInterfaceHelper.resolveSlotArrowClick(2, 5, 3, 15.0 / 16.0, 14.0 / 16.0, 0.0));
        assertEquals(2, CoverDigitalInterfaceHelper.resolveSlotArrowClick(1, 5, 3, 14.0 / 16.0, 14.0 / 16.0, 0.0));
    }

    @Test
    void appendEnergyHistoryCapsWindowAndHandlesShortOutList() {
        List<Long> in = new ArrayList<>();
        List<Long> out = new ArrayList<>();
        for (long i = 1; i <= 15; i++) {
            CoverDigitalInterfaceHelper.appendEnergyHistory(in, out, i, i * 10L, 13);
        }
        assertEquals(13, in.size());
        assertEquals(13, out.size());
        assertEquals(3L, in.get(0));
        assertEquals(150L, out.get(12));

        List<Long> onlyOut = new ArrayList<>();
        CoverDigitalInterfaceHelper.appendEnergyHistory(in, onlyOut, 99L, 990L, 13);
        assertEquals(13, in.size());
        assertTrue(onlyOut.isEmpty());
    }

    @Test
    void statusColorBarGeometryAndContrastAvoidOverflow() {
        assertEquals(0xFFFF2F39, CoverDigitalInterfaceHelper.resolveMachineStatusColor(0L, 100L, true));
        assertEquals(0xFFFF2F39, CoverDigitalInterfaceHelper.resolveMachineStatusColor(-1L, 10L, true));
        assertEquals(0xFFFF2F39, CoverDigitalInterfaceHelper.resolveMachineStatusColor(
                Long.MAX_VALUE / 10L, Long.MAX_VALUE, true));
        assertEquals(0xFF00FF00, CoverDigitalInterfaceHelper.resolveMachineStatusColor(
                Long.MAX_VALUE / 10L + 1L, Long.MAX_VALUE, true));
        assertEquals(0xFFFF662E, CoverDigitalInterfaceHelper.resolveMachineStatusColor(10L, 100L, false));
        assertEquals(0xFF00FF00, CoverDigitalInterfaceHelper.resolveMachineStatusColor(0L, 0L, true));
        assertEquals(0xFF00FF00, CoverDigitalInterfaceHelper.resolveMachineStatusColor(-1L, 0L, true));
        assertEquals(0xFF00FF00, CoverDigitalInterfaceHelper.resolveMachineStatusColor(10L, 100L, true));
        assertEquals(0xFFFF2F39, CoverDigitalInterfaceHelper.resolveMachineStatusColor(9L, 100L, true));

        assertEquals(0.001f, CoverDigitalInterfaceHelper.computeBarWidth(5L, 0L, 0.001f));
        assertEquals(14f / 16f, CoverDigitalInterfaceHelper.computeBarWidth(
                Long.MAX_VALUE, Long.MAX_VALUE, 0f), 1e-6f);
        assertEquals(0f, CoverDigitalInterfaceHelper.computeFluidBarHeight(10, 0));
        assertEquals(5f / 16f, CoverDigitalInterfaceHelper.computeFluidBarHeight(500, 1000), 1e-6f);
        assertEquals(0x0, CoverDigitalInterfaceHelper.selectContrastTextColor(0x808080));
        assertEquals(0xFFFFFFFF, CoverDigitalInterfaceHelper.selectContrastTextColor(0x7F7F7F));
        assertEquals(0xFFFFFFFF, CoverDigitalInterfaceHelper.selectContrastTextColor(0xFF0000));
        assertEquals(0xFFFFFFFF, CoverDigitalInterfaceHelper.selectContrastTextColor(0x00FF00));
        assertEquals(0xFFFFFFFF, CoverDigitalInterfaceHelper.selectContrastTextColor(0x0000FF));
        assertEquals(0x0, CoverDigitalInterfaceHelper.selectContrastTextColor(0x00FFFF));
    }

    @Test
    void formatDisplayAmountCoversAllModesAndHugeValuesWithoutOverflow() {
        assertEquals("75%", CoverDigitalInterfaceHelper.formatDisplayAmount(75L, 3));
        assertEquals("500mB", CoverDigitalInterfaceHelper.formatDisplayAmount(500L, 0));
        assertEquals("1.5B", CoverDigitalInterfaceHelper.formatDisplayAmount(1500L, 0));
        assertEquals("500", CoverDigitalInterfaceHelper.formatDisplayAmount(500L, 1));
        assertEquals("2.5K", CoverDigitalInterfaceHelper.formatDisplayAmount(2500L, 1));
        assertEquals("500EU", CoverDigitalInterfaceHelper.formatDisplayAmount(500L, 2));
        assertEquals("12.3KEU", CoverDigitalInterfaceHelper.formatDisplayAmount(12300L, 2));
        assertEquals("KB", CoverDigitalInterfaceHelper.unitSuffix(2, 1));
        assertEquals("MB", CoverDigitalInterfaceHelper.unitSuffix(3, 1));
        assertEquals("GB", CoverDigitalInterfaceHelper.unitSuffix(4, 1));
        assertEquals("M", CoverDigitalInterfaceHelper.unitSuffix(2, 2));
        assertEquals("G", CoverDigitalInterfaceHelper.unitSuffix(3, 2));
        assertEquals("T", CoverDigitalInterfaceHelper.unitSuffix(4, 2));
        assertEquals("MEU", CoverDigitalInterfaceHelper.unitSuffix(2, 3));
        assertEquals("GEU", CoverDigitalInterfaceHelper.unitSuffix(3, 3));
        assertEquals("TEU", CoverDigitalInterfaceHelper.unitSuffix(4, 3));
        assertTrue(CoverDigitalInterfaceHelper.formatDisplayAmount(Long.MAX_VALUE, 2).endsWith("PEU"));
        assertTrue(CoverDigitalInterfaceHelper.formatDisplayAmount(Long.MAX_VALUE, 0).endsWith("TB"));
        assertTrue(CoverDigitalInterfaceHelper.formatDisplayAmount(Long.MAX_VALUE, 1).endsWith("P"));
        assertEquals("500", CoverDigitalInterfaceHelper.formatDisplayAmount(500L, 4));
        assertEquals("2.5", CoverDigitalInterfaceHelper.formatDisplayAmount(2500L, 4));
        assertEquals("", CoverDigitalInterfaceHelper.unitSuffix(9, 1));
        assertEquals("", CoverDigitalInterfaceHelper.unitSuffix(0, 2));
        assertEquals("", CoverDigitalInterfaceHelper.unitSuffix(9, 2));
        assertEquals("", CoverDigitalInterfaceHelper.unitSuffix(9, 3));
        assertEquals("", CoverDigitalInterfaceHelper.unitSuffix(0, 0));
    }
}
