package gregtech.common.metatileentities.multi.electric.centralmonitor;

import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;

import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class CentralMonitorDisplaySyncTest {

    @Test
    void unformedClientReadsDimensionsOnlyWhenServerSaysFormed() {
        MetaTileEntityCentralMonitor monitor = new MetaTileEntityCentralMonitor(
                new ResourceLocation("gregtech", "central_monitor_test"));
        assertFalse(monitor.isStructureFormed());
        MultiblockUIBuilder client = display(true);
        MultiblockUIBuilder server = display(false);
        PacketBuffer packet = new PacketBuffer(Unpooled.buffer());
        try {
            packet.writeBoolean(true);
            packet.writeInt(9);
            packet.writeInt(14);
            client.getSyncer().readBuffer(packet);
            monitor.configureDisplayText(client);
            assertFalse(client.isEmpty());
            packet.clear();
            monitor.configureDisplayText(server);
            server.getSyncer().writeBuffer(packet);
            assertEquals(1, packet.readableBytes());
            client.getSyncer().readBuffer(packet);
            monitor.configureDisplayText(client);
            assertTrue(client.isEmpty());
        } finally {
            packet.release();
        }
    }

    private static MultiblockUIBuilder display(boolean client) {
        PanelSyncManager manager = new PanelSyncManager(new ModularSyncManager(client), true);
        MultiblockUIBuilder display = new MultiblockUIBuilder();
        display.sync("display", manager);
        manager.initialize("central_monitor");
        return display;
    }
}
