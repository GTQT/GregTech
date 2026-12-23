package gregtech.api.capability.impl;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.heat.IHeatPriorityProvider;
import gregtech.api.heat.IHeatRegulatorCover;
import gregtech.api.heat.IHeatRegulatorCover.ThermalStatus;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.heat.SensibleHeatLedger;
import gregtech.api.heat.ThermalPriority;
import gregtech.api.metatileentity.MTETrait;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.util.TaskScheduler;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.common.pipelike.heat.net.HeatNetHandler;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.function.Predicate;

public class HeatContainerHandler extends MTETrait implements IHeatable, IThermalEndpoint, IHeatPriorityProvider {

    private static final int THERMAL_VERSION = 2;
    private SensibleHeatLedger ledger;
    private double conductance;
    private double platformRate;
    private double inputFraction;
    private double outputFraction;
    private double receivedThisTick;
    private double sentThisTick;
    private IHeatRegulatorCover[] inputMeters;
    private double[] prepaidInput;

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

    public HeatContainerHandler enableSensibleHeat(double conductanceHuPerTickK) {
        return enableSensibleHeat(conductanceHuPerTickK, maxOutputHeatFlow);
    }

    public HeatContainerHandler enableSensibleHeat(double conductanceHuPerTickK, double platformRateHuPerTick) {
        if (!Double.isFinite(platformRateHuPerTick) || platformRateHuPerTick < 0 ||
                !Double.isFinite(conductanceHuPerTickK) || conductanceHuPerTickK < 0 ||
                (maxOutputHeatFlow > 0 && conductanceHuPerTickK == 0)) {
            throw new IllegalArgumentException("Invalid heat conductance");
        }
        if (ledger != null) throw new IllegalStateException("Heat ledger already initialized");
        conductance = conductanceHuPerTickK;
        platformRate = Math.min(maxOutputHeatFlow, platformRateHuPerTick);
        ledger = new SensibleHeatLedger(maxHeatCapacity, maxTemperature);
        ledger.restore(heatStored, 0);
        return this;
    }

    @Override
    @Nullable
    public SensibleHeatLedger getSensibleHeatLedger() {
        return ledger;
    }

    public double getPlatformRate() {
        return platformRate;
    }

    public double getConductance() {
        return conductance;
    }

    @Override
    public ThermalPriority getThermalPriority() {
        return metaTileEntity instanceof IHeatPriorityProvider provider ?
                provider.getThermalPriority() : ThermalPriority.PREHEAT_READY;
    }

    @Override
    public int getHeatWeight() {
        return metaTileEntity instanceof IHeatPriorityProvider provider ? provider.getHeatWeight() : 1;
    }

    @Override
    public double getHeatDemandHu() {
        return metaTileEntity instanceof IHeatPriorityProvider provider ?
                provider.getHeatDemandHu() : Double.POSITIVE_INFINITY;
    }

    @Nullable
    public IHeatRegulatorCover getRegulator(EnumFacing side) {
        return metaTileEntity.getCoverAtSide(side) instanceof IHeatRegulatorCover cover ? cover : null;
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
        compound.setLong("HeatStored", getHeatStored());
        compound.setInteger("Temperature", getTemperature());
        if (ledger != null) {
            compound.setInteger("ThermalModelVersion", THERMAL_VERSION);
            compound.setDouble("EnthalpyHu", ledger.storedHu());
            compound.setDouble("HeatCompensationHu", ledger.compensationHu());
        }
        compound.setInteger("MaxTemperature", maxTemperature);
        compound.setLong("MaxHeatCapacity", maxHeatCapacity);
        return compound;
    }

    @Override
    public void deserializeNBT(@NotNull NBTTagCompound compound) {
        if (ledger != null) {
            int version = compound.getInteger("ThermalModelVersion");
            if (version > THERMAL_VERSION || version == THERMAL_VERSION && !compound.hasKey("EnthalpyHu", 6)) {
                throw new IllegalStateException("Incompatible thermal model " + version);
            }
            if (version == THERMAL_VERSION) {
                ledger.restore(compound.getDouble("EnthalpyHu"), compound.getDouble("HeatCompensationHu"));
            } else {
                ledger.restore(EnergyContainerMath.clampStored(compound.getLong("HeatStored"), maxHeatCapacity), 0);
            }
            heatStored = (long) ledger.storedHu();
            return;
        }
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
        if (ledger != null) return (long) ledger.usableHeatHu(requiredTemperature);
        return getTemperature() >= requiredTemperature ? getHeatStored() : 0L;
    }

    @Override
    public long tryConsumeHeat(long amount, int requiredTemperature, boolean simulate) {
        if (ledger != null) return (long) tryConsumeHeatExact(amount, requiredTemperature, simulate);
        if (amount <= 0 || getUsableHeat(requiredTemperature) < amount) return 0L;
        if (!simulate) setHeatStored(getHeatStored() - amount);
        return amount;
    }

    @Override
    public double tryConsumeHeatExact(double amount, int requiredTemperature, boolean simulate) {
        if (ledger == null) return IThermalEndpoint.super.tryConsumeHeatExact(amount, requiredTemperature, simulate);
        if (!(amount > 0) || ledger.usableHeatHu(requiredTemperature) < amount) return 0;
        return simulate ? amount : -changeHeatExact(-amount);
    }

    public double changeHeatExact(double amount) {
        if (ledger == null) throw new IllegalStateException("Not a sensible heat container");
        double delta = ledger.change(amount);
        if (delta == 0) return 0;
        heatStored = (long) ledger.storedHu();
        if (delta > 0) {
            inputFraction += delta;
            heatInputPerSec += (long) inputFraction;
            inputFraction -= (long) inputFraction;
        } else {
            outputFraction -= delta;
            heatOutputPerSec += (long) outputFraction;
            outputFraction -= (long) outputFraction;
        }
        World world = metaTileEntity.getWorld();
        if (world != null && !world.isRemote && !TaskScheduler.isPreviewWorld(world.getClass())) {
            metaTileEntity.markDirty();
        }
        return delta;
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
        if (ledger != null) {
            long next = EnergyContainerMath.clampStored(heatStored, maxHeatCapacity);
            changeHeatExact(next - ledger.storedHu());
            ledger.restore(next, 0);
            this.heatStored = next;
            return;
        }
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
        receivedThisTick = 0;
        if (inputMeters != null) Arrays.fill(inputMeters, null);
        sentThisTick = 0;
        inputHeatFlowThisTick = 0;
        outputHeatFlowThisTick = 0;
    }

    @Override
    public void update() {
        World world = metaTileEntity == null ? null : metaTileEntity.getWorld();
        resetTickFlows(world);
        if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return;

        if (metaTileEntity.getOffsetTimer() % 20 == 0) {
            lastHeatInputPerSec = heatInputPerSec;
            lastHeatOutputPerSec = heatOutputPerSec;
            heatInputPerSec = 0;
            heatOutputPerSec = 0;
        }

        if (getMaxOutputHeatFlow() > 0 && (ledger != null || getHeatStored() > 0)) {
            HeatNet.enqueueSource(world, this);
        }
    }

    @Override
    public long transferHeat(long heatToTransfer, int sourceTemperature) {
        return receiveWholeHeat(heatToTransfer, sourceTemperature, null);
    }

    public long transferHeat(long heatToTransfer, int sourceTemperature, @NotNull EnumFacing side) {
        if (!isInputSide(side)) {
            lastTransferOverheatLimit = 0;
            return 0;
        }
        // Keep virtual two-argument transfers unless the front fallback would select the wrong meter.
        if (metaTileEntity != null) {
            EnumFacing front = metaTileEntity.getFrontFacing();
            if (side != front && (getRegulator(side) != null || getRegulator(front) != null)) {
                return receiveWholeHeat(heatToTransfer, sourceTemperature, side);
            }
        }
        return transferHeat(heatToTransfer, sourceTemperature);
    }

    private long receiveWholeHeat(long heatToTransfer, int sourceTemperature, @Nullable EnumFacing side) {
        lastTransferOverheatLimit = 0;
        if (heatToTransfer <= 0 || !isInputSide(side)) return 0L;
        if (ledger != null) {
            return (long) receiveAtSide(heatToTransfer, sourceTemperature, Integer.MAX_VALUE, side, false, true);
        }
        World world = metaTileEntity == null ? null : metaTileEntity.getWorld();
        long tick = world == null ? 0L : world.getTotalWorldTime();
        IHeatRegulatorCover cover = metaTileEntity == null ? null :
                getRegulator(side == null ? metaTileEntity.getFrontFacing() : side);
        if (cover != null && !cover.isPassAllowed()) return 0;
        if (sourceTemperature > maxTemperature) {
            rejectOverheat(sourceTemperature, tick);
            if (cover != null) cover.recordThermalFeedback(tick, ThermalStatus.SOURCE_OVERHEAT);
            return 0L;
        }
        if (cover != null && !cover.allowsHeatTarget(this, true, tick, false)) return 0;
        if (cover != null && sourceTemperature > cover.getMaxAllowedTargetTempK()) {
            cover.recordThermalFeedback(tick, ThermalStatus.TEMP_CEILING);
            return 0;
        }
        if (!acceptsInput(side)) return 0L;

        if (world != null) resetTickFlows(world);
        long availableSpace = EnergyContainerMath.availableSpace(heatStored, maxHeatCapacity);
        long availableInput = EnergyContainerMath.availableSpace(inputHeatFlowThisTick, getMaxInputHeatFlow());

        long heatToAccept = Math.min(Math.min(heatToTransfer, availableSpace), availableInput);
        if (heatToAccept <= 0) return 0;
        if (cover != null) {
            heatToAccept = HeatNetHandler.filter(cover, heatToAccept, sourceTemperature, tick, true);
            if (heatToAccept == 0) {
                cover.recordThermalFeedback(tick, ThermalStatus.FLUX_CAPPED);
                return 0;
            }
            cover.commitHeatOffer(heatToAccept, heatToAccept, sourceTemperature, tick);
        }

        long storedBefore = heatStored;
        int temperatureBefore = getTemperature();
        long newStored = EnergyContainerMath.saturatingAdd(storedBefore, heatToAccept);
        double mixed = (storedBefore * (double) temperatureBefore + heatToAccept * (double) sourceTemperature) /
                newStored;

        setHeatStored(newStored);
        inputHeatFlowThisTick += heatToAccept;
        setTemperature((int) Math.round(mixed));
        if (cover != null) cover.allowsHeatTarget(this, true, tick, false);
        lastThermalFailure = RecipeFailureCode.NONE;

        return heatToAccept;
    }

    public double inputBudget() {
        World world = metaTileEntity.getWorld();
        if (world != null) resetTickFlows(world);
        return Math.max(0, Math.min(ledger.remainingHu(), maxInputHeatFlow - receivedThisTick));
    }

    public double outputBudget() {
        if (ledger == null) {
            return Math.min(getHeatStored(),
                    EnergyContainerMath.availableSpace(outputHeatFlowThisTick, getMaxOutputHeatFlow()));
        }
        return Math.min(ledger.storedHu(), Math.max(0, maxOutputHeatFlow - sentThisTick));
    }

    public void debitOutput(double spent) {
        if (ledger == null) {
            long whole = (long) Math.rint(spent);
            if (whole <= 0 || Math.abs(spent - whole) > 1e-9 || whole > outputBudget()) {
                throw new IllegalStateException("Thermal source exceeded its reserved heat");
            }
            outputHeatFlowThisTick += whole;
            setHeatStored(getHeatStored() - whole);
            return;
        }
        if (!(spent >= 0) || spent > outputBudget() || changeHeatExact(-spent) != -spent) {
            throw new IllegalStateException("Thermal source exceeded its reserved heat");
        }
        sentThisTick += spent;
    }

    public double receiveHeat(double offered, double sourceK, int limitK, boolean simulate) {
        if (ledger == null) return 0;
        return receiveHeat(offered, sourceK, limitK, null, simulate);
    }

    public double receiveHeat(double offered, double sourceK, int limitK, @Nullable EnumFacing side, boolean simulate) {
        if (ledger != null) return receiveAtSide(offered, sourceK, limitK, side, simulate, false);

        // Front-only storage hatches override the old method and bill whole HU against their own ledger.
        EnumFacing front = metaTileEntity.getFrontFacing();
        if ((side != null && side != front) || !acceptsInput(side)) return 0;
        IHeatRegulatorCover cover = getRegulator(front);
        if (cover == null) return receiveHeat(offered, sourceK, limitK, simulate);
        if (!cover.isPassAllowed()) return 0;
        World world = metaTileEntity.getWorld();
        long tick = world == null ? 0 : world.getTotalWorldTime();
        int rating = getMaxTemperature();
        boolean overheated = rating > 0 && sourceK > rating;
        if (!overheated && !cover.allowsHeatTarget(this, true, tick, simulate)) return 0;
        if (simulate) return receiveHeat(offered, sourceK, limitK, true);
        double before = cover.getPassedHuThisTick(tick);
        double received = receiveHeat(offered, sourceK, limitK, false);
        if (received > 0) {
            cover.recordPassedHu(tick, before + received);
            if (!overheated) cover.allowsHeatTarget(this, true, tick, false);
        }
        if (overheated) cover.recordThermalFeedback(tick, ThermalStatus.SOURCE_OVERHEAT);
        return received;
    }

    public boolean isInputSide(@Nullable EnumFacing side) {
        return getMaxInputHeatFlow() > 0 &&
                (side == null || sideInputCondition == null || sideInputCondition.test(side));
    }

    private boolean acceptsInput(@Nullable EnumFacing side) {
        return side == null ? canAcceptHeat() : canAcceptHeat(side);
    }

    private double receiveAtSide(double offered, double sourceK, int limitK, @Nullable EnumFacing side,
                                 boolean simulate, boolean whole) {
        if (!Double.isFinite(sourceK) || !(offered > 0) || !isInputSide(side)) return 0;
        EnumFacing meterSide = side == null ? metaTileEntity.getFrontFacing() : side;
        IHeatRegulatorCover cover = getRegulator(meterSide);
        if (cover != null && !cover.isPassAllowed()) return 0;
        World world = metaTileEntity.getWorld();
        long tick = world == null ? 0 : world.getTotalWorldTime();
        int warningK = (int) Math.ceil(sourceK);
        if (sourceK > maxTemperature) {
            if (!simulate) {
                rejectOverheat(warningK, tick);
                if (cover != null) cover.recordThermalFeedback(tick, ThermalStatus.SOURCE_OVERHEAT);
            }
            return 0;
        }
        double minStepHu = whole ? 1.0 : 0.0;
        if (cover != null && !cover.allowsHeatTarget(this, true, tick, simulate, minStepHu)) return 0;
        if (cover != null) limitK = Math.min(limitK, cover.getMaxAllowedTargetTempK());
        double ceiling = SensibleHeatLedger.maximumHu(ledger.spec(), Math.min(sourceK, limitK));
        double room = Math.min(ledger.remainingHu(), ceiling - ledger.storedHu());
        if (room <= 0 || room < minStepHu) {
            if (!simulate && cover != null && limitK <= sourceK && limitK == cover.getMaxAllowedTargetTempK()) {
                cover.recordThermalFeedback(tick, ThermalStatus.TEMP_CEILING);
            }
            return 0;
        }
        if (!acceptsInput(side)) return 0;
        boolean current = world == null || lastFlowResetTick == tick;
        double remaining = maxInputHeatFlow - (current ? receivedThisTick : 0);
        double accepted = Math.min(offered, Math.min(room, remaining));
        if (!(accepted > 0)) return 0;
        int index = meterSide.getIndex();
        double credit = current && cover != null && inputMeters != null && inputMeters[index] == cover ?
                prepaidInput[index] : 0;
        if (cover != null && accepted > credit) {
            long request = (long) Math.ceil(accepted - credit);
            long allowedQuota = HeatNetHandler.filter(cover, request, warningK, tick, true);
            accepted = Math.min(accepted, credit + allowedQuota);
            while (accepted > 0 && (accepted - credit) > allowedQuota) {
                accepted = Math.nextDown(accepted);
            }
            if (!simulate && accepted == 0) cover.recordThermalFeedback(tick, ThermalStatus.FLUX_CAPPED);
        }
        if (whole) accepted = Math.floor(accepted);
        if (simulate || accepted == 0) return accepted;
        if (world != null) resetTickFlows(world);
        if (cover != null) {
            if (inputMeters == null) {
                inputMeters = new IHeatRegulatorCover[EnumFacing.VALUES.length];
                prepaidInput = new double[EnumFacing.VALUES.length];
            }
            double unpaid = accepted - credit;
            long charge = Math.max(0L, (long) Math.ceil(unpaid));
            cover.commitHeatOffer(charge, accepted, warningK, tick);
            prepaidInput[index] = charge - unpaid;
            inputMeters[index] = cover;
        }
        double actual = changeHeatExact(accepted);
        receivedThisTick += actual;
        if (cover != null) cover.allowsHeatTarget(this, true, tick, false, minStepHu);
        lastThermalFailure = RecipeFailureCode.NONE;
        lastTransferOverheatLimit = 0;
        return actual;
    }

    @Override
    public long getHeatCapacity() {
        return this.maxHeatCapacity;
    }

    @Override
    public boolean canAcceptHeat() {
        // 只能进不能出的容器（如热输出仓）不应该报告"可以接受热量"
        if (ledger != null) return maxInputHeatFlow > 0 && ledger.remainingHu() > 0;
        return maxInputHeatFlow > 0 && heatStored < maxHeatCapacity && currentTemperature <= maxTemperature;
    }

    public boolean canAcceptHeat(EnumFacing side) {
        return canAcceptHeat() && (sideInputCondition == null || sideInputCondition.test(side));
    }

    @Override
    public boolean canOutputHeat() {
        return getMaxOutputHeatFlow() > 0 && (ledger == null ? heatStored > 0 : ledger.storedHu() > 0);
    }

    public boolean canOutputHeat(EnumFacing side) {
        return canOutputHeat() && (sideOutputCondition == null || sideOutputCondition.test(side));
    }

    @Override
    public long changeHeat(long heatToAdd) {
        if (ledger != null) {
            long delta = Math.max(-getHeatStored(), Math.min(heatToAdd, (long) ledger.remainingHu()));
            return (long) changeHeatExact(delta);
        }
        long oldHeatStored = getHeatStored();
        long newHeatStored = EnergyContainerMath.computeHeatAfterChange(oldHeatStored, heatToAdd, maxHeatCapacity);
        setHeatStored(newHeatStored);
        return newHeatStored - oldHeatStored;
    }

    @Override
    public int getTemperature() {
        return ledger == null ? this.currentTemperature : (int) ledger.temperatureK();
    }

    @Override
    public void setTemperature(int temperature) {
        if (temperature > maxTemperature) handleOverheat(temperature);
        if (ledger != null) return;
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
        int rating = EnergyContainerMath.ambientTemperature(maxTemperature);
        if (ledger != null) {
            if (rating <= AMBIENT_TEMPERATURE) throw new IllegalArgumentException("Invalid sensible heat rating");
            if (ledger.temperatureK() > rating) handleOverheat((int) Math.ceil(ledger.temperatureK()));
            SensibleHeatLedger replacement = new SensibleHeatLedger(maxHeatCapacity, rating);
            replacement.restore(ledger.storedHu(), ledger.compensationHu());
            ledger = replacement;
        }
        this.maxTemperature = rating;
        setTemperature(currentTemperature);
    }

    public void rejectOverheat(int temperature, long tick) {
        handleOverheat(temperature);
        lastTransferOverheatLimit = maxTemperature;
        overheatWarning.record(temperature, maxTemperature, tick, false);
    }

    protected void handleOverheat(int temperature) {
        lastThermalFailure = RecipeFailureCode.PIPE_TEMP_MISMATCH;
        lastOverheatAttemptTemperature = temperature;
    }

    public int getLastOverheatAttemptTemperature() {
        return lastOverheatAttemptTemperature;
    }

    public long getHeatCanBeInserted() {
        if (ledger != null) return (long) ledger.remainingHu();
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
