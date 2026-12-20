package gregtech.api.util;

import gregtech.api.capability.IHeatable;
import gregtech.api.heat.IThermalEndpoint;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeatHatchUtilTest {

    private static IHeatable tank(long stored, long cap, int temp) {
        long[] state = { stored };
        return new IHeatable() {
            @Override public long transferHeat(long heatToTransfer, int sourceTemperature) { return 0; }
            @Override public long getHeatStored() { return state[0]; }
            @Override public long getHeatCapacity() { return cap; }
            @Override public int getTemperature() { return temp; }
            @Override public void setTemperature(int temperature) {}
            @Override public int getMaxTemperature() { return temp; }
            @Override public void setMaxTemperature(int maxTemperature) {}
            @Override public boolean canAcceptHeat() { return true; }
            @Override public long changeHeat(long amount) {
                long next = Math.max(0L, Math.min(cap, state[0] + amount));
                long delta = next - state[0];
                state[0] = next;
                return delta;
            }
        };
    }

    @Test
    void usableHeatAndOperatingTempSaturateAndFilterByTemperature() {
        assertEquals(0L, HeatHatchUtil.getUsableHeat(null, 300));
        assertEquals(0, HeatHatchUtil.getQualifiedOperatingTemperature(null, 300, 10));
        assertEquals(0, HeatHatchUtil.getQualifiedOperatingTemperature(Collections.emptyList(), 300, 10));
        List<IHeatable> list = Arrays.asList(null, tank(Long.MAX_VALUE - 5, Long.MAX_VALUE, 500),
                tank(100, 1000, 500), tank(500, 1000, 200));
        assertEquals(Long.MAX_VALUE, HeatHatchUtil.getUsableHeat(list, 300));
        assertEquals(500, HeatHatchUtil.getQualifiedOperatingTemperature(list, 300, 100));
        assertEquals(0, HeatHatchUtil.getQualifiedOperatingTemperature(list, 300, 0));
    }

    @Test
    void consumeQualifiedHeatHandlesSingleMultiSimulateAndEndpointMismatch() {
        IHeatable hot = tank(100, 200, 400);
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(null, 0, 300, false));
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(null, 1, 300, false));
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(hot), -1, 300, false));
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(null), 10, 300, false));
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(Collections.emptyList(), 10, 300, false));
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(hot), 500, 300, false));
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(hot), 50, 500, false));
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(hot), 60, 300, true));
        assertEquals(100, hot.getHeatStored());
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(hot), 60, 300, false));
        assertEquals(40, hot.getHeatStored());
        IHeatable lying = new IHeatable() {
            @Override public long transferHeat(long heatToTransfer, int sourceTemperature) { return 0; }
            @Override public long getHeatStored() { return 50; }
            @Override public long getHeatCapacity() { return 100; }
            @Override public int getTemperature() { return 400; }
            @Override public void setTemperature(int temperature) {}
            @Override public int getMaxTemperature() { return 400; }
            @Override public void setMaxTemperature(int maxTemperature) {}
            @Override public boolean canAcceptHeat() { return true; }
            @Override public long changeHeat(long amount) { return 0; }
        };
        assertThrows(IllegalStateException.class,
                () -> HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(lying), 10, 300, false));
    }

    @Test
    void removeHeatSaturatesAndHandlesStalledHatches() {
        List<IHeatable> huge = Arrays.asList(
                tank(Long.MAX_VALUE / 2 + 10, Long.MAX_VALUE, 500),
                tank(Long.MAX_VALUE / 2 + 10, Long.MAX_VALUE, 500));
        assertEquals(100L, HeatHatchUtil.removeHeat(huge, 100L));
        assertEquals(-100L, HeatHatchUtil.distribute(Collections.singletonList(tank(100, 200, 300)), Long.MIN_VALUE));
        assertEquals(0L, HeatHatchUtil.distribute(null, 50L));
        assertEquals(0L, HeatHatchUtil.addHeat(Collections.emptyList(), 50L));
        assertEquals(0L, HeatHatchUtil.removeHeat(Arrays.asList(null, tank(0, 100, 300)), 50L));
        IHeatable full = tank(100, 100, 400);
        assertEquals(0L, HeatHatchUtil.addHeat(Collections.singletonList(full), 20L));
        IHeatable stuck = new IHeatable() {
            @Override public long transferHeat(long h, int t) { return 0; }
            @Override public long changeHeat(long h) { return 0; }
            @Override public int getTemperature() { return 400; }
            @Override public void setTemperature(int t) {}
            @Override public int getMaxTemperature() { return 400; }
            @Override public void setMaxTemperature(int t) {}
            @Override public long getHeatCapacity() { return 100; }
            @Override public long getHeatStored() { return 50; }
            @Override public boolean canAcceptHeat() { return true; }
        };
        assertEquals(0L, HeatHatchUtil.addHeat(Collections.singletonList(stuck), 20L));
        assertEquals(0L, HeatHatchUtil.removeHeat(Collections.singletonList(stuck), 20L));
    }

    @Test
    void consumeQualifiedHeatHandlesThermalEndpointsAndMultiHatchFailure() {
        IHeatable ep = org.mockito.Mockito.mock(IHeatable.class,
                org.mockito.Mockito.withSettings().extraInterfaces(IThermalEndpoint.class));
        org.mockito.Mockito.when(ep.getTemperature()).thenReturn(400);
        org.mockito.Mockito.when(((IThermalEndpoint) ep).getUsableHeat(300)).thenReturn(60L);
        org.mockito.Mockito.when(((IThermalEndpoint) ep).tryConsumeHeat(20L, 300, false)).thenReturn(20L);
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(ep), 20L, 300, false));
        List<IHeatable> multi = Arrays.asList(tank(60, 100, 400), tank(60, 100, 500));
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(multi, 80L, 300, true));
        assertTrue(HeatHatchUtil.consumeQualifiedHeat(multi, 80L, 300, false));
        assertEquals(40L, multi.get(0).getHeatStored() + multi.get(1).getHeatStored());
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(multi, 500L, 300, false));
        org.mockito.Mockito.when(((IThermalEndpoint) ep).getUsableHeat(400)).thenReturn(60L);
        org.mockito.Mockito.when(((IThermalEndpoint) ep).tryConsumeHeat(40L, 400, true)).thenReturn(0L);
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(Arrays.asList(ep, tank(60, 100, 400)), 80L, 300, true));
        assertEquals(60L, HeatHatchUtil.getUsableHeat(Collections.singletonList(ep), 300));
    }

    @Test
    void distributeBalancesEvenlyAndSingleEndpointRejectsShortConsume() {
        IHeatable a = tank(0, 100, 400);
        IHeatable b = tank(0, 100, 400);
        List<IHeatable> pair = Arrays.asList(a, b);
        assertEquals(50L, HeatHatchUtil.distribute(pair, 50L));
        assertEquals(25L, a.getHeatStored());
        assertEquals(25L, b.getHeatStored());
        assertEquals(-30L, HeatHatchUtil.distribute(pair, -30L));
        assertEquals(10L, a.getHeatStored());
        assertEquals(10L, b.getHeatStored());
        IHeatable shortEp = org.mockito.Mockito.mock(IHeatable.class,
                org.mockito.Mockito.withSettings().extraInterfaces(IThermalEndpoint.class));
        org.mockito.Mockito.when(shortEp.getTemperature()).thenReturn(400);
        org.mockito.Mockito.when(((IThermalEndpoint) shortEp).tryConsumeHeat(20L, 300, false)).thenReturn(19L);
        assertFalse(HeatHatchUtil.consumeQualifiedHeat(Collections.singletonList(shortEp), 20L, 300, false));
    }

    @Property
    void addAndRemoveHeatConserveExactTotals(@ForAll @IntRange(min = 0, max = 500) int s1,
                                             @ForAll @IntRange(min = 0, max = 500) int s2,
                                             @ForAll @LongRange(min = 0, max = 1200) long amount) {
        IHeatable h1 = tank(s1, 500, 400);
        IHeatable h2 = tank(s2, 500, 400);
        List<IHeatable> list = Arrays.asList(h1, h2);
        long added = HeatHatchUtil.addHeat(list, amount);
        assertEquals(Math.min(amount, 1000L - s1 - s2), added);
        assertEquals(s1 + s2 + added, h1.getHeatStored() + h2.getHeatStored());
        long removed = HeatHatchUtil.removeHeat(list, amount);
        assertEquals(Math.min(amount, s1 + s2 + added), removed);
        assertEquals(s1 + s2 + added - removed, h1.getHeatStored() + h2.getHeatStored());
    }
}
