package gregtech.common.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WirelessComputationChannelRequestTest {

    @Test
    void requestCWUtReturnsZeroForNonPositiveEmptyOrNullProvider() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        Collection<IOpticalComputationProvider> seen = new ArrayList<>();

        assertEquals(0, channel.requestCWUt(0, false, seen));
        assertEquals(0, channel.requestCWUt(-10, false, seen));
        assertEquals(0, channel.requestCWUt(32, false, seen));

        channel.registerNode("nullNode", GTValues.IV, 0, 1L, null, 0L);
        assertEquals(0, channel.requestCWUt(32, false, seen));
        assertEquals(0, channel.getAllocatedThisTick());
    }

    @Test
    void requestCWUtAggregatesStopsWhenSatisfiedAndIgnoresNonPositiveSupply() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        AtomicInteger thirdCalls = new AtomicInteger();
        IOpticalComputationProvider zero = fixedProvider(0, null);
        IOpticalComputationProvider first = fixedProvider(30, null);
        IOpticalComputationProvider second = fixedProvider(100, null);
        IOpticalComputationProvider third = fixedProvider(50, thirdCalls);

        channel.registerNode("p0", GTValues.LV, 0, 0L, zero, 0L);
        channel.registerNode("p1", GTValues.IV, 0, 1L, first, 0L);
        channel.registerNode("p2", GTValues.LuV, 0, 2L, second, 0L);
        channel.registerNode("p3", GTValues.ZPM, 0, 3L, third, 0L);

        assertEquals(50, channel.requestCWUt(50, true, new ArrayList<>()));
        assertEquals(0, channel.getAllocatedThisTick());
        assertEquals(0, thirdCalls.get());

        assertEquals(50, channel.requestCWUt(50, false, new ArrayList<>()));
        assertEquals(50, channel.getAllocatedThisTick());
        assertEquals(0, thirdCalls.get());
    }

    @Test
    void requestCWUtClampsOversupplyAndResetsTraversalGuardAfterException() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        IOpticalComputationProvider throwing = mock(IOpticalComputationProvider.class);
        when(throwing.requestCWUt(anyInt(), anyBoolean(), any()))
                .thenThrow(new IllegalStateException("provider failure"));

        channel.registerNode("boom", GTValues.IV, 0, 1L, throwing, 0L);
        assertThrows(IllegalStateException.class,
                () -> channel.requestCWUt(20, false, new ArrayList<>()));
        assertEquals(0, channel.getAllocatedThisTick());

        channel.registerNode("boom", GTValues.IV, 0, 1L, fixedProvider(99, null), 1L);
        assertEquals(20, channel.requestCWUt(20, false, new ArrayList<>()));
        assertEquals(20, channel.getAllocatedThisTick());
    }

    @Test
    void tickStatsRollsOverEveryTwentyTicksAndResetClearsOnlyTickCounter() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        channel.registerNode("p1", GTValues.IV, 0, 1L, fixedProvider(100, null), 0L);

        assertEquals(40, channel.requestCWUt(40, false, new ArrayList<>()));
        for (int i = 0; i < 19; i++) {
            channel.tickStats();
        }
        assertEquals(0, channel.getAllocatedPerSecond());
        assertEquals(40, channel.getAllocatedThisTick());

        channel.resetTickAccounting();
        assertEquals(0, channel.getAllocatedThisTick());
        channel.tickStats();
        assertEquals(40, channel.getAllocatedPerSecond());

        assertEquals(15, channel.requestCWUt(15, false, new ArrayList<>()));
        for (int i = 0; i < 20; i++) {
            channel.tickStats();
        }
        assertEquals(15, channel.getAllocatedPerSecond());
    }

    private static IOpticalComputationProvider fixedProvider(int supply, AtomicInteger counter) {
        IOpticalComputationProvider provider = mock(IOpticalComputationProvider.class);
        when(provider.requestCWUt(anyInt(), anyBoolean(), any())).thenAnswer(invocation -> {
            if (counter != null) {
                counter.incrementAndGet();
            }
            return supply;
        });
        return provider;
    }
}
