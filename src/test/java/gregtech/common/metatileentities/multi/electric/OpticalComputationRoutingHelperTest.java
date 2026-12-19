package gregtech.common.metatileentities.multi.electric;

import gregtech.api.capability.IOpticalComputationProvider;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpticalComputationRoutingHelperTest {

    @Test
    void dataBankEUtUsesChainedCostAndSaturates() {
        assertEquals(0, OpticalComputationRoutingHelper.calculateDataBankEUt(0, 0, 0, 1920, 30720));
        assertEquals(0, OpticalComputationRoutingHelper.calculateDataBankEUt(2, 1, 1, 1920, 0));
        assertEquals(0, OpticalComputationRoutingHelper.calculateDataBankEUt(0, 1, 1, -100, 30720));
        assertEquals(3840, OpticalComputationRoutingHelper.calculateDataBankEUt(0, 1, 1, 1920, 30720));
        assertEquals(92160, OpticalComputationRoutingHelper.calculateDataBankEUt(1, 1, 1, 1920, 30720));
        assertEquals(0, OpticalComputationRoutingHelper.calculateDataBankEUt(-3, -1, -2, 1920, 30720));
        assertEquals(Integer.MAX_VALUE,
                OpticalComputationRoutingHelper.calculateDataBankEUt(100000, 100000, 0, 1920, 30720));
        assertEquals(Integer.MAX_VALUE,
                OpticalComputationRoutingHelper.calculateDataBankEUt(0, 2, 0, Integer.MAX_VALUE, 1));
    }

    @Test
    void switchEUtIgnoresNegativesAndSaturatesAtMaxInt() {
        assertEquals(0, OpticalComputationRoutingHelper.calculateSwitchEUt(0, 0, 480));
        assertEquals(0, OpticalComputationRoutingHelper.calculateSwitchEUt(2, 2, 0));
        assertEquals(0, OpticalComputationRoutingHelper.calculateSwitchEUt(2, 2, -480));
        assertEquals(0, OpticalComputationRoutingHelper.calculateSwitchEUt(-3, -2, 480));
        assertEquals(1440, OpticalComputationRoutingHelper.calculateSwitchEUt(2, 1, 480));
        assertEquals(960, OpticalComputationRoutingHelper.calculateSwitchEUt(-5, 2, 480));
        assertEquals(Integer.MAX_VALUE,
                OpticalComputationRoutingHelper.calculateSwitchEUt(Integer.MAX_VALUE, 1, 2));
        assertEquals(Integer.MAX_VALUE,
                OpticalComputationRoutingHelper.calculateSwitchEUt(2, 1, 1_000_000_000));
    }

    @Test
    void routeRequestWithBridgeSkipsNonBridgingStopsAndClamps() {
        IOpticalComputationProvider noBridge = provider(100, false, 77);
        IOpticalComputationProvider negative = provider(0, true, -5);
        IOpticalComputationProvider partial = provider(20, true, 20);
        IOpticalComputationProvider over = provider(99, true, 99);
        IOpticalComputationProvider unused = provider(50, true, 50);
        List<IOpticalComputationProvider> list = Arrays.asList(noBridge, negative, partial, over, unused);
        Collection<IOpticalComputationProvider> seen = new ArrayList<>();

        assertEquals(0, OpticalComputationRoutingHelper.routeRequestCWUt(0, true, list, seen, true));
        assertEquals(0, OpticalComputationRoutingHelper.routeRequestCWUt(-4, false, list, seen, true));
        assertEquals(0, OpticalComputationRoutingHelper.routeRequestCWUt(10, true, Collections.emptyList(), seen, true));
        assertEquals(20, OpticalComputationRoutingHelper.routeRequestCWUt(
                80, true, Arrays.asList(noBridge, partial), seen, true));
        assertEquals(80, OpticalComputationRoutingHelper.routeRequestCWUt(80, true, list, seen, true));
        assertEquals(20, OpticalComputationRoutingHelper.routeRequestCWUt(20, false, list, seen, true));
    }

    @Test
    void routeRequestWithoutBridgeSkipsSeenProviders() {
        IOpticalComputationProvider seenProvider = provider(100, false, 100);
        IOpticalComputationProvider first = provider(30, false, 30);
        IOpticalComputationProvider second = provider(40, false, 40);
        List<IOpticalComputationProvider> list = Arrays.asList(seenProvider, first, second);
        Collection<IOpticalComputationProvider> seen = new ArrayList<>(Collections.singletonList(seenProvider));

        int total = OpticalComputationRoutingHelper.routeRequestCWUt(100, false, list, seen, false);
        assertEquals(70, total);
        int capped = OpticalComputationRoutingHelper.routeRequestCWUt(25, true, list, seen, false);
        assertEquals(25, capped);
        int exact = OpticalComputationRoutingHelper.routeRequestCWUt(30, true, list, seen, false);
        assertEquals(30, exact);
    }

    @Test
    void aggregateMaxCWUtHandlesBridgeSeenNegativesAndSaturation() {
        IOpticalComputationProvider blocked = provider(50, false, 0);
        IOpticalComputationProvider neg = provider(-10, true, 0);
        IOpticalComputationProvider bigA = provider(Integer.MAX_VALUE - 5, true, 0);
        IOpticalComputationProvider bigB = provider(100, true, 0);
        List<IOpticalComputationProvider> list = Arrays.asList(blocked, neg, bigA, bigB);
        Collection<IOpticalComputationProvider> seen = new ArrayList<>();

        assertEquals(0, OpticalComputationRoutingHelper.aggregateMaxCWUt(Collections.emptyList(), seen, true));
        assertEquals(Integer.MAX_VALUE, OpticalComputationRoutingHelper.aggregateMaxCWUt(list, seen, true));
        seen.add(bigA);
        assertEquals(150, OpticalComputationRoutingHelper.aggregateMaxCWUt(list, seen, false));
        assertEquals(100, OpticalComputationRoutingHelper.aggregateMaxCWUt(
                Arrays.asList(blocked, neg, bigB), new ArrayList<>(), true));
    }

    @Test
    void canAnyBridgeRespectsEmptyResultAndSkipSeen() {
        IOpticalComputationProvider seenTrue = provider(10, true, 10);
        IOpticalComputationProvider unseenFalse = provider(10, false, 10);
        IOpticalComputationProvider unseenTrue = provider(10, true, 10);
        Collection<IOpticalComputationProvider> emptySeen = new ArrayList<>();

        assertTrue(OpticalComputationRoutingHelper.canAnyBridge(Collections.emptyList(), emptySeen, true, false));
        assertFalse(OpticalComputationRoutingHelper.canAnyBridge(Collections.emptyList(), emptySeen, false, true));

        Collection<IOpticalComputationProvider> seen = new ArrayList<>(Collections.singletonList(seenTrue));
        assertFalse(OpticalComputationRoutingHelper.canAnyBridge(
                Arrays.asList(seenTrue, unseenFalse), seen, true, true));
        assertTrue(OpticalComputationRoutingHelper.canAnyBridge(
                Arrays.asList(seenTrue, unseenFalse), seen, false, false));
        assertTrue(OpticalComputationRoutingHelper.canAnyBridge(
                Arrays.asList(seenTrue, unseenFalse, unseenTrue), seen, false, true));
    }

    @Test
    void hasNonBridgingProviderAndRepeaterForwardingCheckBoundaries() {
        IOpticalComputationProvider yes = provider(10, true, 10);
        IOpticalComputationProvider no = provider(10, false, 10);

        assertFalse(OpticalComputationRoutingHelper.hasNonBridgingProvider(Collections.emptyList()));
        assertFalse(OpticalComputationRoutingHelper.hasNonBridgingProvider(Collections.singletonList(yes)));
        assertTrue(OpticalComputationRoutingHelper.hasNonBridgingProvider(Arrays.asList(yes, no)));

        assertFalse(OpticalComputationRoutingHelper.isRepeaterForwarding(0, 0, 0, 0));
        assertFalse(OpticalComputationRoutingHelper.isRepeaterForwarding(1, 0, 0, 1));
        assertFalse(OpticalComputationRoutingHelper.isRepeaterForwarding(0, 1, 1, 0));
        assertTrue(OpticalComputationRoutingHelper.isRepeaterForwarding(1, 1, 0, 0));
        assertTrue(OpticalComputationRoutingHelper.isRepeaterForwarding(0, 0, 1, 1));
        assertTrue(OpticalComputationRoutingHelper.isRepeaterForwarding(2, 1, 1, 2));
    }

    @SuppressWarnings("unchecked")
    private static IOpticalComputationProvider provider(int max, boolean bridge, int provide) {
        IOpticalComputationProvider p = mock(IOpticalComputationProvider.class);
        when(p.getMaxCWUt(any(Collection.class))).thenReturn(max);
        when(p.canBridge(any(Collection.class))).thenReturn(bridge);
        when(p.requestCWUt(anyInt(), anyBoolean(), any(Collection.class))).thenReturn(provide);
        return p;
    }
}
