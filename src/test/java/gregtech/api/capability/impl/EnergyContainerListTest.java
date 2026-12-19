package gregtech.api.capability.impl;

import gregtech.api.capability.IEnergyContainer;

import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnergyContainerListTest {

    @Test
    void passesOnlyUnacceptedAmperageToSubsequentContainers() {
        IEnergyContainer first = mock(IEnergyContainer.class);
        IEnergyContainer second = mock(IEnergyContainer.class);
        when(first.acceptEnergyFromNetwork(null, 32L, 5L)).thenReturn(3L);
        when(second.acceptEnergyFromNetwork(isNull(), eq(32L), anyLong()))
                .thenAnswer(call -> call.getArgument(2, Long.class));

        EnergyContainerList aggregate = new EnergyContainerList(Arrays.asList(first, second));

        assertEquals(5L, aggregate.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 5L));
    }

    @Test
    void compressesLongAmperageWithoutScanningItsFactors() {
        IEnergyContainer energy = mock(IEnergyContainer.class);
        when(energy.getInputVoltage()).thenReturn(32L);
        when(energy.getInputAmperage()).thenReturn(1L << 40, 1L << 41, Long.MAX_VALUE);
        EnergyContainerList aggregate = new EnergyContainerList(Collections.singletonList(energy));

        assertEquals(1L, aggregate.getInputAmperage());
        assertEquals(2L, aggregate.getInputAmperage());
        assertEquals(Long.MAX_VALUE, aggregate.getInputVoltage());
    }

    @Test
    void freeCapacityRemainsVisibleWhenStoredAndTotalBothSaturate() {
        IEnergyContainer full = mock(IEnergyContainer.class);
        IEnergyContainer empty = mock(IEnergyContainer.class);
        when(full.getEnergyCapacity()).thenReturn(Long.MAX_VALUE);
        when(full.getEnergyStored()).thenReturn(Long.MAX_VALUE);
        when(empty.getEnergyCapacity()).thenReturn(64L);
        when(empty.getEnergyCanBeInserted()).thenReturn(64L);
        EnergyContainerList aggregate = new EnergyContainerList(Arrays.asList(full, empty));

        assertEquals(64L, aggregate.getEnergyCanBeInserted());
        assertEquals(Long.MAX_VALUE, aggregate.getEnergyCapacity());
        assertEquals(Long.MAX_VALUE, aggregate.getEnergyStored());
    }

    @Test
    void saturatesOutputCompressionAndPerSecondRates() {
        IEnergyContainer first = mock(IEnergyContainer.class);
        IEnergyContainer second = mock(IEnergyContainer.class);
        when(first.getOutputVoltage()).thenReturn(Long.MAX_VALUE / 2L);
        when(first.getOutputAmperage()).thenReturn(4L);
        when(first.getInputPerSec()).thenReturn(Long.MAX_VALUE - 10L);
        when(first.getOutputPerSec()).thenReturn(Long.MAX_VALUE - 5L);
        when(second.getOutputVoltage()).thenReturn(1024L);
        when(second.getOutputAmperage()).thenReturn(4L);
        when(second.getInputPerSec()).thenReturn(100L);
        when(second.getOutputPerSec()).thenReturn(100L);

        EnergyContainerList aggregate = new EnergyContainerList(Arrays.asList(first, second));

        assertEquals(2L, aggregate.getOutputAmperage());
        assertEquals(Long.MAX_VALUE / 2L, aggregate.getOutputVoltage());
        assertEquals(Long.MAX_VALUE, aggregate.getInputPerSec());
        assertEquals(Long.MAX_VALUE, aggregate.getOutputPerSec());
    }

    @Test
    void partialAcceptEnergyAndChangeEnergyCoverMinValueAndZeroGuards() {
        IEnergyContainer first = mock(IEnergyContainer.class);
        IEnergyContainer second = mock(IEnergyContainer.class);
        when(first.acceptEnergyFromNetwork(null, 32L, 5L)).thenReturn(2L);
        when(second.acceptEnergyFromNetwork(null, 32L, 3L)).thenReturn(1L);
        when(first.changeEnergy(Long.MIN_VALUE)).thenReturn(Long.MIN_VALUE);
        when(first.changeEnergy(-100L)).thenReturn(-40L);
        when(second.changeEnergy(-60L)).thenReturn(-20L);
        AtomicLong v1 = new AtomicLong(32L);
        AtomicLong v2 = new AtomicLong(16L);
        when(first.getInputVoltage()).thenAnswer(call -> v1.get());
        when(second.getInputVoltage()).thenAnswer(call -> v2.get());
        EnergyContainerList list = new EnergyContainerList(Arrays.asList(first, second));

        assertEquals(0L, list.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 0L));
        assertEquals(3L, list.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 5L));
        assertEquals(0L, list.changeEnergy(0L));
        assertEquals(Long.MIN_VALUE, list.changeEnergy(Long.MIN_VALUE));
        assertEquals(-60L, list.changeEnergy(-100L));
        assertEquals(32L, list.getHighestInputVoltage());
        assertEquals(1, list.getNumHighestInputContainers());
        assertEquals(1, list.getNumHighestInputContainers());
        v1.set(64L);
        v2.set(64L);
        assertEquals(2, list.getNumHighestInputContainers());
    }
}
