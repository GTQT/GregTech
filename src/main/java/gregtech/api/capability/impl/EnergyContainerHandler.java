package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.FeCompat;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.items.metaitem.stats.IUpgradeKit;
import gregtech.api.items.metaitem.stats.UpgradeKitType;
import gregtech.api.metatileentity.IUpgradeSlots;
import gregtech.api.metatileentity.MTETrait;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.GTUtility;
import gregtech.common.ConfigHolder;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;

import java.util.function.Predicate;

public class EnergyContainerHandler extends MTETrait implements IEnergyContainer {

    protected final long maxCapacity;
    protected long energyStored;

    private final long maxInputVoltage;
    private final long maxInputAmperage;

    private final long maxOutputVoltage;
    private final long maxOutputAmperage;

    protected long lastEnergyInputPerSec = 0;
    protected long lastEnergyOutputPerSec = 0;
    protected long energyInputPerSec = 0;
    protected long energyOutputPerSec = 0;

    private Predicate<EnumFacing> sideInputCondition;
    private Predicate<EnumFacing> sideOutputCondition;

    protected long amps = 0;

    private boolean gridDisconnected = false;
    private int[] fuseBaseline;
    private boolean gridUpdatePending = false;

    public EnergyContainerHandler(MetaTileEntity tileEntity, long maxCapacity, long maxInputVoltage,
                                  long maxInputAmperage, long maxOutputVoltage, long maxOutputAmperage) {
        super(tileEntity);
        this.maxCapacity = maxCapacity;
        this.maxInputVoltage = maxInputVoltage;
        this.maxInputAmperage = maxInputAmperage;
        this.maxOutputVoltage = maxOutputVoltage;
        this.maxOutputAmperage = maxOutputAmperage;
    }

    public void setSideInputCondition(Predicate<EnumFacing> sideInputCondition) {
        this.sideInputCondition = sideInputCondition;
    }

    public void setSideOutputCondition(Predicate<EnumFacing> sideOutputCondition) {
        this.sideOutputCondition = sideOutputCondition;
    }

    public static EnergyContainerHandler emitterContainer(MetaTileEntity tileEntity, long maxCapacity,
                                                          long maxOutputVoltage, long maxOutputAmperage) {
        return new EnergyContainerHandler(tileEntity, maxCapacity, 0L, 0L, maxOutputVoltage, maxOutputAmperage);
    }

    public static EnergyContainerHandler receiverContainer(MetaTileEntity tileEntity, long maxCapacity,
                                                           long maxInputVoltage, long maxInputAmperage) {
        return new EnergyContainerHandler(tileEntity, maxCapacity, maxInputVoltage, maxInputAmperage, 0L, 0L);
    }

    @Override
    public long getInputPerSec() {
        return lastEnergyInputPerSec;
    }

    @Override
    public long getOutputPerSec() {
        return lastEnergyOutputPerSec;
    }

    @NotNull
    @Override
    public String getName() {
        return GregtechDataCodes.ENERGY_CONTAINER_TRAIT;
    }

    @Override
    public <T> T getCapability(Capability<T> capability) {
        if (capability == GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER) {
            return GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER.cast(this);
        }
        return null;
    }

    @NotNull
    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound compound = new NBTTagCompound();
        compound.setLong("EnergyStored", energyStored);
        compound.setBoolean("GridDisconnected", gridDisconnected);
        if (fuseBaseline != null) {
            compound.setIntArray("FuseBaseline", fuseBaseline);
        }
        return compound;
    }

    long clampDeserializedEnergy(long stored) {
        return EnergyContainerMath.clampStored(stored, maxCapacity);
    }

    @Override
    public void deserializeNBT(@NotNull NBTTagCompound compound) {
        this.energyStored = clampDeserializedEnergy(compound.getLong("EnergyStored"));
        this.gridDisconnected = compound.getBoolean("GridDisconnected");
        this.fuseBaseline = compound.hasKey("FuseBaseline") ? compound.getIntArray("FuseBaseline") : null;
        notifyEnergyListener(true);
    }

    @Override
    public long getEnergyStored() {
        return this.energyStored;
    }

    public void setEnergyStored(long energyStored) {
        if (energyStored > this.energyStored) {
            energyInputPerSec = EnergyContainerMath.saturatingAdd(energyInputPerSec, energyStored - this.energyStored);
        } else {
            energyOutputPerSec = EnergyContainerMath.saturatingAdd(energyOutputPerSec, this.energyStored - energyStored);
        }
        this.energyStored = energyStored;
        if (metaTileEntity.getWorld() != null && !metaTileEntity.getWorld().isRemote) {
            metaTileEntity.markDirty();
            notifyEnergyListener(false);
        }
    }

    protected void notifyEnergyListener(boolean isInitialChange) {
        if (metaTileEntity instanceof IEnergyChangeListener) {
            ((IEnergyChangeListener) metaTileEntity).onEnergyChanged(this, isInitialChange);
        }
    }

    public boolean dischargeOrRechargeEnergyContainers(ItemStack stack) {
        IElectricItem electricItem = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (electricItem != null) {
            return handleElectricItem(electricItem);
        } else if (ConfigHolder.compat.energy.nativeEUToFE) {
            IEnergyStorage energyStorage = stack.getCapability(CapabilityEnergy.ENERGY, null);
            if (energyStorage != null) {
                return handleForgeEnergyItem(energyStorage);
            }
        }
        return false;
    }

    private boolean handleElectricItem(IElectricItem electricItem) {
        int machineTier = GTUtility.getTierByVoltage(Math.max(getInputVoltage(), getOutputVoltage()));
        int chargeTier = Math.min(machineTier, electricItem.getTier());
        double chargePercent = EnergyContainerMath.chargeFraction(getEnergyStored(), getEnergyCapacity());

        // Check if the item is a battery (or similar), and if we can receive some amount of energy
        if (electricItem.canProvideChargeExternally() && getEnergyCanBeInserted() > 0) {

            // Drain from the battery if we are below 1/3rd energy capacity, and if the tier matches
            if (chargePercent <= 0.33 && chargeTier == machineTier) {
                long dischargedBy = electricItem.discharge(getEnergyCanBeInserted(), machineTier, false, true, false);
                addEnergy(dischargedBy);
                return dischargedBy > 0L;
            }
        }

        // Else, check if we have above 2/3rds charge
        if (chargePercent > 0.66) {
            long chargedBy = electricItem.charge(getEnergyStored(), chargeTier, false, false);
            removeEnergy(chargedBy);
            return chargedBy > 0;
        }
        return false;
    }

    private boolean handleForgeEnergyItem(IEnergyStorage energyStorage) {
        int machineTier = GTUtility.getTierByVoltage(Math.max(getInputVoltage(), getOutputVoltage()));
        double chargePercent = EnergyContainerMath.chargeFraction(getEnergyStored(), getEnergyCapacity());

        if (chargePercent > 0.66) { // 2/3rds full
            long maxToTransfer = EnergyContainerMath.computeFeInsertCap(
                    getEnergyStored(), getEnergyCapacity(), GTValues.V[machineTier]);
            long chargedBy = FeCompat.insertEu(energyStorage, maxToTransfer);
            removeEnergy(chargedBy);
            return chargedBy > 0;
        }
        return false;
    }

    void handleGridStateOnUpdate() {
        if (gridUpdatePending) {
            gridUpdatePending = false;
            notifyGridNeighbors();
        }
        if (gridDisconnected && hasNewFuse()) {
            gridDisconnected = false;
            fuseBaseline = null;
            notifyGridNeighbors();
        }
    }

    @Override
    public void update() {
        amps = 0;
        if (getMetaTileEntity().getWorld().isRemote)
            return;
        handleGridStateOnUpdate();
        if (metaTileEntity.getOffsetTimer() % 20 == 0) {
            lastEnergyOutputPerSec = energyOutputPerSec;
            lastEnergyInputPerSec = energyInputPerSec;
            energyOutputPerSec = 0;
            energyInputPerSec = 0;
        }
        if (getEnergyStored() >= getOutputVoltage() && getOutputVoltage() > 0 && getOutputAmperage() > 0) {
            long outputVoltage = getOutputVoltage();
            long outputAmperes = Math.min(getEnergyStored() / outputVoltage, getOutputAmperage());
            if (outputAmperes == 0) return;
            long amperesUsed = 0;
            for (EnumFacing side : EnumFacing.VALUES) {
                if (!outputsEnergy(side)) continue;
                TileEntity tileEntity = metaTileEntity.getNeighbor(side);
                EnumFacing oppositeSide = side.getOpposite();
                if (tileEntity != null &&
                        tileEntity.hasCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, oppositeSide)) {
                    IEnergyContainer energyContainer = tileEntity
                            .getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, oppositeSide);
                    if (energyContainer == null || !energyContainer.inputsEnergy(oppositeSide)) continue;
                    amperesUsed = EnergyContainerMath.saturatingAdd(amperesUsed,
                            energyContainer.acceptEnergyFromNetwork(oppositeSide, outputVoltage,
                                    outputAmperes - amperesUsed));
                    if (amperesUsed >= outputAmperes) break;
                }
            }
            if (amperesUsed > 0) {
                long drained = EnergyContainerMath.saturatingMultiply(Math.min(amperesUsed, outputAmperes), outputVoltage);
                setEnergyStored(Math.max(0L, getEnergyStored() - drained));
            }
        }
    }

    @Override
    public long acceptEnergyFromNetwork(EnumFacing side, long voltage, long amperage) {
        if (gridDisconnected || amperage <= 0L) return 0;
        if (amps >= getInputAmperage()) return 0;
        long canAccept = EnergyContainerMath.availableSpace(getEnergyStored(), getEnergyCapacity());
        if (voltage > 0L && (side == null || inputsEnergy(side))) {
            if (voltage > getMaxSafeInputVoltage()) {
                return onOverVoltage(voltage, amperage);
            }
            long amperesAccepted = EnergyContainerMath.computeAcceptedAmps(
                    canAccept, voltage, amperage, getInputAmperage() - amps);
            if (amperesAccepted > 0) {
                long added = EnergyContainerMath.saturatingMultiply(voltage, amperesAccepted);
                setEnergyStored(EnergyContainerMath.saturatingAdd(getEnergyStored(), added));
                amps = EnergyContainerMath.saturatingAdd(amps, amperesAccepted);
                return amperesAccepted;
            }
        }
        return 0;
    }

    /**
     * 该容器硬件上允许接收的最高电压：超过它的网络包会引发爆炸。
     *
     * <p>
     * 默认与 {@link #getInputVoltage()} 相同。可调能源仓会覆写它，让可调电压只作为对外的声明/节流，
     * 而不改变仓室本身按等级具备的耐压能力。
     */
    protected long getMaxSafeInputVoltage() {
        return getInputVoltage();
    }

    /**
     * 输入电压超过硬件耐压时的处理：原本直接爆炸。
     *
     * <p>
     * 现在先看机器升级槽里的保险丝（{@link IUpgradeSlots} + {@link UpgradeKitType#FUSE}）：
     * 有就熔断一枚、断开电网输入并提示玩家；没有保险丝就照旧爆炸并"吞掉"这一包能量。
     * 断开后不再接收任何电能，直到重新装入一枚保险丝（见 {@link #update()}）。
     *
     * @param voltage  超过耐压的输入电压
     * @param amperage 网络本次想要输入的电流
     * @return 本次接受的电流量
     */
    protected long onOverVoltage(long voltage, long amperage) {
        if (!tryBlowFuse()) {
            return explodeForOverVoltage(voltage, amperage);
        }
        return 0L;
    }

    private boolean tryBlowFuse() {
        if (!(metaTileEntity instanceof IUpgradeSlots slots) ||
                !slots.consumeUpgradeKit(UpgradeKitType.FUSE)) {
            return false;
        }
        gridDisconnected = true;
        fuseBaseline = captureFuseCounts();
        gridUpdatePending = true;
        metaTileEntity.noticePlayer("[电压过载]位于" + metaTileEntity.getPos() + "的" +
                metaTileEntity.getStackForm().getDisplayName() + "输入过压，保险丝熔断并断开电网连接");
        return true;
    }

    private void notifyGridNeighbors() {
        metaTileEntity.getWorld().notifyNeighborsOfStateChange(metaTileEntity.getPos(),
                metaTileEntity.getWorld().getBlockState(metaTileEntity.getPos()).getBlock(), true);
    }

    private int[] captureFuseCounts() {
        if (!(metaTileEntity instanceof IUpgradeSlots slots)) {
            return null;
        }
        IItemHandlerModifiable inventory = slots.getUpgradeInventory();
        int[] counts = new int[inventory.getSlots()];
        for (int slot = 0; slot < counts.length; slot++) {
            counts[slot] = countFuses(inventory.getStackInSlot(slot));
        }
        return counts;
    }

    private boolean hasNewFuse() {
        if (!(metaTileEntity instanceof IUpgradeSlots slots)) {
            return false;
        }
        IItemHandlerModifiable inventory = slots.getUpgradeInventory();
        if (fuseBaseline == null) {
            fuseBaseline = captureFuseCounts();
            return false;
        }
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            int baseline = slot < fuseBaseline.length ? fuseBaseline[slot] : 0;
            if (countFuses(inventory.getStackInSlot(slot)) > baseline) {
                return true;
            }
        }
        return false;
    }

    private static int countFuses(ItemStack stack) {
        return IUpgradeKit.getTypeOf(stack) == UpgradeKitType.FUSE ? stack.getCount() : 0;
    }

    private long explodeForOverVoltage(long voltage, long amperage) {
        metaTileEntity.doExplosion(GTUtility.getExplosionPower(voltage));
        return Math.min(amperage, getInputAmperage() - amps);
    }

    @Override
    public long getEnergyCapacity() {
        return this.maxCapacity;
    }

    @Override
    public boolean inputsEnergy(EnumFacing side) {
        return !gridDisconnected && !outputsEnergy(side) && getInputVoltage() > 0 &&
                (sideInputCondition == null || sideInputCondition.test(side));
    }

    @Override
    public boolean outputsEnergy(EnumFacing side) {
        return getOutputVoltage() > 0 && (sideOutputCondition == null || sideOutputCondition.test(side));
    }

    @Override
    public long changeEnergy(long energyToAdd) {
        long oldEnergyStored = getEnergyStored();
        long newEnergyStored = EnergyContainerMath.computeHeatAfterChange(oldEnergyStored, energyToAdd, maxCapacity);
        if (newEnergyStored == oldEnergyStored) return 0L;
        setEnergyStored(newEnergyStored);
        return newEnergyStored - oldEnergyStored;
    }

    @Override
    public long getOutputVoltage() {
        return this.maxOutputVoltage;
    }

    @Override
    public long getOutputAmperage() {
        return this.maxOutputAmperage;
    }

    @Override
    public long getInputAmperage() {
        return this.maxInputAmperage;
    }

    @Override
    public long getInputVoltage() {
        return this.maxInputVoltage;
    }

    public interface IEnergyChangeListener {

        void onEnergyChanged(IEnergyContainer container, boolean isInitialChange);
    }

    @Override
    public String toString() {
        return "EnergyContainerHandler{" +
                "maxCapacity=" + maxCapacity +
                ", energyStored=" + energyStored +
                ", maxInputVoltage=" + maxInputVoltage +
                ", maxInputAmperage=" + maxInputAmperage +
                ", maxOutputVoltage=" + maxOutputVoltage +
                ", maxOutputAmperage=" + maxOutputAmperage +
                ", amps=" + amps +
                '}';
    }
}
