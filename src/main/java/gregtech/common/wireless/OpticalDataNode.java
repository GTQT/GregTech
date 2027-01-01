package gregtech.common.wireless;

import gregtech.api.capability.IDataAccessHatch;

/**
 * A runtime registration of a wireless optical data source hatch inside a
 * wireless channel. Holds a live reference to the source hatch, which forwards
 * recipe lookups to its multiblock controller.
 * <p>
 * Not persisted: after a world reload the source hatch re-registers itself.
 */
public final class OpticalDataNode {

    private final String key;
    private final int dimension;
    private final long position;
    private final IDataAccessHatch provider;
    private long lastSeen;

    public OpticalDataNode(String key, int dimension, long position, IDataAccessHatch provider, long gameTime) {
        this.key = key;
        this.dimension = dimension;
        this.position = position;
        this.provider = provider;
        this.lastSeen = gameTime;
    }

    public void touch(long gameTime) {
        this.lastSeen = gameTime;
    }

    public String getKey() { return key; }
    public int getDimension() { return dimension; }
    public long getPosition() { return position; }
    public IDataAccessHatch getProvider() { return provider; }
    public long getLastSeen() { return lastSeen; }
}
