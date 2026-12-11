package gregtech.common.pipelike.cable.tile;

import net.minecraft.world.World;

import com.google.common.math.LongMath;

import java.util.Arrays;

public class AveragingPerTickCounter {

    private final long defaultValue;
    private final long[] values;
    private long lastUpdatedWorldTime = 0;
    private int currentIndex = 0;
    private boolean dirty = true;
    private double lastAverage = 0;

    public AveragingPerTickCounter() {
        this(0, 20);
    }

    /**
     * Averages a value over a certain amount of ticks
     *
     * @param defaultValue self-explanatory
     * @param length       amount of ticks to average (20 for 1 second)
     */
    public AveragingPerTickCounter(long defaultValue, int length) {
        this.defaultValue = defaultValue;
        if (length <= 0) throw new IllegalArgumentException("Counter length must be positive");
        this.values = new long[length];
        Arrays.fill(values, defaultValue);
    }

    private void checkValueState(World world) {
        if (world != null) advanceTo(world.getTotalWorldTime());
    }

    void advanceTo(long currentWorldTime) {
        if (currentWorldTime == lastUpdatedWorldTime) return;
        long elapsed = currentWorldTime - lastUpdatedWorldTime;
        if (elapsed >= values.length || elapsed < 0) {
            Arrays.fill(values, defaultValue);
            currentIndex = 0;
        } else {
            for (int tick = 0; tick < elapsed; tick++) {
                currentIndex = (currentIndex + 1) % values.length;
                values[currentIndex] = defaultValue;
            }
        }
        lastUpdatedWorldTime = currentWorldTime;
        dirty = true;
    }

    /**
     * @return the value from the current tick
     */
    public long getLast(World world) {
        checkValueState(world);
        return values[currentIndex];
    }

    /**
     * @return the average of all values
     */
    public double getAverage(World world) {
        checkValueState(world);
        if (!dirty)
            return lastAverage;
        dirty = false;
        double sum = 0.0;
        for (long value : values) sum += value;
        return lastAverage = sum / values.length;
    }

    /**
     * @param value the value to increment the current value by
     */
    public void increment(World world, long value) {
        checkValueState(world);
        values[currentIndex] = LongMath.saturatedAdd(values[currentIndex], value);
        dirty = true;
    }

    /**
     * @param value the value to set current value to
     */
    public void set(World world, long value) {
        checkValueState(world);
        values[currentIndex] = value;
        dirty = true;
    }
}
