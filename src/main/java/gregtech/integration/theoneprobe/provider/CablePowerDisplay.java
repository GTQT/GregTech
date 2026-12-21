package gregtech.integration.theoneprobe.provider;

final class CablePowerDisplay {

    private CablePowerDisplay() {}

    static long toWholeWatts(double voltage, double amperage) {
        if (Double.isNaN(voltage) || Double.isNaN(amperage) || voltage <= 0.0D || amperage <= 0.0D) {
            return 0L;
        }
        return (long) (voltage * amperage);
    }
}
