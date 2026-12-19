package gregtech.common.metatileentities.multi.electric;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;

/**
 * Pure Java 8 math and atomic transfer helpers for the Battery Accumulator and its electrolyte fluid mapping.
 */
public final class BatteryAccumulatorMath {

    private static final long MB_PER_BUCKET = 1000L;

    private BatteryAccumulatorMath() {}

    /**
     * Computes EU equivalent for a given fluid amount in mB without {@code long} overflow.
     */
    public static long computeEuForAmount(long euPerBucket, int amountMb) {
        if (euPerBucket <= 0L || amountMb <= 0) {
            return 0L;
        }
        BigInteger eu = BigInteger.valueOf(euPerBucket)
                .multiply(BigInteger.valueOf(amountMb))
                .divide(BigInteger.valueOf(MB_PER_BUCKET));
        if (eu.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0) {
            return Long.MAX_VALUE;
        }
        return eu.longValue();
    }

    /**
     * Computes fluid amount in mB representing the given EU without {@code long} overflow, clamped to
     * {@code [0, Integer.MAX_VALUE]}.
     */
    public static int computeAmountForEu(long euPerBucket, long eu) {
        if (euPerBucket <= 0L || eu <= 0L) {
            return 0;
        }
        BigInteger amount = BigInteger.valueOf(eu)
                .multiply(BigInteger.valueOf(MB_PER_BUCKET))
                .divide(BigInteger.valueOf(euPerBucket));
        if (amount.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) > 0) {
            return Integer.MAX_VALUE;
        }
        return amount.intValue();
    }

    /**
     * Computes EU required to charge 1 mB of electrolyte including loss ratio.
     * Returns {@code 0} when {@code euPerBucket < 1000} or {@code lossRatio} is outside {@code [0.0, 1.0)}.
     */
    public static long computeChargeEuNeededPerMb(long euPerBucket, double lossRatio) {
        long euPerMb = euPerBucket / MB_PER_BUCKET;
        if (euPerMb <= 0L || !(lossRatio >= 0.0 && lossRatio < 1.0)) {
            return 0L;
        }
        double needed = euPerMb / (1.0 - lossRatio);
        if (!(needed < Long.MAX_VALUE)) {
            return Long.MAX_VALUE;
        }
        return (long) needed;
    }

    /**
     * Computes EU released when discharging 1 mB of electrolyte after applying loss ratio.
     * Returns {@code 0} when {@code euPerBucket < 1000} or {@code lossRatio} is outside {@code [0.0, 1.0)}.
     */
    public static long computeDischargeEuPerMb(long euPerBucket, double lossRatio) {
        long euPerMb = euPerBucket / MB_PER_BUCKET;
        if (euPerMb <= 0L || !(lossRatio >= 0.0 && lossRatio < 1.0)) {
            return 0L;
        }
        return (long) (euPerMb * (1.0 - lossRatio));
    }

    /**
     * Computes EU to draw from input energy hatches in one tick while avoiding multiplication and progress overflows.
     */
    public static long computeChargeEnergyToDraw(long availableEnergy, long inputVoltage, long inputAmperage,
                                                 int availableMb, long euNeededPerMb, long chargeProgress) {
        if (availableEnergy <= 0L || availableMb <= 0 || euNeededPerMb <= 0L) {
            return 0L;
        }
        long safeProgress = Math.max(0L, chargeProgress);
        long maxInputPerTick = saturatedMultiplyNonNegative(inputVoltage, inputAmperage);
        long maxEnergyByAvailableMb = saturatedMultiplyNonNegative(availableMb, euNeededPerMb);
        long remainingForMb = maxEnergyByAvailableMb > safeProgress ? maxEnergyByAvailableMb - safeProgress : 0L;
        long headroom = Long.MAX_VALUE - safeProgress;
        long maxEnergyToDraw = Math.min(Math.min(remainingForMb, maxInputPerTick), headroom);
        return Math.min(availableEnergy, maxEnergyToDraw);
    }

    /**
     * Computes how many mB of charged electrolyte can be discharged in one tick given dynamo limits and free capacity.
     */
    public static int computeDischargeMbToProcess(long outputVoltage, long outputAmperage,
                                                  long outputEnergyCapacity, long outputEnergyStored,
                                                  long euReleasedPerMb) {
        if (euReleasedPerMb <= 0L || outputEnergyCapacity <= outputEnergyStored) {
            return 0;
        }
        long maxOutputPerTick = saturatedMultiplyNonNegative(outputVoltage, outputAmperage);
        long safeStored = Math.max(0L, outputEnergyStored);
        long capacityAvailable = outputEnergyCapacity - safeStored;
        long maxOutputEnergyThisTick = Math.min(maxOutputPerTick, capacityAvailable);
        if (maxOutputEnergyThisTick <= 0L) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, maxOutputEnergyThisTick / euReleasedPerMb);
    }

    /**
     * Computes total EU output for {@code processedMb} discharged mB with overflow saturation.
     */
    public static long computeTotalDischargeEu(long euReleasedPerMb, int processedMb) {
        return saturatedMultiplyNonNegative(euReleasedPerMb, processedMb);
    }

    /**
     * Computes clamped charge progress bar ratio in {@code [0.0, 1.0]}.
     */
    public static double computeChargeProgressRatio(long chargeProgress, long euNeededPerMb) {
        if (euNeededPerMb <= 0L || chargeProgress <= 0L) {
            return 0.0;
        }
        return Math.min(1.0, (double) chargeProgress / euNeededPerMb);
    }

    /**
     * Computes round-trip efficiency percentage {@code (1 - lossRatio)^2 * 100}.
     */
    public static double computeRoundTripEfficiencyPercent(double lossRatio) {
        if (!(lossRatio >= 0.0 && lossRatio < 1.0)) {
            return 0.0;
        }
        double efficiency = 1.0 - lossRatio;
        return efficiency * efficiency * 100.0;
    }

    /**
     * Atomically converts uncharged electrolyte to charged electrolyte by simulating both drain and fill before
     * mutating either fluid handler.
     */
    public static boolean convertChargeFluid(@Nullable IFluidHandler inputTanks,
                                             @Nullable IFluidHandler outputTanks,
                                             @Nullable FluidStack unchargedDrain,
                                             @Nullable FluidStack chargedOutput,
                                             int amountMb) {
        if (inputTanks == null || outputTanks == null || unchargedDrain == null || chargedOutput == null
                || amountMb <= 0) {
            return false;
        }
        FluidStack drainSim = inputTanks.drain(unchargedDrain, false);
        if (drainSim == null || drainSim.amount < amountMb) {
            return false;
        }
        int fillSim = outputTanks.fill(chargedOutput, false);
        if (fillSim < amountMb) {
            return false;
        }
        FluidStack drained = inputTanks.drain(unchargedDrain, true);
        if (drained == null || drained.amount < amountMb) {
            return false;
        }
        int filled = outputTanks.fill(chargedOutput, true);
        return filled >= amountMb;
    }

    private static long saturatedMultiplyNonNegative(long a, long b) {
        if (a <= 0L || b <= 0L) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }
}
