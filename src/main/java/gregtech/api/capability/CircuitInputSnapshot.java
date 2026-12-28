package gregtech.api.capability;

import java.util.Objects;

public final class CircuitInputSnapshot {

    private final int configuration;
    private final CircuitIntent pendingIntent;
    private final boolean occupied;

    public CircuitInputSnapshot(int configuration, CircuitIntent pendingIntent, boolean occupied) {
        this.configuration = configuration;
        this.pendingIntent = pendingIntent;
        this.occupied = occupied;
    }

    public int getConfiguration() {
        return configuration;
    }

    public CircuitIntent getPendingIntent() {
        return pendingIntent;
    }

    public boolean isOccupied() {
        return occupied;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof CircuitInputSnapshot other && configuration == other.configuration &&
                pendingIntent == other.pendingIntent && occupied == other.occupied;
    }

    @Override
    public int hashCode() {
        return Objects.hash(configuration, pendingIntent, occupied);
    }
}
