package gregtech.api.heat;

public final class OverheatWarning {

    private static final int LIFETIME_TICKS = 40;
    private int sourceTemperature;
    private int limitTemperature;
    private long triggerTick;
    private boolean output;

    public void record(int sourceTemperature, int limitTemperature, long tick, boolean output) {
        this.sourceTemperature = sourceTemperature;
        this.limitTemperature = limitTemperature;
        this.triggerTick = tick;
        this.output = output;
    }

    public boolean isActive(long tick) {
        long age = tick - triggerTick;
        return sourceTemperature > limitTemperature && age >= 0 && age < LIFETIME_TICKS;
    }

    public int getSourceTemperature() {
        return sourceTemperature;
    }

    public int getLimitTemperature() {
        return limitTemperature;
    }

    public long getTriggerTick() {
        return triggerTick;
    }

    public boolean isOutput() {
        return output;
    }
}
