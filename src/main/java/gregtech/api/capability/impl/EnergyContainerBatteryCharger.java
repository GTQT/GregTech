package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.FeCompat;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.GTUtility;
import gregtech.common.ConfigHolder;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandlerModifiable;

import java.util.ArrayList;
import java.util.List;

public class EnergyContainerBatteryCharger extends EnergyContainerHandler {

    public static final long AMPS_PER_BATTERY = 4L;

    private final int tier;

    public EnergyContainerBatteryCharger(MetaTileEntity metaTileEntity, int tier, int inventorySize) {
        super(metaTileEntity, GTValues.V[tier] * 128L, GTValues.V[tier], inventorySize * AMPS_PER_BATTERY, 0L, 0L);
        this.tier = tier;
    }

    @Override
    public long acceptEnergyFromNetwork(EnumFacing side, long voltage, long amperage) {
        if (amperage <= 0 || voltage <= 0)
            return 0;

        List<Object> batteries = getNonFullBatteries();
        long maxAmps = batteries.size() * AMPS_PER_BATTERY - amps;
        long usedAmps = Math.min(maxAmps, amperage);
        if (maxAmps <= 0)
            return 0;

        if (side == null || inputsEnergy(side)) {
            if (voltage > getInputVoltage()) {
                metaTileEntity.doExplosion(GTUtility.getExplosionPower(voltage));
                return usedAmps;
            }

            // Prioritizes as many packets as available from the buffer
            long internalAmps = Math.min(maxAmps, Math.max(0, getInternalStorage() / voltage));

            usedAmps = Math.min(usedAmps, maxAmps - internalAmps);
            amps += usedAmps;
            energyInputPerSec = EnergyContainerMath.saturatingAdd(
                    energyInputPerSec, EnergyContainerMath.saturatingMultiply(usedAmps, voltage));

            long energy = EnergyContainerMath.saturatingMultiply(
                    EnergyContainerMath.saturatingAdd(usedAmps, internalAmps), voltage);
            long distributed = energy / batteries.size();

            for (Object item : batteries) {
                if (item instanceof IElectricItem) {
                    IElectricItem electricItem = (IElectricItem) item;
                    energy -= electricItem.charge(
                            Math.min(distributed, GTValues.V[electricItem.getTier()] * AMPS_PER_BATTERY), getTier(),
                            true, false);
                } else if (item instanceof IEnergyStorage) {
                    IEnergyStorage energyStorage = (IEnergyStorage) item;
                    energy -= FeCompat.insertEu(energyStorage,
                            Math.min(distributed, GTValues.V[getTier()] * AMPS_PER_BATTERY));
                }
            }

            // Remove energy used and then transfer overflow energy into the internal buffer
            setEnergyStored(getInternalStorage() - EnergyContainerMath.saturatingMultiply(internalAmps, voltage) + energy);
            return usedAmps;
        }
        return 0;
    }

    @Override
    public void update() {
        amps = 0;
        if (metaTileEntity.getWorld().isRemote) {
            return;
        }
        if (metaTileEntity.getOffsetTimer() % 20 == 0) {
            lastEnergyInputPerSec = energyInputPerSec;
            energyInputPerSec = 0;
        }
    }

    private long getInternalStorage() {
        return energyStored;
    }

    private List<Object> getNonFullBatteries() {
        IItemHandlerModifiable inventory = getInventory();
        List<Object> batteries = new ArrayList<>();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack batteryStack = inventory.getStackInSlot(i);
            IElectricItem electricItem = getBatteryContainer(batteryStack);
            if (electricItem != null) {
                if (electricItem.chargeable() && electricItem.getCharge() < electricItem.getMaxCharge()) {
                    batteries.add(electricItem);
                }
            } else if (ConfigHolder.compat.energy.nativeEUToFE) {
                IEnergyStorage energyStorage = batteryStack.getCapability(CapabilityEnergy.ENERGY, null);
                if (energyStorage != null && energyStorage.canReceive()) {
                    if (energyStorage.getEnergyStored() < energyStorage.getMaxEnergyStored()) {
                        batteries.add(energyStorage);
                    }
                }
            }
        }
        return batteries;
    }

    @Override
    public long getEnergyCapacity() {
        long energyCapacity = 0L;
        IItemHandlerModifiable inventory = getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack batteryStack = inventory.getStackInSlot(i);
            IElectricItem electricItem = getBatteryContainer(batteryStack);
            if (electricItem != null) {
                energyCapacity = EnergyContainerMath.saturatingAdd(energyCapacity, electricItem.getMaxCharge());
            } else if (ConfigHolder.compat.energy.nativeEUToFE) {
                IEnergyStorage energyStorage = batteryStack.getCapability(CapabilityEnergy.ENERGY, null);
                if (energyStorage != null) {
                    energyCapacity = EnergyContainerMath.saturatingAdd(energyCapacity,
                            FeCompat.toEu(energyStorage.getMaxEnergyStored(), FeCompat.ratio(false)));
                }
            }
        }
        return energyCapacity;
    }

    @Override
    public long getEnergyStored() {
        long energyStored = 0L;
        IItemHandlerModifiable inventory = getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack batteryStack = inventory.getStackInSlot(i);
            IElectricItem electricItem = getBatteryContainer(batteryStack);
            if (electricItem != null) {
                energyStored = EnergyContainerMath.saturatingAdd(energyStored, electricItem.getCharge());
            } else if (ConfigHolder.compat.energy.nativeEUToFE) {
                IEnergyStorage energyStorage = batteryStack.getCapability(CapabilityEnergy.ENERGY, null);
                if (energyStorage != null) {
                    energyStored = EnergyContainerMath.saturatingAdd(energyStored,
                            FeCompat.toEu(energyStorage.getEnergyStored(), FeCompat.ratio(false)));
                }
            }
        }
        return energyStored;
    }

    @Override
    public long getEnergyCanBeInserted() {
        long insertable = 0L;
        IItemHandlerModifiable inventory = getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack batteryStack = inventory.getStackInSlot(i);
            IElectricItem electricItem = getBatteryContainer(batteryStack);
            if (electricItem != null) {
                if (electricItem.chargeable()) {
                    long space = EnergyContainerMath.availableSpace(electricItem.getCharge(), electricItem.getMaxCharge());
                    insertable = EnergyContainerMath.saturatingAdd(insertable, space);
                }
            } else if (ConfigHolder.compat.energy.nativeEUToFE) {
                IEnergyStorage energyStorage = batteryStack.getCapability(CapabilityEnergy.ENERGY, null);
                if (energyStorage != null && energyStorage.canReceive()) {
                    long spaceFe = (long) energyStorage.getMaxEnergyStored() - energyStorage.getEnergyStored();
                    insertable = EnergyContainerMath.saturatingAdd(insertable,
                            FeCompat.toEu(Math.max(0L, spaceFe), FeCompat.ratio(false)));
                }
            }
        }
        return insertable;
    }

    @Override
    public long changeEnergy(long energyToAdd) {
        if (energyToAdd <= 0L) {
            return 0L;
        }

        IItemHandlerModifiable inventory = getInventory();
        long remaining = energyToAdd;
        for (int i = 0; i < inventory.getSlots() && remaining > 0L; i++) {
            ItemStack batteryStack = inventory.getStackInSlot(i);
            if (batteryStack.isEmpty()) {
                continue;
            }

            IElectricItem electricItem = getBatteryContainer(batteryStack);
            if (electricItem != null) {
                if (electricItem.chargeable()) {
                    remaining -= electricItem.charge(remaining, getTier(), true, false);
                }
            } else if (ConfigHolder.compat.energy.nativeEUToFE) {
                IEnergyStorage energyStorage = batteryStack.getCapability(CapabilityEnergy.ENERGY, null);
                if (energyStorage != null && energyStorage.canReceive()) {
                    remaining -= FeCompat.insertEu(energyStorage, remaining);
                }
            }
        }

        long totalTransferred = energyToAdd - remaining;
        if (totalTransferred > 0L) {
            energyInputPerSec += totalTransferred;
            World world = metaTileEntity.getWorld();
            if (world != null && !world.isRemote) {
                metaTileEntity.markDirty();
                notifyEnergyListener(false);
            }
        }
        return totalTransferred;
    }

    @Override
    public void setEnergyStored(long energyStored) {
        this.energyStored = energyStored;
        World world = metaTileEntity.getWorld();
        if (world != null && !world.isRemote) {
            metaTileEntity.markDirty();
            notifyEnergyListener(false);
        }
    }

    public IElectricItem getBatteryContainer(ItemStack itemStack) {
        IElectricItem electricItem = itemStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (electricItem != null && getTier() >= electricItem.getTier())
            return electricItem;
        return null;
    }

    public void notifyEnergyListener(boolean isInitialChange) {
        if (metaTileEntity instanceof IEnergyChangeListener) {
            ((IEnergyChangeListener) metaTileEntity).onEnergyChanged(this, isInitialChange);
        }
    }

    protected IItemHandlerModifiable getInventory() {
        return metaTileEntity.getImportItems();
    }

    protected int getTier() {
        return tier;
    }
}
