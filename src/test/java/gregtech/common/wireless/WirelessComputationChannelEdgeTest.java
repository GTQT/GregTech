package gregtech.common.wireless;

import gregtech.api.GTValues;
import gregtech.api.capability.IOpticalComputationProvider;

import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class WirelessComputationChannelEdgeTest {

    @Test
    void computationNodeExposesFieldsAndUpdatesLastSeenOnTouch() {
        IOpticalComputationProvider provider = mock(IOpticalComputationProvider.class);
        ComputationNode node = new ComputationNode("uplink:0:7", GTValues.LuV, -1, 7L, provider, 100L);

        assertEquals("uplink:0:7", node.getKey());
        assertEquals(GTValues.LuV, node.getTier());
        assertEquals(-1, node.getDimension());
        assertEquals(7L, node.getPosition());
        assertSame(provider, node.getProvider());
        assertEquals(100L, node.getLastSeen());

        node.touch(250L);
        assertEquals(250L, node.getLastSeen());
    }

    @Test
    void registerNodeReplacesEntryWhenAnyIdentityFieldDiffers() {
        WirelessComputationChannel channel = new WirelessComputationChannel(1, "Compute");
        IOpticalComputationProvider providerA = mock(IOpticalComputationProvider.class);
        IOpticalComputationProvider providerB = mock(IOpticalComputationProvider.class);

        assertTrue(channel.registerNode("k", GTValues.IV, 0, 1L, providerA, 10L));
        ComputationNode first = channel.getNodes().iterator().next();
        assertFalse(channel.registerNode("k", GTValues.IV, 0, 1L, providerA, 20L));
        assertSame(first, channel.getNodes().iterator().next());
        assertEquals(20L, first.getLastSeen());

        assertFalse(channel.registerNode("k", GTValues.IV, 0, 1L, providerB, 30L));
        ComputationNode afterProvider = channel.getNodes().iterator().next();
        assertNotSame(first, afterProvider);
        assertEquals(GTValues.CWT[GTValues.IV], channel.getMaxCWUt());

        assertFalse(channel.registerNode("k", GTValues.IV, 1, 1L, providerB, 40L));
        assertEquals(1, channel.getNodes().iterator().next().getDimension());
        assertFalse(channel.registerNode("k", GTValues.IV, 1, 2L, providerB, 50L));
        assertEquals(2L, channel.getNodes().iterator().next().getPosition());

        assertFalse(channel.registerNode("k", GTValues.LuV, 1, 2L, providerB, 60L));
        assertEquals(GTValues.CWT[GTValues.LuV], channel.getMaxCWUt());
    }

    @Test
    void registerAndUnregisterIgnoreOutOfBoundsTiersForCapacity() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        IOpticalComputationProvider provider = mock(IOpticalComputationProvider.class);
        int maxValidTier = GTValues.CWT.length - 1;

        assertTrue(channel.registerNode("neg", -1, 0, 1L, provider, 1L));
        assertTrue(channel.registerNode("high", GTValues.CWT.length, 0, 2L, provider, 1L));
        assertEquals(0, channel.getMaxCWUt());

        assertTrue(channel.registerNode("zero", 0, 0, 3L, provider, 1L));
        assertTrue(channel.registerNode("max", maxValidTier, 0, 4L, provider, 1L));
        assertEquals(GTValues.CWT[0] + GTValues.CWT[maxValidTier], channel.getMaxCWUt());

        assertTrue(channel.unregisterNode("neg"));
        assertTrue(channel.unregisterNode("high"));
        assertEquals(GTValues.CWT[0] + GTValues.CWT[maxValidTier], channel.getMaxCWUt());
        assertTrue(channel.unregisterNode("max"));
        assertEquals(GTValues.CWT[0], channel.getMaxCWUt());
    }

    @Test
    void unregisterVariantsHandleMissingMismatchedAndMatchingNodes() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        IOpticalComputationProvider providerA = mock(IOpticalComputationProvider.class);
        IOpticalComputationProvider providerB = mock(IOpticalComputationProvider.class);

        assertFalse(channel.unregisterNode("missing"));
        assertFalse(channel.unregisterNode("missing", providerA));

        channel.registerNode("node", GTValues.IV, 0, 1L, providerA, 10L);
        assertFalse(channel.unregisterNode("node", providerB));
        assertEquals(1, channel.getNodeCount());
        assertEquals(GTValues.CWT[GTValues.IV], channel.getMaxCWUt());

        assertTrue(channel.unregisterNode("node", providerA));
        assertEquals(0, channel.getNodeCount());
        assertEquals(0, channel.getMaxCWUt());
        assertFalse(channel.unregisterNode("node", providerA));
    }

    @Test
    void touchNodeAndRemoveStaleNodesRespectExactCutoffBoundary() {
        WirelessComputationChannel channel = new WirelessComputationChannel(0, "Main");
        IOpticalComputationProvider provider = mock(IOpticalComputationProvider.class);

        assertFalse(channel.touchNode("missing", 50L));
        channel.registerNode("old", GTValues.LV, 0, 1L, provider, 199L);
        channel.registerNode("exact", GTValues.MV, 0, 2L, provider, 150L);
        assertTrue(channel.touchNode("exact", 200L));

        assertEquals(1, channel.removeStaleNodes(200L));
        assertEquals(1, channel.getNodeCount());
        assertEquals(GTValues.CWT[GTValues.MV], channel.getMaxCWUt());
        assertEquals("exact", channel.getNodes().iterator().next().getKey());
    }

    @Test
    void setNameMarksDirtyAndNbtRoundTripsChannelMetadata() {
        WirelessComputationChannel channel = new WirelessComputationChannel(7, "Alpha");
        assertFalse(channel.checkAndClearDirty());

        channel.setName("Beta");
        assertEquals("Beta", channel.getName());
        assertTrue(channel.checkAndClearDirty());
        assertFalse(channel.checkAndClearDirty());

        NBTTagCompound tag = channel.writeToNBT();
        WirelessComputationChannel reloaded = WirelessComputationChannel.readFromNBT(tag);
        assertEquals(7, reloaded.getChannelId());
        assertEquals("Beta", reloaded.getName());
        assertFalse(reloaded.checkAndClearDirty());
    }
}
