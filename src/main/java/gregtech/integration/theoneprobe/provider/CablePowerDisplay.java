package gregtech.integration.theoneprobe.provider;

final class CablePowerDisplay {

    private CablePowerDisplay() {}

    static long toWholeWatts(double voltage, double amperage) {
        return (long) Math.max(0, voltage * amperage);
    }
}
