package gregtech.common.mui.monitor;

import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.mui.factory.MetaItemGuiFactory;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.factory.HandGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class PluginSyncHandler extends SyncHandler {

    static final int GENERATION = 0;
    private static final int OPEN = 1;
    private static final int EDIT = 2;

    private final MetaTileEntityMonitorScreen screen;
    private final World clientWorld;
    private final BlockPos clientPos;
    private MonitorPluginBaseBehavior session;
    private ItemStack stack;
    private long generation;
    private boolean available;
    private IPanelHandler editor;

    private PluginSyncHandler(MetaTileEntityMonitorScreen screen, PanelSyncManager manager) {
        this.screen = screen;
        clientWorld = screen != null && manager.isClient() ? screen.getWorld() : null;
        clientPos = clientWorld == null ? null : screen.getPos().toImmutable();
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
        if (updateGeneration(init)) syncToClient(GENERATION, this::writeGeneration);
    }

    boolean updateGeneration(boolean init) {
        if (screen == null) return false;
        screen.refreshPlugin();
        if (!init && generation == screen.getPluginGeneration()) return false;
        generation = screen.getPluginGeneration();
        session = null;
        stack = null;
        return true;
    }

    void writeGeneration(PacketBuffer buf) {
        buf.writeLong(generation).writeBoolean(screen.plugin != null);
        if (screen.plugin != null) writeSnapshot(buf, screen.getItemInventory().getStackInSlot(0), screen.plugin);
    }

    private static void writeSnapshot(PacketBuffer buf, ItemStack item, MonitorPluginBaseBehavior plugin) {
        NBTTagCompound config = new NBTTagCompound();
        plugin.writeToNBT(config);
        buf.writeItemStack(new ItemStack(item.getItem(), 1, item.getMetadata()));
        buf.writeCompoundTag(config);
    }

    public boolean isAvailable() {
        return available;
    }

    @Nullable
    MetaTileEntityMonitorScreen liveScreen() {
        if (clientWorld == null || screen.isValid()) return screen;
        if (ChunkUnloadChecks.isBlockActiveAndLoaded(clientWorld, clientPos) &&
                clientWorld.getTileEntity(clientPos) instanceof IGregTechTileEntity holder &&
                holder.getMetaTileEntity() instanceof MetaTileEntityMonitorScreen live && live.isValid()) {
            return live;
        }
        return null;
    }

    void syncClientPlugin(ItemStack item, @Nullable NBTTagCompound config) {
        MetaTileEntityMonitorScreen live = liveScreen();
        if (live != null) live.syncClientPlugin(item, config);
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
            boolean present = buf.readBoolean();
            ItemStack item = present ? buf.readItemStack() : ItemStack.EMPTY;
            NBTTagCompound config = present ? buf.readCompoundTag() : null;
            generation = token;
            available = present;
            syncClientPlugin(item, config);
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
                syncToClient(OPEN, out -> {
                    out.writeLong(token);
                    writeSnapshot(out, current, session);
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
