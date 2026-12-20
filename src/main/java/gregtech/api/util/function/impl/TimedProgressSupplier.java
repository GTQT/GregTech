package gregtech.api.util.function.impl;

import java.util.function.DoubleSupplier;

public class TimedProgressSupplier implements DoubleSupplier {

    private final int msPerCycle;
    private final int maxValue;
    private final boolean countDown;
    private long startTime;

    public TimedProgressSupplier(int ticksPerCycle, int maxValue, boolean countDown) {
        if (ticksPerCycle <= 0) {
            throw new IllegalArgumentException("ticksPerCycle must be positive: " + ticksPerCycle);
        }
        if (maxValue <= 0) {
            throw new IllegalArgumentException("maxValue must be positive: " + maxValue);
        }
        this.msPerCycle = ticksPerCycle * 50;
        this.maxValue = maxValue;
        this.countDown = countDown;
        this.startTime = System.currentTimeMillis();
    }

    public void resetCountdown() {
        startTime = System.currentTimeMillis();
    }

    @Override
    public double getAsDouble() {
        return computeProgress(System.currentTimeMillis() - startTime, msPerCycle, countDown);
    }

    public static double computeProgress(long elapsedMs, int msPerCycle, boolean countDown) {
        if (msPerCycle <= 0) {
            throw new IllegalArgumentException("msPerCycle must be positive: " + msPerCycle);
        }
        long msPassed = Math.floorMod(elapsedMs, msPerCycle);
        double progress = (double) msPassed / msPerCycle;
        return countDown ? 1.0 - progress : progress;
    }
}
