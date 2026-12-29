package gregtech.common.mui.prospector;

import gregtech.api.capability.IElectricItem;
import gregtech.client.mui.prospector.ProspectorView;
import gregtech.core.network.packets.PacketProspecting;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;

import java.util.function.Consumer;
import java.util.function.Supplier;

public final class ProspectorSyncHandler extends SyncHandler {

    private static final int CHUNK = 0;
    private ProspectorScan scan;
    private Supplier<IElectricItem> battery;
    private Consumer<PacketProspecting> receiver;
    private Runnable cleanup;

    public void start(EntityPlayer owner, int radius, int tier, ProspectorMode mode, Supplier<IElectricItem> battery) {
        ProspectorGrid grid = new ProspectorGrid(radius, owner.posX, owner.posZ);
        ProspectorScanner scanner = new ProspectorScanner(grid, mode);
        this.battery = battery;
        scan = new ProspectorScan(grid, tier, index -> {
            PacketProspecting packet = scanner.scan(owner.world, index);
            syncToClient(CHUNK, packet::writePacketData);
        });
    }

    @SideOnly(Side.CLIENT)
    public void attachClient(ModularPanel panel, ItemStack stack, int radius) {
        ProspectorView view = new ProspectorView(panel, stack, radius);
        receiver = view::receive;
        cleanup = view::close;
    }

    public void tick() {
        if (!isValid() || scan == null) return;
        PanelSyncManager manager = getSyncManager();
        EntityPlayer player = manager.getPlayer();
        if (player == null || player.openContainer != manager.getContainer()) return;
        if (!manager.getContainer().canInteractWith(player) ||
                !scan.tick(player.world.getTotalWorldTime(), player.isCreative(), battery.get())) {
            scan = null;
            player.closeScreen();
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void readOnClient(int id, PacketBuffer buffer) {
        if (id == CHUNK && isValid() && receiver != null) {
            receiver.accept(PacketProspecting.readPacketData(buffer));
        }
    }

    @Override
    public void readOnServer(int id, PacketBuffer buffer) {}

    @Override
    public void dispose() {
        if (cleanup != null) cleanup.run();
        cleanup = null;
        receiver = null;
        scan = null;
        battery = null;
        super.dispose();
    }
}
