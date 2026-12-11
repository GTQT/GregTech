package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.IEnergyContainer;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.electric.MetaTileEntityCharger;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.HeadlessServerWorld;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class EnergyContainerBatteryChargerTest {

    @RegisterExtension
    static final HeadlessMteTestExtension HEADLESS = new HeadlessMteTestExtension();

    @Test
    void extractionLeavesBothBatteriesAndPacketBufferUntouched() {
        TrackingCharger charger = new TrackingCharger(null);
        IElectricItem first = installBattery(charger, 0, 80_000L, true);
        IElectricItem second = installBattery(charger, 1, 128L, true);
        EnergyContainerBatteryCharger container = charger.container();
        NBTTagCompound saved = new NBTTagCompound();
        saved.setLong("EnergyStored", 64L);
        container.deserializeNBT(saved);

        for (int i = 0; i < 4; i++) {
            assertEquals(0L, container.extractEnergy(32L));
        }
        assertEquals(80_000L, first.getCharge());
        assertEquals(128L, second.getCharge());
        assertEquals(64L, container.serializeNBT().getLong("EnergyStored"));
    }

    @Test
    void insertionChargesOnlyTheRequestedAmountAcrossSlotsWithoutAWorld() {
        TrackingCharger charger = new TrackingCharger(null);
        IElectricItem nearlyFull = installBattery(charger, 0, 79_995L, true);
        IElectricItem empty = installBattery(charger, 1, 0L, true);
        EnergyContainerBatteryCharger container = charger.container();

        assertEquals(32L, container.insertEnergy(32L));
        assertEquals(80_000L, nearlyFull.getCharge());
        assertEquals(27L, empty.getCharge());
        assertEquals(0, charger.energyChanges);
    }

    @Test
    void disposableBatteryRejectsMaximumInsertion() {
        TrackingCharger charger = new TrackingCharger(new HeadlessServerWorld());
        IElectricItem battery = installBattery(charger, 0, 128L, false);
        EnergyContainerBatteryCharger container = charger.container();

        assertEquals(0L, container.insertEnergy(Long.MAX_VALUE));
        assertEquals(128L, battery.getCharge());
        assertEquals(0L, container.serializeNBT().getLong("EnergyStored"));
        assertEquals(0, charger.energyChanges);
    }

    @Test
    @SuppressWarnings("unchecked")
    void insertionChargesFeStorageOnlyWhenItCanReceive() {
        TrackingCharger charger = new TrackingCharger(null);
        EnergyStorage receiveOnly = new EnergyStorage(128, 128, 0);
        EnergyStorage extractOnly = new EnergyStorage(128, 0, 128);
        Capability<IEnergyStorage> previousCapability = CapabilityEnergy.ENERGY;
        boolean previousNative = ConfigHolder.compat.energy.nativeEUToFE;
        int previousRatio = ConfigHolder.compat.energy.euToFeRatio;
        try {
            CapabilityEnergy.ENERGY = mock(Capability.class);
            ConfigHolder.compat.energy.nativeEUToFE = true;
            ConfigHolder.compat.energy.euToFeRatio = 4;
            charger.getImportItems().setStackInSlot(0, feStack(extractOnly));
            charger.getImportItems().setStackInSlot(1, feStack(receiveOnly));

            assertEquals(16L, charger.container().insertEnergy(16L));
            assertEquals(64, receiveOnly.getEnergyStored());
            assertEquals(0, extractOnly.getEnergyStored());
        } finally {
            CapabilityEnergy.ENERGY = previousCapability;
            ConfigHolder.compat.energy.nativeEUToFE = previousNative;
            ConfigHolder.compat.energy.euToFeRatio = previousRatio;
        }
    }

    @Test
    void successfulServerInsertionRecordsActualInputAndNotifiesOnce() {
        TrackingCharger charger = new TrackingCharger(new HeadlessServerWorld());
        IElectricItem battery = installBattery(charger, 0, 79_990L, true);
        EnergyContainerBatteryCharger container = charger.container();

        int dirtyBeforeInsertion = charger.dirtyCalls;
        assertEquals(10L, container.insertEnergy(32L));
        assertEquals(80_000L, battery.getCharge());
        assertEquals(0L, container.insertEnergy(32L));
        container.update();

        assertEquals(dirtyBeforeInsertion + 1, charger.dirtyCalls);
        assertEquals(1, charger.energyChanges);
        assertEquals(10L, container.getInputPerSec());
    }

    @Test
    void networkPacketsStillUseAndReplenishTheInternalBuffer() {
        TrackingCharger charger = new TrackingCharger(new HeadlessServerWorld());
        IElectricItem battery = installBattery(charger, 0, 79_999L, true);
        EnergyContainerBatteryCharger container = charger.container();
        NBTTagCompound saved = new NBTTagCompound();
        saved.setLong("EnergyStored", 64L);
        container.deserializeNBT(saved);

        assertEquals(1L, container.acceptEnergyFromNetwork(null, 32L, 1L));
        assertEquals(80_000L, battery.getCharge());
        assertEquals(95L, container.serializeNBT().getLong("EnergyStored"));
    }

    private static IElectricItem installBattery(TrackingCharger charger, int slot, long charge, boolean rechargeable) {
        ItemStack stack = new ItemStack(new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack itemStack, NBTTagCompound nbt) {
                return new ElectricItem(itemStack, 80_000L, GTValues.LV, rechargeable, true);
            }
        });
        ElectricItem battery = (ElectricItem) stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        battery.setCharge(charge);
        charger.getImportItems().setStackInSlot(slot, stack);
        return battery;
    }

    private static ItemStack feStack(IEnergyStorage storage) {
        return new ItemStack(new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(Capability<?> capability, EnumFacing side) {
                        return capability == CapabilityEnergy.ENERGY;
                    }

                    @Override
                    @SuppressWarnings("unchecked")
                    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
                        return hasCapability(capability, side) ? (T) storage : null;
                    }
                };
            }
        });
    }

    private static final class TrackingCharger extends MetaTileEntityCharger
            implements EnergyContainerHandler.IEnergyChangeListener {

        private final World world;
        private int dirtyCalls;
        private int energyChanges;

        private TrackingCharger(World world) {
            super(new ResourceLocation("gregtech", "test_battery_charger"), GTValues.LV, 2);
            this.world = world;
        }

        private EnergyContainerBatteryCharger container() {
            return (EnergyContainerBatteryCharger) energyContainer;
        }

        @Override
        public World getWorld() {
            return world;
        }

        @Override
        public void markDirty() {
            dirtyCalls++;
        }

        @Override
        public void onEnergyChanged(IEnergyContainer container, boolean isInitialChange) {
            if (!isInitialChange) energyChanges++;
        }
    }
}
