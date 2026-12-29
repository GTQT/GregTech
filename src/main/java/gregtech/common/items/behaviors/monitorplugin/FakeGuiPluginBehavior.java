package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.items.behavior.ProxyHolderPluginBehavior;
import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTLog;
import gregtech.client.renderer.monitor.MonitorViewRenderer;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;
import gregtech.common.mui.monitor.PluginEditor;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.Nullable;

public class FakeGuiPluginBehavior extends ProxyHolderPluginBehavior {

    private int partIndex;
    private MonitorViewProvider provider;
    private MonitorView view = MonitorView.unavailable(0);

    @Override
    public MonitorPluginBaseBehavior createPlugin() {
        return new FakeGuiPluginBehavior();
    }

    @Override
    public void buildConfig(PluginEditor editor) {
        editor.part(() -> partIndex, this::setConfig);
    }

    @Override
    public void applyConfig(int field, PacketBuffer buf) {
        if (field == 0 && buf.readableBytes() == Integer.BYTES) setConfig(buf.readInt());
    }

    public void setConfig(int partIndex) {
        if (this.partIndex == partIndex || partIndex < 0) return;
        this.partIndex = partIndex;
        if (provider != null) {
            provider.invalidate();
            publish();
        }
        markAsDirty();
    }

    @Override
    public void writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setInteger("part", partIndex);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        partIndex = Math.max(0, data.getInteger("part"));
    }

    @Override
    public void onMonitorValid(MetaTileEntityMonitorScreen screen, boolean valid) {
        super.onMonitorValid(screen, valid);
        provider = null;
        view = MonitorView.unavailable(0);
    }

    @Override
    public void onHolderChanged(IGregTechTileEntity lastHolder) {
        if (provider != null) provider.invalidate();
    }

    @Nullable
    public BlockPos getDisplayedPos() {
        return view.pos;
    }

    private void bindProvider() {
        if (provider == null && screen != null && screen.getWorld() != null && !screen.getWorld().isRemote) {
            provider = new MonitorViewProvider();
        }
    }

    @Override
    public void update() {
        super.update();
        bindProvider();
        if (provider != null && screen.getOffsetTimer() % 5 == 0) publish();
    }

    private void publish() {
        MonitorView current = provider.capture(this, partIndex);
        MonitorView previous = view;
        if (current.changes(previous) == 0) return;
        view = current;
        writePluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, buf -> {
            buf.writeVarInt(partIndex);
            current.write(buf, previous);
        });
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        buf.writeVarInt(partIndex);
        bindProvider();
        MonitorView snapshot = provider == null ? view : provider.capture(this, partIndex);
        // Deltas are relative to the last broadcast, including for a watcher joining between ticks.
        (snapshot.revision == view.revision ? view : snapshot).write(buf, null);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        int index = buf.readVarInt();
        MonitorView incoming = MonitorView.read(buf, view);
        if (incoming != view) {
            partIndex = Math.max(0, index);
            view = incoming;
        }
    }

    @Override
    public void readPluginData(int id, PacketBuffer buf) {
        if (id == GregtechDataCodes.UPDATE_PLUGIN_CONFIG) receiveInitialSyncData(buf);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderPlugin(float partialTicks, RayTraceResult rayTraceResult) {
        if (screen.mode == CoverDigitalInterface.MODE.PROXY) {
            MonitorViewRenderer.draw(view, screen.checkLookingAt(rayTraceResult));
        }
    }

    @Override
    public boolean onClickLogic(EntityPlayer player, EnumHand hand, EnumFacing facing, boolean right, double x,
                                double y) {
        if (screen.mode != CoverDigitalInterface.MODE.PROXY ||
                ToolHelper.isTool(player.getHeldItemMainhand(), ToolClasses.SCREWDRIVER)) return false;
        if (player.world.isRemote) {
            MonitorView.Action action = view.hit(player.isSneaking(), right, x, y);
            if (action != null) {
                long revision = view.revision;
                writePluginAction(GregtechDataCodes.ACTION_PLUGIN_CONFIG, buf -> {
                    buf.writeLong(revision);
                    buf.writeByte(action.ordinal());
                });
            }
        }
        return true;
    }

    @Override
    public void readPluginAction(EntityPlayerMP player, int id, PacketBuffer buf) {
        if (id != GregtechDataCodes.ACTION_PLUGIN_CONFIG || provider == null) return;
        screen.refreshPlugin();
        if (screen == null || screen.plugin != this) return;
        if (buf.readableBytes() != Long.BYTES + 1) {
            GTLog.logger.error("Rejected malformed monitor action at {}", screen.getPos());
            return;
        }
        long revision = buf.readLong();
        MonitorView.Action action = MonitorView.Action.fromWire(buf.readUnsignedByte());
        if (action == null) {
            GTLog.logger.error("Unknown monitor action at {}", screen.getPos());
        } else if (provider.execute(this, partIndex, player, revision, action)) {
            publish();
        }
    }
}
