package gregtech.common.covers;

import gregtech.api.capability.IEnergyContainer;
import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.api.wireless.WirelessEnergyService;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static gregtech.common.wireless.WirelessEnergyNetwork.DEFAULT_CHANNEL_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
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

        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(longs = { 0L, 6L })
    void inputRefundsEveryEuTheDestinationRejects(long accepted) {
        IEnergyContainer container = mock(IEnergyContainer.class);
        WirelessEnergyService service = mock(WirelessEnergyService.class);
        AtomicLong networkBalance = new AtomicLong(17L);
        AtomicLong stored = new AtomicLong();
        when(container.inputsEnergy(SIDE)).thenReturn(true);
        when(container.getEnergyCanBeInserted()).thenReturn(LIMIT);
        when(container.insertEnergy(17L)).thenAnswer(call -> stored.addAndGet(accepted));
        when(service.extractUpTo(OWNER, LIMIT, TransferContext.HATCH))
                .thenAnswer(call -> TransferResult.partial(networkBalance.getAndSet(0L)));
        when(service.insert(eq(OWNER), anyLong(), eq(TransferContext.HATCH))).thenAnswer(call -> {
            long refund = call.getArgument(1);
            networkBalance.addAndGet(refund);
            return TransferResult.success(refund);
        });

        WirelessEnergyCover.pullEnergy(container, SIDE, LIMIT, service, OWNER, BlockPos.ORIGIN);

        assertEquals(accepted, stored.get());
        assertEquals(17L - accepted, networkBalance.get());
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
}
