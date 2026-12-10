package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.IEnergyContainer;
import gregtech.common.ConfigHolder;

import net.minecraft.util.EnumFacing;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EUToFEProviderBufferTest {

    private int previousEuToFeRatio;

    @BeforeEach
    void setRatio() {
        previousEuToFeRatio = ConfigHolder.compat.energy.euToFeRatio;
        ConfigHolder.compat.energy.euToFeRatio = 4;
    }

    @AfterEach
    void restoreRatio() {
        ConfigHolder.compat.energy.euToFeRatio = previousEuToFeRatio;
    }

    @Test
    void bufferedTransferConservesFeAcrossNonDivisibleMaxReceive() {
        EnergyStorage storage = new EnergyStorage(100_000, 100, 0);
        IEnergyContainer wrapper = new EUToFEProvider(null).new GTEnergyWrapper(storage);

        long totalAmps = 0L;
        for (int tick = 0; tick < 32; tick++) {
            totalAmps += wrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 2L);
        }

        assertEquals(25L, totalAmps);
        assertEquals(3_200, storage.getEnergyStored());
    }

    @Test
    void bufferedTransferChargesOnlyNewPacketAmpsWhenBufferPlusEvenPacketMatchesReceive() {
        EUToFEProvider provider = new EUToFEProvider(null);
        EnergyStorage primingStorage = new EnergyStorage(10_000, 300, 0);
        IEnergyContainer primingWrapper = provider.new GTEnergyWrapper(primingStorage);
        assertEquals(1L, primingWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 128L, 1L));

        EnergyStorage targetStorage = new EnergyStorage(10_000, 340, 0);
        IEnergyContainer targetWrapper = provider.new GTEnergyWrapper(targetStorage);
        long amps = targetWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 2L);

        assertEquals(1L, amps);
        assertEquals(340, targetStorage.getEnergyStored());

        EnergyStorage probeStorage = new EnergyStorage(10_000, 128, 0);
        IEnergyContainer probeWrapper = provider.new GTEnergyWrapper(probeStorage);
        assertEquals(1L, probeWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 2L));
        assertEquals(128, probeStorage.getEnergyStored());
    }

    @Test
    void bufferedTransferPreservesPositiveRemainderWhenReceiveExceedsMaxPacket() {
        EUToFEProvider provider = new EUToFEProvider(null);
        EnergyStorage primingStorage = new EnergyStorage(10_000, 300, 0);
        IEnergyContainer primingWrapper = provider.new GTEnergyWrapper(primingStorage);
        assertEquals(1L, primingWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 128L, 1L));

        EnergyStorage targetStorage = new EnergyStorage(10_000, 350, 0);
        IEnergyContainer targetWrapper = provider.new GTEnergyWrapper(targetStorage);
        assertEquals(2L, targetWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 2L));
        assertEquals(350, targetStorage.getEnergyStored());

        EnergyStorage drainStorage = new EnergyStorage(10_000, 118, 0);
        IEnergyContainer drainWrapper = provider.new GTEnergyWrapper(drainStorage);
        assertEquals(0L, drainWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 2L));
        assertEquals(118, drainStorage.getEnergyStored());
    }

    @Test
    void opvPacketDoesNotCorruptStorageOrRepeatFullDrain() {
        EnergyStorage storage = new EnergyStorage(10_000, 100, 0, 500);
        IEnergyContainer wrapper = new EUToFEProvider(null).new GTEnergyWrapper(storage);

        assertEquals(1L, wrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, GTValues.V[GTValues.OpV], 1L));
        assertEquals(600, storage.getEnergyStored());
        assertEquals(0L, wrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, GTValues.V[GTValues.OpV], 1L));
        assertEquals(700, storage.getEnergyStored());

        EnergyStorage fullStorage = new EnergyStorage(10_000, 100, 0, 10_000);
        IEnergyContainer fullWrapper = new EUToFEProvider(null).new GTEnergyWrapper(fullStorage);
        assertEquals(0L, fullWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, GTValues.V[GTValues.OpV], 1L));
        assertEquals(10_000, fullStorage.getEnergyStored());
    }

    @Test
    void maxTierUsesLongPacketAndPreservesLongBufferWithoutTruncation() {
        EUToFEProvider provider = new EUToFEProvider(null);
        EnergyStorage initial = new EnergyStorage(10_000, 100, 0);
        assertEquals(1L, provider.new GTEnergyWrapper(initial).acceptEnergyFromNetwork(
                EnumFacing.NORTH, GTValues.V[GTValues.MAX], 1L));
        assertEquals(100, initial.getEnergyStored());

        long totalDrained = initial.getEnergyStored();
        for (int i = 0; i < 3; i++) {
            EnergyStorage sink = new EnergyStorage(Integer.MAX_VALUE, Integer.MAX_VALUE, 0);
            assertEquals(0L, provider.new GTEnergyWrapper(sink).acceptEnergyFromNetwork(
                    EnumFacing.NORTH, GTValues.V[GTValues.MAX], 1L));
            totalDrained += sink.getEnergyStored();
        }
        EnergyStorage tail = new EnergyStorage(2_147_483_551, 2_147_483_551, 0);
        assertEquals(0L, provider.new GTEnergyWrapper(tail).acceptEnergyFromNetwork(
                EnumFacing.NORTH, GTValues.V[GTValues.MAX], 1L));
        totalDrained += tail.getEnergyStored();

        assertEquals(4L * GTValues.V[GTValues.MAX], totalDrained);
        EnergyStorage probe = new EnergyStorage(10_000, 128, 0);
        assertEquals(1L, provider.new GTEnergyWrapper(probe).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertEquals(128, probe.getEnergyStored());
    }

    @Test
    void rejectsInvalidInputsAndNegativeStorageResponsesWithoutCorruptingBuffer() {
        EUToFEProvider provider = new EUToFEProvider(null);
        IEnergyContainer priming = provider.new GTEnergyWrapper(new EnergyStorage(10_000, 100, 0));
        assertEquals(1L, priming.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));

        IEnergyStorage negativeStorage = mock(IEnergyStorage.class);
        when(negativeStorage.receiveEnergy(28, true)).thenReturn(28);
        when(negativeStorage.receiveEnergy(156, true)).thenReturn(100);
        when(negativeStorage.receiveEnergy(100, false)).thenReturn(-10);

        IEnergyContainer negativeWrapper = provider.new GTEnergyWrapper(negativeStorage);
        assertEquals(0L, negativeWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 0L, 1L));
        assertEquals(0L, negativeWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 0L));
        assertEquals(0L, negativeWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, Long.MAX_VALUE, 1L));
        assertEquals(0L, negativeWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));

        ConfigHolder.compat.energy.euToFeRatio = 0;
        assertEquals(0L, negativeWrapper.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        ConfigHolder.compat.energy.euToFeRatio = 4;
        EnergyStorage drainAfter = new EnergyStorage(10_000, 28, 0);
        assertEquals(0L, provider.new GTEnergyWrapper(drainAfter).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertEquals(28, drainAfter.getEnergyStored());
    }

    @Test
    void clampsOverdeliveringStorageToOfferedAmperageWithNonNegativeBuffer() {
        EUToFEProvider provider = new EUToFEProvider(null);
        IEnergyStorage overdelivering = mock(IEnergyStorage.class);
        when(overdelivering.receiveEnergy(128, true)).thenReturn(128);
        when(overdelivering.receiveEnergy(128, false)).thenReturn(500);

        long amps = provider.new GTEnergyWrapper(overdelivering).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L);

        assertEquals(1L, amps);
        EnergyStorage probe = new EnergyStorage(10_000, 128, 0);
        assertEquals(1L, provider.new GTEnergyWrapper(probe).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertEquals(128, probe.getEnergyStored());
    }
}
