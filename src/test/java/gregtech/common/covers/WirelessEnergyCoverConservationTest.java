package gregtech.common.covers;

import gregtech.api.capability.IEnergyContainer;
import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.api.wireless.WirelessEnergyService;
import gregtech.api.wireless.WirelessNetworkView;
import gregtech.common.wireless.WirelessEnergyChannel;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigInteger;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static gregtech.common.wireless.WirelessEnergyNetwork.DEFAULT_CHANNEL_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class WirelessEnergyCoverConservationTest {

    private static final UUID OWNER = new UUID(0L, 1L);
    private static final EnumFacing SIDE = EnumFacing.UP;
    private static final long LIMIT = 32L;

    @Test
    void outputDisabledOnAttachedSideLeavesBothBalancesUntouched() {
        IEnergyContainer container = mock(IEnergyContainer.class);
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        AtomicLong stored = new AtomicLong(64L);
        when(container.getEnergyStored()).thenAnswer(call -> stored.get());
        when(container.extractEnergy(LIMIT)).thenAnswer(call -> {
            stored.addAndGet(-LIMIT);
            return LIMIT;
        });

        CoverWirelessEnergy.pushEnergy(container, SIDE, LIMIT, service, OWNER, DEFAULT_CHANNEL_ID, BlockPos.ORIGIN);

        assertEquals(64L, stored.get());
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(ints = { DEFAULT_CHANNEL_ID, 3 })
    void outputWithStoredButNonExtractableEnergyNeverCreditsTheNetwork(int channel) {
        IEnergyContainer container = mock(IEnergyContainer.class);
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        when(container.outputsEnergy(SIDE)).thenReturn(true);
        when(container.getEnergyStored()).thenReturn(64L);
        when(container.extractEnergy(LIMIT)).thenReturn(0L);

        CoverWirelessEnergy.pushEnergy(container, SIDE, LIMIT, service, OWNER, channel, BlockPos.ORIGIN);

        verify(service, never()).insert(any(), anyInt(), anyLong(), any());
        verify(service, never()).insert(any(), anyLong(), any());
    }

    @Test
    void rejectedInputLeavesChannelCleanWithZeroThroughputAfterTwentyTicks() {
        WirelessEnergyChannel channel = fundedChannel();
        WirelessEnergyService service = channelService(channel);
        IEnergyContainer container = inputContainer();
        when(container.insertEnergy(17L)).thenReturn(0L);

        for (int tick = 0; tick < 20; tick++) {
            WirelessEnergyCover.pullEnergy(container, SIDE, LIMIT, service, OWNER, BlockPos.ORIGIN);
            channel.tickStats();
            assertFalse(channel.checkAndClearDirty());
        }

        assertEquals(BigInteger.valueOf(17L), channel.getStored());
        assertEquals(BigInteger.ZERO, channel.getInputPerSecond());
        assertEquals(BigInteger.ZERO, channel.getOutputPerSecond());
        verify(container, times(20)).insertEnergy(17L);
        verify(service, times(20)).getView(OWNER);
        verifyNoMoreInteractions(service);
    }

    @Test
    void partiallyAcceptedInputDebitsOnlyTheSixEuDelivered() {
        WirelessEnergyChannel channel = fundedChannel();
        WirelessEnergyService service = channelService(channel);
        IEnergyContainer container = inputContainer();
        AtomicLong stored = new AtomicLong();
        when(container.insertEnergy(17L)).thenAnswer(call -> stored.addAndGet(6L));

        WirelessEnergyCover.pullEnergy(container, SIDE, LIMIT, service, OWNER, BlockPos.ORIGIN);
        for (int tick = 0; tick < 20; tick++) {
            channel.tickStats();
        }

        assertEquals(6L, stored.get());
        assertEquals(BigInteger.valueOf(11L), channel.getStored());
        assertEquals(BigInteger.ZERO, channel.getInputPerSecond());
        assertEquals(BigInteger.valueOf(6L), channel.getOutputPerSecond());
        assertTrue(channel.checkAndClearDirty());
        verify(service).getView(OWNER);
        verify(service).extract(OWNER, 6L, TransferContext.HATCH);
        verifyNoMoreInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(longs = { 0L, 5L })
    void outputRefundsEveryEuTheSelectedChannelRejects(long accepted) {
        IEnergyContainer container = mock(IEnergyContainer.class);
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        AtomicLong stored = new AtomicLong(24L);
        AtomicLong networkBalance = new AtomicLong();
        when(container.outputsEnergy(SIDE)).thenReturn(true);
        when(container.getEnergyStored()).thenReturn(stored.get());
        when(container.extractEnergy(24L)).thenAnswer(call -> {
            stored.addAndGet(-12L);
            return 12L;
        });
        when(container.insertEnergy(anyLong())).thenAnswer(call -> {
            long refund = call.getArgument(0);
            stored.addAndGet(refund);
            return refund;
        });
        when(service.insert(OWNER, 3, 12L, TransferContext.HATCH)).thenAnswer(call -> {
            networkBalance.addAndGet(accepted);
            return accepted == 0L ? TransferResult.networkFull() : TransferResult.partial(accepted);
        });

        CoverWirelessEnergy.pushEnergy(container, SIDE, LIMIT, service, OWNER, 3, BlockPos.ORIGIN);

        assertEquals(24L - accepted, stored.get());
        assertEquals(accepted, networkBalance.get());
    }

    private static IEnergyContainer inputContainer() {
        IEnergyContainer container = mock(IEnergyContainer.class);
        when(container.inputsEnergy(SIDE)).thenReturn(true);
        when(container.getEnergyCanBeInserted()).thenReturn(LIMIT);
        return container;
    }

    private static WirelessEnergyChannel fundedChannel() {
        WirelessEnergyChannel channel = new WirelessEnergyChannel(DEFAULT_CHANNEL_ID, "Main");
        channel.insert(17L);
        for (int tick = 0; tick < 20; tick++) {
            channel.tickStats();
        }
        channel.checkAndClearDirty();
        return channel;
    }

    private static WirelessEnergyService channelService(WirelessEnergyChannel channel) {
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        when(service.getView(OWNER)).thenAnswer(call -> new WirelessNetworkView(
                OWNER, channel.getChannelId(), channel.getName(), channel.getStored(),
                channel.getInputPerSecond(), channel.getOutputPerSecond(), false, 0));
        when(service.extract(eq(OWNER), anyLong(), eq(TransferContext.HATCH)))
                .thenAnswer(call -> TransferResult.success(channel.extract(call.<Long>getArgument(1).longValue())));
        when(service.extractUpTo(eq(OWNER), anyLong(), eq(TransferContext.HATCH)))
                .thenAnswer(call -> TransferResult.partial(channel.extractUpTo(call.<Long>getArgument(1))));
        when(service.insert(eq(OWNER), anyLong(), eq(TransferContext.HATCH)))
                .thenAnswer(call -> TransferResult.success(channel.insert(call.<Long>getArgument(1))));
        return service;
    }
}
