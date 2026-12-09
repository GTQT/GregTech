package gregtech.api.capability.impl;

import gregtech.api.capability.IEnergyContainer;
import gregtech.common.ConfigHolder;

import net.minecraft.util.EnumFacing;
import net.minecraftforge.energy.EnergyStorage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
