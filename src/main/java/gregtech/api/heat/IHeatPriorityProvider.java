package gregtech.api.heat;

public interface IHeatPriorityProvider {

    ThermalPriority getThermalPriority();

    default int getHeatWeight() {
        return 1;
    }

    default double getHeatDemandHu() {
        return Double.POSITIVE_INFINITY;
    }
}
