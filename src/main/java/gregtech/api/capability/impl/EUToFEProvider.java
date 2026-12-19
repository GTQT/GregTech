package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.FeCompat;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.util.GTUtility;
import gregtech.common.ConfigHolder;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;

import static gregtech.api.util.GTUtility.safeCastLongToInt;

public class EUToFEProvider extends CapabilityCompatProvider {

    private static final String FE_BUFFER_NBT_KEY = "gregtech:feBuffer";
    private static final Field CUSTOM_TILE_DATA_FIELD = findCustomTileDataField();

    @Nullable
    private final TileEntity tileEntity;

    /**
     * Internally used FE Buffer so that a very large packet of EU is not partially destroyed
     * on the conversion to FE. This is hidden from the player, but ensures that no energy
     * is ever lost on conversion, no matter the voltage tier or FE storage abilities.
     */
    private long feBuffer;

    public EUToFEProvider(@Nullable TileEntity tileEntity) {
        super(tileEntity);
        this.tileEntity = tileEntity;
    }

    private static Field findCustomTileDataField() {
        try {
            Field field = TileEntity.class.getDeclaredField("customTileData");
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException("Unable to locate TileEntity.customTileData", e);
        }
    }

    @Nullable
    private static NBTTagCompound getExistingTileData(TileEntity tileEntity) {
        try {
            return (NBTTagCompound) CUSTOM_TILE_DATA_FIELD.get(tileEntity);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Unable to read TileEntity.customTileData", e);
        }
    }

    private static void clearTileData(TileEntity tileEntity) {
        try {
            CUSTOM_TILE_DATA_FIELD.set(tileEntity, null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Unable to clear TileEntity.customTileData", e);
        }
    }

    private long readPersistedBuffer() {
        if (tileEntity == null) {
            return Math.max(0L, feBuffer);
        }
        NBTTagCompound tileData = getExistingTileData(tileEntity);
        return tileData == null ? 0L : Math.max(0L, tileData.getLong(FE_BUFFER_NBT_KEY));
    }

    private void writePersistedBuffer(long nextBuffer) {
        if (tileEntity == null) {
            return;
        }
        if (nextBuffer > 0L) {
            tileEntity.getTileData().setLong(FE_BUFFER_NBT_KEY, nextBuffer);
            return;
        }
        NBTTagCompound tileData = getExistingTileData(tileEntity);
        if (tileData != null) {
            tileData.removeTag(FE_BUFFER_NBT_KEY);
            if (tileData.isEmpty()) {
                clearTileData(tileEntity);
            }
        }
    }

    private void markBufferDirty() {
        if (tileEntity != null && tileEntity.hasWorld() && !tileEntity.getWorld().isRemote) {
            tileEntity.markDirty();
        }
    }

    @Override
    public boolean hasCapability(@NotNull Capability<?> capability, EnumFacing facing) {
        return tileEntity != null &&
                ConfigHolder.compat.energy.nativeEUToFE &&
                capability == GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER &&
                hasUpvalueCapability(CapabilityEnergy.ENERGY, facing);
    }

    @Override
    public <T> T getCapability(@NotNull Capability<T> capability, EnumFacing facing) {
        if (tileEntity == null || !ConfigHolder.compat.energy.nativeEUToFE ||
                capability != GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER)
            return null;

        IEnergyStorage energyStorage = getUpvalueCapability(CapabilityEnergy.ENERGY, facing);
        return energyStorage != null ?
                GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER.cast(new GTEnergyWrapper(energyStorage)) :
                null;
    }

    public class GTEnergyWrapper implements IEnergyContainer {

        private final IEnergyStorage energyStorage;

        public GTEnergyWrapper(IEnergyStorage energyStorage) {
            this.energyStorage = energyStorage;
        }

        @Override
        public long acceptEnergyFromNetwork(EnumFacing facing, long voltage, long amperage) {
            if (voltage <= 0L || amperage <= 0L) {
                return 0L;
            }
            int ratio = FeCompat.ratio(false);
            if (ratio <= 0 || voltage > Long.MAX_VALUE / ratio) {
                return 0L;
            }

            long previousBuffer = readPersistedBuffer();
            feBuffer = previousBuffer;
            long consumed = acceptEnergyFromNetworkInternal(voltage, amperage, ratio);
            if (feBuffer != previousBuffer) {
                writePersistedBuffer(feBuffer);
                markBufferDirty();
            }
            return consumed;
        }

        private long acceptEnergyFromNetworkInternal(long voltage, long amperage, int ratio) {
            int receive = 0;

            if (feBuffer > 0L) {
                int simulated = energyStorage.receiveEnergy(safeCastLongToInt(feBuffer), true);
                if (simulated <= 0) {
                    return 0L;
                }
                if (feBuffer > simulated) {
                    int delivered = energyStorage.receiveEnergy(simulated, false);
                    if (delivered > 0) {
                        feBuffer = Math.max(0L, feBuffer - delivered);
                    }
                    return 0L;
                }
                receive = (int) feBuffer;
                feBuffer = 0L;
            }

            long maxPacket = FeCompat.toFeLong(voltage, ratio);
            long maximalValue = GTUtility.multiplySaturated(maxPacket, amperage);

            int request = maximalValue > Integer.MAX_VALUE - receive ? Integer.MAX_VALUE :
                    (int) (maximalValue + receive);
            int consumable = energyStorage.receiveEnergy(request, true);
            if (consumable <= 0) {
                feBuffer = receive;
                return 0L;
            }

            int delivered = energyStorage.receiveEnergy(consumable, false);
            if (delivered <= 0) {
                feBuffer = receive;
                return 0L;
            }
            if (delivered <= receive) {
                feBuffer = receive - delivered;
                return 0L;
            }

            long newPower = (long) delivered - receive;
            if (newPower >= maximalValue) {
                return amperage;
            }

            long remainder = newPower % maxPacket;
            if (remainder == 0L) {
                return newPower / maxPacket;
            }

            long ampsToConsume = (newPower / maxPacket) + 1L;
            feBuffer = maxPacket - remainder;
            return Math.min(ampsToConsume, amperage);
        }

        @Override
        public long changeEnergy(long delta) {
            if (delta == 0L) return 0L;
            if (delta < 0L) {
                long toExtract = delta == Long.MIN_VALUE ? Long.MAX_VALUE : -delta;
                return -FeCompat.extractEu(energyStorage, toExtract);
            }
            return FeCompat.insertEu(energyStorage, delta);
        }

        @Override
        public long getEnergyCapacity() {
            int ratio = FeCompat.ratio(false);
            return ratio <= 0 ? 0L : FeCompat.toEu(energyStorage.getMaxEnergyStored(), ratio);
        }

        @Override
        public long getEnergyStored() {
            int ratio = FeCompat.ratio(false);
            return ratio <= 0 ? 0L : FeCompat.toEu(energyStorage.getEnergyStored(), ratio);
        }

        /**
         * Most RF/FE cables blindly try to insert energy without checking if there is space, since the receiving
         * IEnergyStorage should handle it.
         * This simulates that behavior in most places by allowing our "is there space" checks to pass and letting the
         * cable attempt to insert energy.
         * If the wrapped TE actually cannot accept any more energy, the energy transfer will return 0 before any
         * changes to our internal rf buffer.
         */
        @Override
        public long getEnergyCanBeInserted() {
            return Math.max(1, getEnergyCapacity() - getEnergyStored());
        }

        @Override
        public long getInputAmperage() {
            return getInputVoltage() == 0 ? 0 : 2;
        }

        @Override
        public long getInputVoltage() {
            int ratio = FeCompat.ratio(false);
            if (ratio <= 0) return 0;
            long maxInput = energyStorage.receiveEnergy(Integer.MAX_VALUE, true);

            if (maxInput <= 0) return 0;
            return GTValues.V[GTUtility.getTierByVoltage(FeCompat.toEu(maxInput, ratio))];
        }

        @Override
        public boolean inputsEnergy(EnumFacing facing) {
            return energyStorage.canReceive();
        }

        /**
         * Wrapped FE-consumers should not be able to output EU.
         */
        @Override
        public boolean outputsEnergy(EnumFacing facing) {
            return false;
        }

        /**
         * Hide this TileEntity EU-capability in TOP. Allows FE-machines to
         * "silently" accept EU without showing their charge in EU in TOP.
         * Let the machine display it in FE instead, however it chooses to.
         */
        @Override
        public boolean isOneProbeHidden() {
            return true;
        }
    }
}
