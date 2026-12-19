package gregtech.common.wireless;

import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WirelessComputationSavedDataTest {

    private static final UUID NET_A = new UUID(0L, 801L);
    private static final UUID NET_B = new UUID(0L, 802L);

    @AfterEach
    void tearDown() {
        WirelessComputationSavedData.clearInstance();
    }

    @Test
    void constructorWithNameAndStaticInstanceLifecycleWork() {
        WirelessComputationSavedData custom = new WirelessComputationSavedData("custom_compute_data");
        assertEquals("custom_compute_data", custom.mapName);
        assertNull(WirelessComputationSavedData.getInstance());

        HeadlessServerWorld nullStorageWorld = new HeadlessServerWorld();
        WirelessComputationSavedData loaded = WirelessComputationSavedData.loadOrCreate(nullStorageWorld);
        assertNotNull(loaded);
        assertSame(loaded, WirelessComputationSavedData.getInstance());

        WirelessComputationSavedData.clearInstance();
        assertNull(WirelessComputationSavedData.getInstance());
    }

    @Test
    void loadOrCreateCreatesNewDataAndReusesExistingDataInMapStorage() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        WirelessComputationSavedData created = WirelessComputationSavedData.loadOrCreate(world);
        assertSame(created, WirelessComputationSavedData.getInstance());
        assertSame(created, world.loadData(WirelessComputationSavedData.class, WirelessComputationSavedData.DATA_NAME));

        WirelessComputationSavedData existing = new WirelessComputationSavedData();
        world.setData(WirelessComputationSavedData.DATA_NAME, existing);
        WirelessComputationSavedData reloaded = WirelessComputationSavedData.loadOrCreate(world);
        assertSame(existing, reloaded);
        assertSame(existing, WirelessComputationSavedData.getInstance());
    }

    @Test
    void readFromNbtClearsPriorEntriesAndSkipsMalformedNetworkUuid() {
        WirelessComputationSavedData data = new WirelessComputationSavedData();
        data.getOrCreateNetwork(NET_A, "Old");

        NBTTagList list = new NBTTagList();
        list.appendTag(new WirelessComputationNetwork(NET_B, "Valid").writeToNBT());
        NBTTagCompound bad = new NBTTagCompound();
        bad.setString("id", "not-a-uuid");
        list.appendTag(bad);

        NBTTagCompound root = new NBTTagCompound();
        root.setTag("networks", list);
        data.readFromNBT(root);

        assertNull(data.getNetwork(NET_A));
        assertEquals("Valid", data.getNetwork(NET_B).getNetworkName());
        assertThrows(UnsupportedOperationException.class, () -> data.getAllNetworks().clear());
        assertNotNull(data.removeNetwork(NET_B));
        assertNull(data.removeNetwork(NET_B));
    }

    @Test
    void markDirtyIsSafeWithoutServerAndFlushDirtyMarksOnceForAllNetworks() {
        WirelessComputationSavedData real = new WirelessComputationSavedData();
        real.getOrCreateNetwork(NET_A, "A").getChannel(0).setName("Renamed");
        real.flushDirtyNetworks();

        CountingSavedData counting = new CountingSavedData();
        WirelessComputationNetwork netA = counting.getOrCreateNetwork(NET_A, "A");
        WirelessComputationNetwork netB = counting.getOrCreateNetwork(NET_B, "B");
        counting.flushDirtyNetworks();
        assertEquals(0, counting.markDirtyCalls);

        netA.getChannel(0).setName("A2");
        netB.getChannel(0).setName("B2");
        counting.flushDirtyNetworks();
        assertEquals(1, counting.markDirtyCalls);
        counting.flushDirtyNetworks();
        assertEquals(1, counting.markDirtyCalls);
    }

    private static final class CountingSavedData extends WirelessComputationSavedData {
        int markDirtyCalls;

        @Override
        public void markDirty() {
            markDirtyCalls++;
        }
    }
}
