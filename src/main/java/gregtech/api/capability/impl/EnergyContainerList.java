package gregtech.api.capability.impl;

import gregtech.api.capability.IEnergyContainer;

import net.minecraft.util.EnumFacing;

import com.google.common.math.LongMath;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class EnergyContainerList implements IEnergyContainer {

    private final List<IEnergyContainer> energyContainerList;

    /** 对外的电压/电流，由各容器当前的数值汇总得到，见 {@link #refresh()}。 */
    private long inputVoltage;
    private long outputVoltage;
    private long inputAmperage;
    private long outputAmperage;
    /** The highest single energy container's input voltage in the list. */
    private long highestInputVoltage;
    /** The number of energy containers at the highest input voltage in the list. */
    private int numHighestInputContainers;

    /** 上次汇总时的原始数据，用来判断是否需要重做压缩计算。 */
    private boolean initialised;
    private int cachedSize;
    private long cachedTotalInputVoltage;
    private long cachedTotalOutputVoltage;
    private long cachedInputAmperage;
    private long cachedOutputAmperage;
    private long cachedHighestInputVoltage;
    private int cachedNumHighestInputContainers;

    public EnergyContainerList(@NotNull List<IEnergyContainer> energyContainerList) {
        this.energyContainerList = energyContainerList;
    }

    /**
     * Computes the correct max voltage and amperage values
     *
     * @param voltage  the sum of voltage * amperage for each hatch
     * @param amperage the total amperage of all hatches
     * @return [newVoltage, newAmperage]
     */
    @NotNull
    private static long[] calculateVoltageAmperage(long voltage, long amperage) {
        if (voltage > 1 && amperage > 1) {
            // An odd power of two amperes compresses to 2 A. Every other amperage compresses to 1 A.
            boolean oddPowerOfTwo = Long.bitCount(amperage) == 1 && (Long.numberOfTrailingZeros(amperage) & 1) != 0;
            amperage = oddPowerOfTwo ? 2 : 1;
            voltage /= amperage;
        }
        return new long[] { voltage, amperage };
    }

    private void refresh() {
        List<IEnergyContainer> containers = this.energyContainerList;
        long totalInputVoltage = 0;
        long totalOutputVoltage = 0;
        long totalInputAmperage = 0;
        long totalOutputAmperage = 0;
        long highestInputVoltage = 0;
        for (IEnergyContainer container : containers) {
            long inputVoltage = Math.max(0L, container.getInputVoltage());
            long inputAmperage = Math.max(0L, container.getInputAmperage());
            long outputVoltage = Math.max(0L, container.getOutputVoltage());
            long outputAmperage = Math.max(0L, container.getOutputAmperage());
            totalInputVoltage = LongMath.saturatedAdd(totalInputVoltage,
                    LongMath.saturatedMultiply(inputVoltage, inputAmperage));
            totalOutputVoltage = LongMath.saturatedAdd(totalOutputVoltage,
                    LongMath.saturatedMultiply(outputVoltage, outputAmperage));
            totalInputAmperage = LongMath.saturatedAdd(totalInputAmperage, inputAmperage);
            totalOutputAmperage = LongMath.saturatedAdd(totalOutputAmperage, outputAmperage);
            if (inputVoltage > highestInputVoltage) {
                highestInputVoltage = inputVoltage;
            }
        }
        int numHighestInputContainers = 0;
        for (IEnergyContainer container : containers) {
            if (container.getInputVoltage() == highestInputVoltage) {
                numHighestInputContainers++;
            }
        }

        if (this.initialised && containers.size() == this.cachedSize &&
                totalInputVoltage == this.cachedTotalInputVoltage &&
                totalOutputVoltage == this.cachedTotalOutputVoltage &&
                totalInputAmperage == this.cachedInputAmperage &&
                totalOutputAmperage == this.cachedOutputAmperage &&
                highestInputVoltage == this.cachedHighestInputVoltage &&
                numHighestInputContainers == this.cachedNumHighestInputContainers) {
            return;
        }

        this.initialised = true;
        this.cachedSize = containers.size();
        this.cachedTotalInputVoltage = totalInputVoltage;
        this.cachedTotalOutputVoltage = totalOutputVoltage;
        this.cachedInputAmperage = totalInputAmperage;
        this.cachedOutputAmperage = totalOutputAmperage;
        this.cachedHighestInputVoltage = highestInputVoltage;
        this.cachedNumHighestInputContainers = numHighestInputContainers;

        long[] voltageAmperage = calculateVoltageAmperage(totalInputVoltage, totalInputAmperage);
        this.inputVoltage = voltageAmperage[0];
        this.inputAmperage = voltageAmperage[1];
        voltageAmperage = calculateVoltageAmperage(totalOutputVoltage, totalOutputAmperage);
        this.outputVoltage = voltageAmperage[0];
        this.outputAmperage = voltageAmperage[1];
        this.highestInputVoltage = highestInputVoltage;
        this.numHighestInputContainers = numHighestInputContainers;
    }

    @Override
    public long getInputPerSec() {
        long sum = 0;
        List<IEnergyContainer> energyContainerList = this.energyContainerList;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            sum = LongMath.saturatedAdd(sum, iEnergyContainer.getInputPerSec());
        }
        return sum;
    }

    @Override
    public long getOutputPerSec() {
        long sum = 0;
        List<IEnergyContainer> energyContainerList = this.energyContainerList;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            sum = LongMath.saturatedAdd(sum, iEnergyContainer.getOutputPerSec());
        }
        return sum;
    }

    @Override
    public long acceptEnergyFromNetwork(EnumFacing side, long voltage, long amperage) {
        if (amperage <= 0L) return 0L;
        long amperesUsed = 0L;
        List<IEnergyContainer> energyContainerList = this.energyContainerList;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            amperesUsed = LongMath.saturatedAdd(amperesUsed,
                    iEnergyContainer.acceptEnergyFromNetwork(null, voltage, amperage - amperesUsed));
            if (amperesUsed >= amperage) {
                return amperesUsed;
            }
        }
        return amperesUsed;
    }

    @Override
    public long changeEnergy(long energyToAdd) {
        if (energyToAdd == 0L) return 0L;
        long energyAdded = 0L;
        List<IEnergyContainer> energyContainerList = this.energyContainerList;

        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            long negatedAdded = energyAdded == Long.MIN_VALUE ? Long.MAX_VALUE : -energyAdded;
            long remaining = EnergyContainerMath.saturatingAdd(energyToAdd, negatedAdded);
            energyAdded = LongMath.saturatedAdd(energyAdded, iEnergyContainer.changeEnergy(remaining));
            if (energyToAdd > 0L ? energyAdded >= energyToAdd : energyAdded <= energyToAdd) {
                return energyAdded;
            }
        }
        return energyAdded;
    }

    @Override
    public long insertEnergy(long maxInsert) {
        if (maxInsert <= 0L) return 0L;
        long remaining = maxInsert;
        for (IEnergyContainer container : energyContainerList) {
            long moved = container.insertEnergy(remaining);
            if (moved >= remaining) {
                return maxInsert;
            }
            if (moved > 0L) {
                remaining -= moved;
            }
        }
        return maxInsert - remaining;
    }

    @Override
    public long extractEnergy(long maxExtract) {
        if (maxExtract <= 0L) return 0L;
        long remaining = maxExtract;
        for (IEnergyContainer container : energyContainerList) {
            long moved = container.extractEnergy(remaining);
            if (moved >= remaining) {
                return maxExtract;
            }
            if (moved > 0L) {
                remaining -= moved;
            }
        }
        return maxExtract - remaining;
    }

    @Override
    public long getEnergyStored() {
        long energyStored = 0L;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            energyStored = LongMath.saturatedAdd(energyStored, Math.max(0L, iEnergyContainer.getEnergyStored()));
        }
        return energyStored;
    }

    @Override
    public long getEnergyCapacity() {
        long energyCapacity = 0L;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            energyCapacity = LongMath.saturatedAdd(energyCapacity, Math.max(0L, iEnergyContainer.getEnergyCapacity()));
        }
        return energyCapacity;
    }

    @Override
    public long getEnergyCanBeInserted() {
        long insertable = 0L;
        for (IEnergyContainer iEnergyContainer : energyContainerList) {
            insertable = LongMath.saturatedAdd(insertable, Math.max(0L, iEnergyContainer.getEnergyCanBeInserted()));
        }
        return insertable;
    }

    /** The highest single voltage of an energy container in this list. */
    public long getHighestInputVoltage() {
        refresh();
        return highestInputVoltage;
    }

    /**
     * The number of parts with voltage specified in {@link EnergyContainerList#getHighestInputVoltage()} in this list.
     */
    public int getNumHighestInputContainers() {
        refresh();
        return numHighestInputContainers;
    }

    /**
     * Always < 4. A list with amps > 4 will always be compacted into more voltage at fewer amps.
     *
     * @return maximum amount of receivable energy packets per tick
     */
    @Override
    public long getInputAmperage() {
        refresh();
        return this.inputAmperage;
    }

    /**
     * Always < 4. A list with amps > 4 will always be compacted into more voltage at fewer amps.
     *
     * @return maximum amount of output-able energy packets per tick
     */
    @Override
    public long getOutputAmperage() {
        refresh();
        return this.outputAmperage;
    }

    @Override
    public long getInputVoltage() {
        refresh();
        return this.inputVoltage;
    }

    @Override
    public long getOutputVoltage() {
        refresh();
        return this.outputVoltage;
    }

    @Override
    public boolean inputsEnergy(EnumFacing side) {
        return true;
    }

    @Override
    public boolean outputsEnergy(EnumFacing side) {
        return true;
    }

    @Override
    public String toString() {
        return "EnergyContainerList{" +
                "energyContainerList=" + energyContainerList +
                ", energyStored=" + getEnergyStored() +
                ", energyCapacity=" + getEnergyCapacity() +
                ", inputVoltage=" + getInputVoltage() +
                ", inputAmperage=" + getInputAmperage() +
                ", outputVoltage=" + getOutputVoltage() +
                ", outputAmperage=" + getOutputAmperage() +
                '}';
    }
}
