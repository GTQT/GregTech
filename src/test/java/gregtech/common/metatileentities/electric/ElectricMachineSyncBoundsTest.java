package gregtech.common.metatileentities.electric;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ElectricMachineSyncBoundsTest {

    @Test
    void alarmClampRadiusEnforcesZeroToOneHundredTwentyEightRange() {
        assertEquals(0, MetaTileEntityAlarm.clampRadius(Integer.MIN_VALUE));
        assertEquals(0, MetaTileEntityAlarm.clampRadius(-1));
        assertEquals(0, MetaTileEntityAlarm.clampRadius(0));
        assertEquals(64, MetaTileEntityAlarm.clampRadius(64));
        assertEquals(128, MetaTileEntityAlarm.clampRadius(128));
        assertEquals(128, MetaTileEntityAlarm.clampRadius(129));
        assertEquals(128, MetaTileEntityAlarm.clampRadius(Integer.MAX_VALUE));
    }

    @Test
    void itemCollectorClampSuckingRangeRejectsNonPositiveAndOversizedRanges() {
        assertEquals(1, MetaTileEntityItemCollector.clampSuckingRange(Integer.MIN_VALUE, 16));
        assertEquals(1, MetaTileEntityItemCollector.clampSuckingRange(0, 16));
        assertEquals(1, MetaTileEntityItemCollector.clampSuckingRange(1, 16));
        assertEquals(8, MetaTileEntityItemCollector.clampSuckingRange(8, 16));
        assertEquals(16, MetaTileEntityItemCollector.clampSuckingRange(16, 16));
        assertEquals(16, MetaTileEntityItemCollector.clampSuckingRange(100_000, 16));
        assertEquals(1, MetaTileEntityItemCollector.clampSuckingRange(50, 0));
    }
}
