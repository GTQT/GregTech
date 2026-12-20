package gregtech.api.capability.impl;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.metatileentity.MTETrait;
import gregtech.api.metatileentity.MetaTileEntity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

public class HeatContainerHandler extends MTETrait implements IHeatable, IThermalEndpoint {

    /** 环境温度（K）。任何温度都不会低于它。 */
    public static final int AMBIENT_TEMPERATURE = EnergyContainerMath.DEFAULT_AMBIENT_TEMPERATURE;

    protected long maxHeatCapacity;
    protected int maxTemperature;
    protected long heatStored;

    private long maxInputHeatFlow;
    private long maxOutputHeatFlow;

    private Predicate<EnumFacing> sideInputCondition;
    private Predicate<EnumFacing> sideOutputCondition;

    protected long lastHeatInputPerSec = 0;
    protected long lastHeatOutputPerSec = 0;
    protected long heatInputPerSec = 0;
    protected long heatOutputPerSec = 0;

    private int currentTemperature = AMBIENT_TEMPERATURE;
    private RecipeFailureCode lastThermalFailure = RecipeFailureCode.NONE;
    private int lastOverheatAttemptTemperature;
    private int lastTransferOverheatLimit;
    private final OverheatWarning overheatWarning = new OverheatWarning();
    private long lastFlowResetTick = Long.MIN_VALUE;

    protected long inputHeatFlowThisTick = 0;
    protected long outputHeatFlowThisTick = 0;

    public HeatContainerHandler(MetaTileEntity tileEntity, long maxHeatCapacity, int maxTemperature,
                                long maxInputHeatFlow, long maxOutputHeatFlow) {
        super(tileEntity);
        this.maxHeatCapacity = Math.max(0L, maxHeatCapacity);
        this.maxTemperature = EnergyContainerMath.ambientTemperature(maxTemperature);
        this.maxInputHeatFlow = maxInputHeatFlow;
        this.maxOutputHeatFlow = maxOutputHeatFlow;
    }

    public static HeatContainerHandler emitterContainer(MetaTileEntity tileEntity, long maxHeatCapacity,
                                                        int maxTemperature, long maxOutputHeatFlow) {
        return new HeatContainerHandler(tileEntity, maxHeatCapacity, maxTemperature, 0L, maxOutputHeatFlow);
    }

    public static HeatContainerHandler receiverContainer(MetaTileEntity tileEntity, long maxHeatCapacity,
                                                         int maxTemperature, long maxInputHeatFlow) {
        return new HeatContainerHandler(tileEntity, maxHeatCapacity, maxTemperature, maxInputHeatFlow, 0L);
    }

    public long getMaxInputHeatFlow() {
        return maxInputHeatFlow;
    }

    public long getMaxOutputHeatFlow() {
        return maxOutputHeatFlow;
    }

    public void setSideInputCondition(Predicate<EnumFacing> sideInputCondition) {
        this.sideInputCondition = sideInputCondition;
    }

    public void setSideOutputCondition(Predicate<EnumFacing> sideOutputCondition) {
        this.sideOutputCondition = sideOutputCondition;
    }

    @Override
    public long getInputPerSec() {
        return lastHeatInputPerSec;
    }

    @Override
    public long getOutputPerSec() {
        return lastHeatOutputPerSec;
    }

    @NotNull
    @Override
    public String getName() {
        return "HeatContainerHandler";
    }

    @Override
    public <T> T getCapability(Capability<T> capability) {
        if (capability == GregtechCapabilities.CAPABILITY_HEAT_CONTAINER) {
            return GregtechCapabilities.CAPABILITY_HEAT_CONTAINER.cast(this);
        }
        return null;
    }

    @NotNull
    @Override
    public NBTTagCompound serializeNBT() {
        NBTTagCompound compound = new NBTTagCompound();
        compound.setLong("HeatStored", heatStored);
        compound.setInteger("Temperature", currentTemperature);
        compound.setInteger("MaxTemperature", maxTemperature);
        compound.setLong("MaxHeatCapacity", maxHeatCapacity);
        return compound;
    }

    @Override
    public void deserializeNBT(@NotNull NBTTagCompound compound) {
        this.maxHeatCapacity = Math.max(0L, compound.getLong("MaxHeatCapacity"));
        this.heatStored = EnergyContainerMath.clampStored(compound.getLong("HeatStored"), maxHeatCapacity);
        this.maxTemperature = EnergyContainerMath.ambientTemperature(compound.getInteger("MaxTemperature"));
        this.currentTemperature = isEmptyReceiver() ? AMBIENT_TEMPERATURE :
                Math.min(maxTemperature, Math.max(AMBIENT_TEMPERATURE, compound.getInteger("Temperature")));
    }

    @Override
    public long getHeatStored() {
        return this.heatStored;
    }

    @Override
    public long getUsableHeat(int requiredTemperature) {
        return getTemperature() >= requiredTemperature ? getHeatStored() : 0L;
    }

    @Override
    public long tryConsumeHeat(long amount, int requiredTemperature, boolean simulate) {
        if (amount <= 0 || getUsableHeat(requiredTemperature) < amount) return 0L;
        if (!simulate) setHeatStored(getHeatStored() - amount);
        return amount;
    }

    @NotNull
    @Override
    public RecipeFailureCode getLastThermalFailure() {
        return lastThermalFailure;
    }

    @Override
    public int getLastTransferOverheatLimit() {
        return lastTransferOverheatLimit;
    }

    @Override
    public @NotNull OverheatWarning getOverheatWarning() {
        return overheatWarning;
    }

    private boolean isEmptyReceiver() {
        return heatStored == 0 && maxInputHeatFlow > 0 && maxOutputHeatFlow == 0;
    }

    public void setHeatStored(long heatStored) {
        long oldHeatStored = this.heatStored;
        this.heatStored = EnergyContainerMath.clampStored(heatStored, maxHeatCapacity);
        if (isEmptyReceiver()) setTemperature(AMBIENT_TEMPERATURE);

        if (this.heatStored > oldHeatStored) {
            heatInputPerSec += this.heatStored - oldHeatStored;
        } else {
            heatOutputPerSec += oldHeatStored - this.heatStored;
        }
    }

    private void resetTickFlows(@Nullable World world) {
        long now = world == null ? Long.MIN_VALUE : world.getTotalWorldTime();
        if (world != null && lastFlowResetTick == now) return;
        lastFlowResetTick = now;
        inputHeatFlowThisTick = 0;
        outputHeatFlowThisTick = 0;
    }

    @Override
    public void update() {
        World world = metaTileEntity == null ? null : metaTileEntity.getWorld();
        resetTickFlows(world);
        if (world == null || world.isRemote) return;

        if (metaTileEntity.getOffsetTimer() % 20 == 0) {
            lastHeatInputPerSec = heatInputPerSec;
            lastHeatOutputPerSec = heatOutputPerSec;
            heatInputPerSec = 0;
            heatOutputPerSec = 0;
        }

        if (getHeatStored() > 0 && getMaxOutputHeatFlow() > 0) {
            // 预算同时受"存量"和"本 tick 剩余输出额度"限制
            long budget = Math.min(getHeatStored(),
                    EnergyContainerMath.availableSpace(outputHeatFlowThisTick, getMaxOutputHeatFlow()));

            for (EnumFacing side : EnumFacing.VALUES) {
                if (budget <= 0) break;
                if (!canOutputHeat(side)) continue;

                TileEntity tileEntity = metaTileEntity.getNeighbor(side);
                EnumFacing oppositeSide = side.getOpposite();
                if (tileEntity == null) continue;

                IHeatable heatable = tileEntity.getCapability(
                        GregtechCapabilities.CAPABILITY_HEAT_CONTAINER, oppositeSide);
                if (heatable == null || !heatable.canAcceptHeat()) continue;

                long offered = Math.min(budget, getMaxOutputHeatFlow());
                if (offered <= 0) break;

                int sourceTemperature = getTemperature();
                long accepted = heatable.transferHeat(offered, sourceTemperature);
                int limit = heatable.getLastTransferOverheatLimit();
                if (limit > 0 && sourceTemperature > limit) {
                    overheatWarning.record(sourceTemperature, limit, world.getTotalWorldTime(), true);
                }
                if (accepted <= 0) continue;

                budget -= accepted;
                outputHeatFlowThisTick += accepted;

                setHeatStored(getHeatStored() - accepted);
            }
        }
    }

    @Override
    public long transferHeat(long heatToTransfer, int sourceTemperature) {
        lastTransferOverheatLimit = 0;
        if (heatToTransfer <= 0) return 0L;
        World world = metaTileEntity == null ? null : metaTileEntity.getWorld();
        if (sourceTemperature > maxTemperature) {
            handleOverheat(sourceTemperature);
            lastTransferOverheatLimit = maxTemperature;
            overheatWarning.record(sourceTemperature, maxTemperature, world == null ? 0L : world.getTotalWorldTime(), false);
            return 0L;
        }
        if (!canAcceptHeat()) return 0L;

        if (world != null) resetTickFlows(world);
        long availableSpace = EnergyContainerMath.availableSpace(heatStored, maxHeatCapacity);
        long availableInput = EnergyContainerMath.availableSpace(inputHeatFlowThisTick, getMaxInputHeatFlow());

        long heatToAccept = Math.min(Math.min(heatToTransfer, availableSpace), availableInput);
        if (heatToAccept <= 0) return 0;

        long storedBefore = heatStored;
        int temperatureBefore = getTemperature();
        long newStored = EnergyContainerMath.saturatingAdd(storedBefore, heatToAccept);
        double mixed = (storedBefore * (double) temperatureBefore + heatToAccept * (double) sourceTemperature) /
                newStored;

        setHeatStored(newStored);
        inputHeatFlowThisTick += heatToAccept;
        setTemperature((int) Math.round(mixed));
        lastThermalFailure = RecipeFailureCode.NONE;

        return heatToAccept;
    }

    @Override
    public long getHeatCapacity() {
        return this.maxHeatCapacity;
    }

    @Override
    public boolean canAcceptHeat() {
        // 只能进不能出的容器（如热输出仓）不应该报告"可以接受热量"
        return maxInputHeatFlow > 0 && heatStored < maxHeatCapacity && currentTemperature <= maxTemperature;
    }

    public boolean canAcceptHeat(EnumFacing side) {
        return canAcceptHeat() && (sideInputCondition == null || sideInputCondition.test(side));
    }

    @Override
    public boolean canOutputHeat() {
        return getMaxOutputHeatFlow() > 0 && heatStored > 0;
    }

    public boolean canOutputHeat(EnumFacing side) {
        return canOutputHeat() && (sideOutputCondition == null || sideOutputCondition.test(side));
    }

    @Override
    public long changeHeat(long heatToAdd) {
        long oldHeatStored = getHeatStored();
        long newHeatStored = EnergyContainerMath.computeHeatAfterChange(oldHeatStored, heatToAdd, maxHeatCapacity);
        setHeatStored(newHeatStored);
        return newHeatStored - oldHeatStored;
    }

    @Override
    public int getTemperature() {
        return this.currentTemperature;
    }

    @Override
    public void setTemperature(int temperature) {
        if (temperature > maxTemperature) handleOverheat(temperature);
        int clamped = Math.min(maxTemperature, Math.max(AMBIENT_TEMPERATURE, temperature));
        if (currentTemperature == clamped) return;
        currentTemperature = clamped;
        World world = metaTileEntity == null ? null : metaTileEntity.getWorld();
        if (world != null && !world.isRemote) metaTileEntity.markDirty();
    }

    @Override
    public int getMaxTemperature() {
        return this.maxTemperature;
    }

    @Override
    public void setMaxTemperature(int maxTemperature) {
        this.maxTemperature = EnergyContainerMath.ambientTemperature(maxTemperature);
        setTemperature(currentTemperature);
    }

    protected void handleOverheat(int temperature) {
        lastThermalFailure = RecipeFailureCode.PIPE_TEMP_MISMATCH;
        lastOverheatAttemptTemperature = temperature;
    }

    public int getLastOverheatAttemptTemperature() {
        return lastOverheatAttemptTemperature;
    }

    public long getHeatCanBeInserted() {
        return EnergyContainerMath.availableSpace(heatStored, maxHeatCapacity);
    }

    public long getHeatCanBeExtracted() {
        return heatStored;
    }

    @Override
    public String toString() {
        return "HeatContainerHandler{" +
                "maxHeatCapacity=" + maxHeatCapacity +
                ", heatStored=" + heatStored +
                ", currentTemperature=" + currentTemperature +
                ", maxTemperature=" + maxTemperature +
                ", maxInputHeatFlow=" + maxInputHeatFlow +
                ", maxOutputHeatFlow=" + maxOutputHeatFlow +
                '}';
    }
}
