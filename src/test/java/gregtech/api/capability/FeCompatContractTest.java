package gregtech.api.capability;

import gregtech.common.ConfigHolder;

import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeCompatContractTest {

    private int previousEuToFeRatio;
    private int previousFeToEuRatio;

    @BeforeEach
    void useDifferentConversionRatios() {
        previousEuToFeRatio = ConfigHolder.compat.energy.euToFeRatio;
        previousFeToEuRatio = ConfigHolder.compat.energy.feToEuRatio;
        ConfigHolder.compat.energy.euToFeRatio = 4;
        ConfigHolder.compat.energy.feToEuRatio = 3;
    }

    @AfterEach
    void restoreConversionRatios() {
        ConfigHolder.compat.energy.euToFeRatio = previousEuToFeRatio;
        ConfigHolder.compat.energy.feToEuRatio = previousFeToEuRatio;
    }

    @Test
    void boundedConversionPreservesExactProductsBeforeSaturating() {
        assertEquals(8, FeCompat.toFeBounded(2, 4, 10));
        assertEquals(10, FeCompat.toFeBounded(3, 4, 10));
        assertEquals(8, FeCompat.toFeBounded(2, 4, 8));
        assertEquals(0, FeCompat.toFeBounded(0, 4, 10));

        long euAtIntLimit = Integer.MAX_VALUE / 4;
        assertEquals(2_147_483_644, FeCompat.toFeBounded(euAtIntLimit, 4, Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, FeCompat.toFeBounded(euAtIntLimit + 1, 4, Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, FeCompat.toFeBounded(Long.MAX_VALUE, 4, Integer.MAX_VALUE));
    }

    @Test
    void insertionRejectsRemainderWhenAlignedResimulationFindsNoFullEu() {
        IEnergyStorage storage = mock(IEnergyStorage.class);
        int feToEuRatio = ConfigHolder.compat.energy.feToEuRatio;
        when(storage.receiveEnergy(anyInt(), eq(true))).thenAnswer(invocation -> {
            int requested = invocation.getArgument(0);
            return requested - requested % feToEuRatio;
        });

        assertEquals(0L, FeCompat.insertEu(storage, 2L));
        verify(storage, never()).receiveEnergy(anyInt(), eq(false));
    }

    @Test
    void insertionChargesOneEuWhenStorageAcceptsOnlyOneFeAfterSimulation() {
        IEnergyStorage storage = mock(IEnergyStorage.class);
        AtomicInteger storedFe = new AtomicInteger();
        when(storage.receiveEnergy(4, true)).thenReturn(4);
        when(storage.receiveEnergy(4, false)).thenAnswer(invocation -> storedFe.incrementAndGet());

        long spentEu = FeCompat.insertEu(storage, 1L);

        assertEquals(1, storedFe.get());
        assertEquals(1L, spentEu);
    }

    @Test
    void insertionAccountsForLargestAlignedFeTransferWithoutOverflow() {
        EnergyStorage storage = new EnergyStorage(Integer.MAX_VALUE);
        int aligned = Integer.MAX_VALUE - Integer.MAX_VALUE % ConfigHolder.compat.energy.euToFeRatio;
        long euInOneTransfer = aligned / ConfigHolder.compat.energy.euToFeRatio;

        assertEquals(euInOneTransfer, FeCompat.insertEu(storage, Long.MAX_VALUE));
        assertEquals(aligned, storage.getEnergyStored());
        assertEquals(0L, FeCompat.insertEu(storage, 1L));
        assertEquals(aligned, storage.getEnergyStored());
    }

    @Test
    void extractionSkipsCommitWhenStorageCannotSupplyAFullEu() {
        IEnergyStorage storage = mock(IEnergyStorage.class);
        when(storage.extractEnergy(8, true)).thenReturn(3);

        long extractedEu = FeCompat.extractEu(storage, 2L);

        assertEquals(0L, extractedEu);
        verify(storage).extractEnergy(8, true);
        verify(storage, never()).extractEnergy(anyInt(), eq(false));
    }

    @Test
    void insertionConvergesAcrossCoprimeAsymmetricRatiosWithoutLosingFe() {
        ConfigHolder.compat.energy.euToFeRatio = 4;
        ConfigHolder.compat.energy.feToEuRatio = 5;
        AtomicInteger storedFe = new AtomicInteger();
        IEnergyStorage storage = mock(IEnergyStorage.class);
        when(storage.receiveEnergy(anyInt(), eq(true))).thenAnswer(invocation -> {
            int requested = invocation.getArgument(0);
            return requested - requested % 5;
        });
        when(storage.receiveEnergy(anyInt(), eq(false))).thenAnswer(invocation -> {
            int requested = invocation.getArgument(0);
            int accepted = requested - requested % 5;
            storedFe.addAndGet(accepted);
            return accepted;
        });

        long spentEu = FeCompat.insertEu(storage, 64L);

        assertEquals(60L, spentEu);
        assertEquals(240, storedFe.get());
    }

    @Test
    void insertionReturnsZeroWhenResimulationDropsToZero() {
        IEnergyStorage storage = mock(IEnergyStorage.class);
        when(storage.receiveEnergy(16, true)).thenReturn(15);
        when(storage.receiveEnergy(12, true)).thenReturn(0);

        assertEquals(0L, FeCompat.insertEu(storage, 4L));
        verify(storage, never()).receiveEnergy(anyInt(), eq(false));
    }

    @Test
    void insertionTerminatesBoundedLoopAndUsesCeilingFallbackOnNonConvergingStorage() {
        IEnergyStorage storage = mock(IEnergyStorage.class);
        when(storage.receiveEnergy(anyInt(), eq(true))).thenAnswer(invocation -> {
            int requested = invocation.getArgument(0);
            return Math.max(0, requested - 1);
        });
        when(storage.receiveEnergy(anyInt(), eq(false))).thenAnswer(invocation -> {
            int requested = invocation.getArgument(0);
            return Math.max(0, requested - 1);
        });

        long spentEu = FeCompat.insertEu(storage, 100L);

        assertEquals(83L, spentEu);
    }
}
