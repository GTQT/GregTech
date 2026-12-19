package gregtech.api.capability.impl;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.common.ConfigHolder;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EUToFEProviderEdgeTest {

    private boolean prevNative;
    private int prevRatio;
    private Capability<IEnergyStorage> prevFeCap;
    private Capability<IEnergyContainer> prevEuCap;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        prevNative = ConfigHolder.compat.energy.nativeEUToFE;
        prevRatio = ConfigHolder.compat.energy.euToFeRatio;
        prevFeCap = CapabilityEnergy.ENERGY;
        prevEuCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        ConfigHolder.compat.energy.nativeEUToFE = true;
        ConfigHolder.compat.energy.euToFeRatio = 4;
        CapabilityEnergy.ENERGY = mock(Capability.class, CALLS_REAL_METHODS);
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.compat.energy.nativeEUToFE = prevNative;
        ConfigHolder.compat.energy.euToFeRatio = prevRatio;
        CapabilityEnergy.ENERGY = prevFeCap;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEuCap;
    }

    @Test
    void disabledConfigAndMissingTileReturnNoCapability() {
        EUToFEProvider provider = new EUToFEProvider(null);
        ConfigHolder.compat.energy.nativeEUToFE = false;
        assertFalse(provider.hasCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));
        assertNull(provider.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));

        ConfigHolder.compat.energy.nativeEUToFE = true;
        assertFalse(provider.hasCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));
        assertNull(provider.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));
        assertNull(provider.getCapability(CapabilityEnergy.ENERGY, EnumFacing.NORTH));
    }

    @Test
    void zeroRatioAndNegativeMaxInputReturnZeroWithoutDividingByZero() {
        IEnergyStorage negative = mock(IEnergyStorage.class);
        when(negative.getMaxEnergyStored()).thenReturn(1000);
        when(negative.getEnergyStored()).thenReturn(400);
        when(negative.receiveEnergy(Integer.MAX_VALUE, true)).thenReturn(-50);
        IEnergyContainer wrapper = new EUToFEProvider(null).new GTEnergyWrapper(negative);

        ConfigHolder.compat.energy.euToFeRatio = 0;
        assertEquals(0L, wrapper.getEnergyCapacity());
        assertEquals(0L, wrapper.getEnergyStored());
        assertEquals(0L, wrapper.getInputVoltage());
        assertEquals(0L, wrapper.getInputAmperage());

        ConfigHolder.compat.energy.euToFeRatio = 4;
        assertEquals(0L, wrapper.getInputVoltage());
        assertEquals(0L, wrapper.getInputAmperage());
    }

    @Test
    void changeEnergyHandlesZeroMinValueAndFlags() {
        EnergyStorage storage = new EnergyStorage(1000, 1000, 1000, 400);
        IEnergyContainer wrapper = new EUToFEProvider(null).new GTEnergyWrapper(storage);

        assertEquals(0L, wrapper.changeEnergy(0L));
        assertEquals(-100L, wrapper.changeEnergy(Long.MIN_VALUE));
        assertEquals(0, storage.getEnergyStored());
        assertEquals(50L, wrapper.changeEnergy(50L));
        assertEquals(200, storage.getEnergyStored());
        assertEquals(200L, wrapper.getEnergyCanBeInserted());
        assertTrue(wrapper.inputsEnergy(EnumFacing.UP));
        assertFalse(wrapper.outputsEnergy(EnumFacing.DOWN));
        assertTrue(wrapper.isOneProbeHidden());
        assertEquals(2L, wrapper.getInputAmperage());
    }

    @Test
    void tileCapabilityChecksConfigCapabilityTypeAndFePresence() {
        SimpleFeTile withFe = new SimpleFeTile(new EnergyStorage(1000, 100, 0));
        SimpleFeTile withoutFe = new SimpleFeTile(null);
        EUToFEProvider feProvider = new EUToFEProvider(withFe);
        EUToFEProvider emptyProvider = new EUToFEProvider(withoutFe);

        assertTrue(feProvider.hasCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));
        assertNotNull(feProvider.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));
        assertFalse(feProvider.hasCapability(CapabilityEnergy.ENERGY, EnumFacing.NORTH));
        assertNull(feProvider.getCapability(CapabilityEnergy.ENERGY, EnumFacing.NORTH));
        assertFalse(emptyProvider.hasCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));
        assertNull(emptyProvider.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));

        ConfigHolder.compat.energy.nativeEUToFE = false;
        assertFalse(feProvider.hasCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));
        assertNull(feProvider.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, EnumFacing.NORTH));
    }

    @Test
    void bufferedDrainStopsCleanlyWhenStorageRejectsOrDeliversZero() {
        EUToFEProvider provider = new EUToFEProvider(null);
        IEnergyContainer priming = provider.new GTEnergyWrapper(new EnergyStorage(10_000, 100, 0));
        assertEquals(1L, priming.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));

        IEnergyStorage blocked = mock(IEnergyStorage.class);
        when(blocked.receiveEnergy(28, true)).thenReturn(0);
        assertEquals(0L, provider.new GTEnergyWrapper(blocked).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));

        IEnergyStorage stalling = mock(IEnergyStorage.class);
        when(stalling.receiveEnergy(28, true)).thenReturn(10);
        when(stalling.receiveEnergy(10, false)).thenReturn(0);
        assertEquals(0L, provider.new GTEnergyWrapper(stalling).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));

        IEnergyStorage partial = mock(IEnergyStorage.class);
        when(partial.receiveEnergy(28, true)).thenReturn(10);
        when(partial.receiveEnergy(10, false)).thenReturn(10);
        assertEquals(0L, provider.new GTEnergyWrapper(partial).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));

        EnergyStorage tail = new EnergyStorage(10_000, 18, 0);
        assertEquals(0L, provider.new GTEnergyWrapper(tail).acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 1L));
        assertEquals(18, tail.getEnergyStored());
    }

    private static final class SimpleFeTile extends TileEntity {
        private final IEnergyStorage storage;

        SimpleFeTile(@Nullable IEnergyStorage storage) {
            this.storage = storage;
        }

        @Override
        public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityEnergy.ENERGY && storage != null;
        }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
            return capability == CapabilityEnergy.ENERGY ? (T) storage : null;
        }
    }
}
