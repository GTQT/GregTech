package gregtech.common.mui.monitor;

import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.mui.factory.MetaItemGuiFactory;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;

import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class PluginSyncHandler extends SyncHandler {

    private static final int GENERATION = 0;
    private static final int OPEN = 1;
    private static final int EDIT = 2;

    private final MetaTileEntityMonitorScreen screen;
    private MonitorPluginBaseBehavior session;
    private ItemStack stack;
    private long generation;
    private boolean available;
    private IPanelHandler editor;

    private PluginSyncHandler(MetaTileEntityMonitorScreen screen, PanelSyncManager manager) {
        this.screen = screen;
        manager.syncValue("monitor_plugin", this);
    }

    public static ModularPanel held(MonitorPluginBaseBehavior prototype, HandGuiData data, PanelSyncManager manager,
                                    UISettings settings) {
        ItemStack held = data.getPlayer().getHeldItem(data.getHand());
        if (data.getHand() != EnumHand.MAIN_HAND || !prototype.hasUI() ||
                MonitorPluginBaseBehavior.getBehavior(held) != prototype) {
            settings.canInteractWith(player -> false);
            return ModularPanel.defaultPanel("invalid_plugin", 1, 1);
        }
        PluginSyncHandler sync = new PluginSyncHandler(null, manager);
        sync.stack = manager.isClient() ? held.copy() : held;
        sync.session = prototype.createPlugin();
        sync.session.readFromNBT(sync.stack.getOrCreateSubCompound("monitor_plugin"));
        if (!manager.isClient()) {
            Predicate<EntityPlayer> current = player -> player == data.getPlayer() && player.isEntityAlive() &&
                    !player.isSpectator() && player.getHeldItemMainhand() == held &&
                    MonitorPluginBaseBehavior.getBehavior(held) == prototype &&
                    MetaItemGuiFactory.INSTANCE.canInteractWith(player, data);
            settings.canInteractWith(current);
            manager.addCloseListener(player -> {
                if (current.test(player)) {
                    sync.session.markAsDirty();
                    player.inventory.markDirty();
                }
            });
        }
        return new PluginEditor(sync, 0).build(sync.session);
    }

    static PluginSyncHandler installed(MetaTileEntityMonitorScreen screen, PanelSyncManager manager, ModularPanel parent) {
        PluginSyncHandler sync = new PluginSyncHandler(screen, manager);
        if (manager.isClient()) {
            sync.editor = IPanelHandler.simple(parent,
                    (panel, player) -> new PluginEditor(sync, sync.generation).build(sync.session), true);
        }
        return sync;
    }

    @Override
    public void detectAndSendChanges(boolean init) {
        if (screen == null) return;
        screen.refreshPlugin();
        if (init || generation != screen.getPluginGeneration()) {
            generation = screen.getPluginGeneration();
            session = null;
            stack = null;
            syncToClient(GENERATION, buf -> buf.writeLong(generation).writeBoolean(screen.plugin != null));
        }
    }

    @SideOnly(Side.CLIENT)
    void open() {
        if (isValid() && available && !editor.isPanelOpen()) syncToServer(OPEN, buf -> buf.writeLong(generation));
    }

    @SideOnly(Side.CLIENT)
    void send(long token, int field, Consumer<PacketBuffer> value) {
        if (!isValid() || token != generation) return;
        syncToServer(EDIT, buf -> {
            buf.writeLong(token).writeByte(field);
            value.accept(buf);
        });
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void readOnClient(int id, PacketBuffer buf) throws IOException {
        if (screen == null || !isValid()) return;
        long token = buf.readLong();
        if (id == GENERATION) {
            generation = token;
            available = buf.readBoolean();
            session = null;
            editor.deleteCachedPanel();
            editor.closePanel();
        } else if (id == OPEN && token == generation && !editor.isPanelOpen()) {
            MonitorPluginBaseBehavior prototype = MonitorPluginBaseBehavior.getBehavior(buf.readItemStack());
            NBTTagCompound config = buf.readCompoundTag();
            if (prototype == null || config == null) return;
            session = prototype.createPlugin();
            session.readFromNBT(config);
            editor.deleteCachedPanel();
            editor.openPanel();
        }
    }

    @Override
    public void readOnServer(int id, PacketBuffer buf) {
        if (!isValid() || buf.readableBytes() < Long.BYTES) return;
        PanelSyncManager manager = getSyncManager();
        EntityPlayer player = manager.getPlayer();
        if (manager.isClient() || player == null || player.openContainer != manager.getContainer() ||
                !manager.getContainer().canInteractWith(player)) return;
        long token = buf.readLong();
        if (token != generation) return;
        if (screen != null) {
            screen.refreshPlugin();
            if (!screen.canEditScreen(player) || screen.plugin == null || screen.getPluginGeneration() != token) return;
            ItemStack current = screen.getItemInventory().getStackInSlot(0);
            if (id == OPEN && !buf.isReadable()) {
                session = screen.plugin;
                stack = current;
                NBTTagCompound config = new NBTTagCompound();
                session.writeToNBT(config);
                syncToClient(OPEN, out -> {
                    out.writeLong(token);
                    out.writeItemStack(new ItemStack(stack.getItem(), 1, stack.getMetadata()));
                    out.writeCompoundTag(config);
                });
                return;
            }
            if (!matches(token, screen.getPluginGeneration(), session, screen.plugin, stack, current)) return;
        } else if (stack != player.getHeldItemMainhand()) {
            return;
        }
        if (id != EDIT || !buf.isReadable() || buf.readableBytes() > 803) return;
        session.applyConfig(buf.readUnsignedByte(), buf);
        if (screen == null) player.inventory.markDirty();
    }

    static boolean matches(long token, long current, MonitorPluginBaseBehavior session,
                           MonitorPluginBaseBehavior plugin, ItemStack stack, ItemStack item) {
        return token == current && session != null && session == plugin && stack == item && !item.isEmpty();
    }
}
