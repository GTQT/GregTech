package gregtech.common.wireless;

import net.minecraft.nbt.NBTTagCompound;

/** Persisted light-weight record for a wireless endpoint, including its last loaded state. */
public final class WirelessEndpointRecord {

    private final String key;
    private final String type;
    private final int dimension;
    private final long position;
    private boolean chunkLoaded;
    private boolean forceLoaded;
    private long lastSeen;

    public WirelessEndpointRecord(String key, String type, int dimension, long position) {
        this.key = key;
        this.type = type;
        this.dimension = dimension;
        this.position = position;
    }

    public void touch(boolean chunkLoaded, boolean forceLoaded, long gameTime) {
        this.chunkLoaded = chunkLoaded;
        this.forceLoaded = forceLoaded;
        this.lastSeen = gameTime;
    }

    String getKey() {
        return key;
    }

    public NBTTagCompound writeToNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("key", key);
        tag.setString("type", type);
        tag.setInteger("dim", dimension);
        tag.setLong("pos", position);
        tag.setBoolean("loaded", chunkLoaded);
        tag.setBoolean("forced", forceLoaded);
        tag.setLong("seen", lastSeen);
        return tag;
    }

    public static WirelessEndpointRecord readFromNBT(NBTTagCompound tag) {
        int dimension = tag.getInteger("dim");
        long position = tag.getLong("pos");
        String key = normalizeLegacyKey(tag.getString("key"), dimension, position);
        WirelessEndpointRecord record = new WirelessEndpointRecord(key, tag.getString("type"), dimension, position);
        record.touch(tag.getBoolean("loaded"), tag.getBoolean("forced"), tag.getLong("seen"));
        return record;
    }

    private static String normalizeLegacyKey(String key, int dimension, long position) {
        if (key.equals("hatch:" + position)) return "hatch:" + dimension + ':' + position;
        if (key.equals("pss:" + position)) return "pss:" + dimension + ':' + position;
        String coverPrefix = "cover:" + position + ':';
        if (key.startsWith(coverPrefix) && coverPrefix.length() < key.length() &&
                key.indexOf(':', coverPrefix.length()) < 0) {
            return "cover:" + dimension + ':' + position + ':' + key.substring(coverPrefix.length());
        }
        return key;
    }
}
