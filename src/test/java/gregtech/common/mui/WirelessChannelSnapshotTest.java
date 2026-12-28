package gregtech.common.mui;

import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.api.wireless.WirelessComputationView;
import gregtech.api.wireless.WirelessNetworkView;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.IFMLSidedHandler;
import net.minecraftforge.fml.relauncher.Side;

import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.reflect.Field;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class WirelessChannelSnapshotTest {

    private static final UUID NETWORK = new UUID(0, 410);
    private static final BigInteger STORED = BigInteger.ONE.shiftLeft(127);

    private static WirelessNetworkView energy(int id, String name) {
        return new WirelessNetworkView(NETWORK, id, name, STORED, BigInteger.TEN, BigInteger.ONE, true, 2);
    }

    private static MultiblockUIBuilder.InternalSyncer stream(boolean client) {
        PanelSyncManager manager = new PanelSyncManager(new ModularSyncManager(client), true);
        MultiblockUIBuilder builder = new MultiblockUIBuilder();
        builder.sync("wireless_state", manager);
        manager.initialize("wireless");
        return builder.getSyncer();
    }

    private static WirelessChannelSnapshot roundTrip(WirelessChannelSnapshot server, boolean computation)
            throws ReflectiveOperationException {
        FMLCommonHandler forge = FMLCommonHandler.instance();
        IFMLSidedHandler previous = forge.getSidedDelegate();
        IFMLSidedHandler delegate = mock(IFMLSidedHandler.class);
        when(delegate.getSide()).thenReturn(Side.SERVER);
        Field field = FMLCommonHandler.class.getDeclaredField("sidedDelegate");
        field.setAccessible(true);
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            field.set(forge, delegate);
            MultiblockUIBuilder.InternalSyncer writer = stream(false);
            server.sync(writer, computation);
            writer.syncInt(7821);
            writer.writeBuffer(packet);
            MultiblockUIBuilder.InternalSyncer reader = stream(true);
            reader.readBuffer(packet);
            WirelessChannelSnapshot client = new WirelessChannelSnapshot();
            client.sync(reader, computation);
            assertEquals(7821, reader.syncInt(0));
            return client;
        } finally {
            field.set(forge, previous);
            packet.release();
        }
    }

    @Test
    void sortedRowsKeepSparseIdsAndDoNotTruncateTheSelectedChannel() throws ReflectiveOperationException {
        List<WirelessNetworkView> list = new ArrayList<>();
        list.add(energy(71, "Zulu"));
        list.add(energy(9, "alpha"));
        for (int i = 0; i < 10; i++) list.add(energy(i + 30, "Beta " + i));
        WirelessChannelSnapshot server = new WirelessChannelSnapshot();
        server.capture(71, list, 123);
        WirelessChannelSnapshot client = roundTrip(server, false);
        assertEquals(12, client.total);
        assertEquals(9, client.ids[0]);
        assertEquals("Beta 8", client.names[9]);
        assertEquals(71, client.selected);
        assertEquals("Zulu", client.name);
        assertEquals(71, list.get(0).getChannelId());
    }

    @Test
    void energyPayloadKeepsLargeBalancesTransferLimitAndCharging() throws ReflectiveOperationException {
        WirelessChannelSnapshot server = new WirelessChannelSnapshot();
        server.capture(5, Collections.singletonList(energy(5, "Main")), Long.MAX_VALUE);
        WirelessChannelSnapshot client = roundTrip(server, false);
        assertEquals(Long.MAX_VALUE, client.transferLimit);
        assertEquals(STORED.toString(), client.stored);
        assertEquals("10", client.input);
        assertEquals("1", client.output);
        assertTrue(client.charging);
        assertEquals(2, client.range);
    }

    @Test
    void computationSyncKeepsCapacityAllocationRateAndNodesSeparate() throws ReflectiveOperationException {
        WirelessComputationView entry = new WirelessComputationView(NETWORK, 12, "Compute", 512, 42, 700, 8);
        WirelessChannelSnapshot server = new WirelessChannelSnapshot();
        server.capture(12, Collections.singletonList(entry), 0);
        WirelessChannelSnapshot client = roundTrip(server, true);
        assertEquals("Compute", client.name);
        assertEquals(512, client.capacity);
        assertEquals(42, client.allocated);
        assertEquals(700, client.perSecond);
        assertEquals(8, client.nodes);
    }

    @Test
    void removedChannelsLoseTheirPreviousStatisticsAndChargingState() throws ReflectiveOperationException {
        WirelessChannelSnapshot server = new WirelessChannelSnapshot();
        server.capture(5, Collections.singletonList(energy(5, "Active")), 10);
        assertTrue(server.charging);
        server.capture(5, Collections.emptyList(), 0);
        WirelessChannelSnapshot client = roundTrip(server, false);
        assertEquals(0, client.total);
        assertEquals("Main", client.name);
        assertEquals("0", client.stored);
        assertEquals("0", client.input);
        assertEquals("0", client.output);
        assertFalse(client.charging);
        assertEquals(0, client.range);
    }
}
