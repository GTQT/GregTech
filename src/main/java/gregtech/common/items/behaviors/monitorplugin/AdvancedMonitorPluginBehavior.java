package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.items.behavior.MonitorPluginBaseBehavior;
import gregtech.api.items.behavior.ProxyHolderPluginBehavior;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.CommittedStructureGraph;
import gregtech.api.pattern.PieceRuntime;
import gregtech.api.pattern.PieceRuntimes;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.util.GTLog;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.client.renderer.monitor.AdvancedMonitorScene;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor;
import gregtech.common.mui.monitor.PluginEditor;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class AdvancedMonitorPluginBehavior extends ProxyHolderPluginBehavior {

    private static long nextRevision;
    private float scale = 0.6F;
    private int rotationPitch = 45;
    private int rotationYaw;
    private float spin;
    private boolean connect;
    private long revision;
    private long lastLifecycleGeneration = -1L;
    private long monitorGeneration;
    private long pluginGeneration;
    private StructureRuntime trackedRuntime;
    private MultiblockControllerBase controller;
    private MetaTileEntityCentralMonitor monitor;
    private CoverDigitalInterface proxy;
    Set<BlockPos> validPos;

    @SideOnly(Side.CLIENT)
    private AdvancedMonitorScene scene;
    private boolean sceneChanged;
    private boolean configChanged;

    public void setConfig(float scale, int rY, int rX, float spin, boolean connect) {
        if (this.scale == scale && this.rotationPitch == rY && this.rotationYaw == rX && this.spin == spin &&
                this.connect == connect)
            return;
        if (!MonitorPluginMath.isValidAdvancedConfig(scale, rY, rX, spin))
            return;
        this.scale = scale;
        this.rotationPitch = rY;
        this.rotationYaw = rX;
        this.spin = spin;
        this.connect = connect;
        configChanged = true;
        if (screen != null && screen.getWorld() != null && !screen.getWorld().isRemote) {
            writePluginData(GregtechDataCodes.UPDATE_PLUGIN_CONFIG, buffer -> {
                buffer.writeFloat(scale);
                buffer.writeVarInt(rY);
                buffer.writeVarInt(rX);
                buffer.writeFloat(spin);
                buffer.writeBoolean(connect);
            });
            markAsDirty();
        }
    }

    @Override
    public void buildConfig(PluginEditor editor) {
        editor.slider(0, "monitor.gui.zoom", 0.3, 2, 0.1, () -> scale,
                value -> setConfig((float) value, rotationPitch, rotationYaw, spin, connect));
        editor.slider(1, "monitor.gui.pitch", 0, 360, 1, () -> rotationPitch,
                value -> setConfig(scale, (int) value, rotationYaw, spin, connect));
        editor.slider(2, "monitor.gui.yaw", -90, 90, 1, () -> rotationYaw,
                value -> setConfig(scale, rotationPitch, (int) value, spin, connect));
        editor.slider(3, "monitor.gui.spin", 0, 2, 0.1, () -> spin,
                value -> setConfig(scale, rotationPitch, rotationYaw, (float) value, connect));
        editor.toggle(4, "monitor.gui.connect", () -> connect,
                value -> setConfig(scale, rotationPitch, rotationYaw, spin, value));
    }

    @Override
    public void applyConfig(int field, PacketBuffer buf) {
        if (field == 4) {
            if (buf.readableBytes() != 1) return;
            int value = buf.readUnsignedByte();
            if (value <= 1) setConfig(scale, rotationPitch, rotationYaw, spin, value == 1);
            return;
        }
        if (buf.readableBytes() != Float.BYTES) return;
        float value = buf.readFloat();
        if (!Float.isFinite(value) || ((field == 1 || field == 2) && value != (int) value)) return;
        switch (field) {
            case 0 -> setConfig(value, rotationPitch, rotationYaw, spin, connect);
            case 1 -> setConfig(scale, (int) value, rotationYaw, spin, connect);
            case 2 -> setConfig(scale, rotationPitch, (int) value, spin, connect);
            case 3 -> setConfig(scale, rotationPitch, rotationYaw, value, connect);
        }
    }

    @Override
    public void update() {
        super.update();
        if (screen == null || screen.getWorld() == null) return;
        if (screen.getWorld().isRemote) {
            updateScene();
        } else if (screen.getOffsetTimer() % 20 == 0) {
            refreshPositions();
        }
    }

    @Override
    protected void onHolderChanged(IGregTechTileEntity lastHolder) {
        if (screen != null && screen.getWorld() != null && !screen.getWorld().isRemote) {
            clearPositions();
        }
    }

    private void clearPositions() {
        trackedRuntime = null;
        controller = null;
        monitor = null;
        proxy = null;
        lastLifecycleGeneration = -1L;
        revision = 0;
        if (validPos == null) return;
        validPos = null;
        writePluginData(GregtechDataCodes.UPDATE_ADVANCED_VALID_POS, this::writePositions);
    }

    private void refreshPositions() {
        World world = screen.getWorld();
        if (screen.plugin != this || !screen.isValid() || screen.mode != CoverDigitalInterface.MODE.PROXY ||
                !(screen.peekActiveController() instanceof MetaTileEntityCentralMonitor currentMonitor) ||
                screen.coverPos == null || !currentMonitor.hasMonitorCover(screen.coverPos) ||
                !ChunkUnloadChecks.isBlockActiveAndLoaded(world, screen.coverPos.getPos()) ||
                holder == null || holder != screen.getHolderFromPos(screen.coverPos.getPos()) ||
                !(holder.getMetaTileEntity() instanceof MultiblockControllerBase current) ||
                current.getHolder() != holder || !current.isValid() || !current.isStructureFormed()) {
            clearPositions();
            return;
        }
        CoverDigitalInterface cover = screen.getCoverFromPosSide(screen.coverPos);
        if (cover == null || !cover.isProxy() || cover.getCoveredTE() != holder ||
                cover.getCoveredFacing() != screen.coverPos.getFacing()) {
            clearPositions();
            return;
        }
        StructureRuntime runtime = current.getStructureRuntime();
        long generation = runtime == null ? -1L : runtime.getLifecycleGeneration();
        boolean same = runtime == trackedRuntime && current == controller && monitor == currentMonitor &&
                proxy == cover && monitorGeneration == currentMonitor.getScreenGeneration() &&
                pluginGeneration == screen.getPluginGeneration();
        if (!shouldRefreshFormedPositions(same, generation, lastLifecycleGeneration)) return;
        Set<BlockPos> positions = getCommittedFormedPositions(current);
        if (positions.isEmpty()) {
            clearPositions();
            return;
        }
        trackedRuntime = runtime;
        controller = current;
        monitor = currentMonitor;
        proxy = cover;
        monitorGeneration = currentMonitor.getScreenGeneration();
        pluginGeneration = screen.getPluginGeneration();
        lastLifecycleGeneration = generation;
        validPos = positions;
        revision = ++nextRevision;
        writePluginData(GregtechDataCodes.UPDATE_ADVANCED_VALID_POS, this::writePositions);
    }

    private Set<BlockPos> getCommittedFormedPositions(MultiblockControllerBase controller) {
        StructureRuntime runtime = controller.getStructureRuntime();
        if (runtime == null) {
            return Collections.emptySet();
        }
        CommittedStructureGraph graph = runtime.getLifecycleState().getCommittedGraph();
        if (graph == null) {
            PieceRuntimes runtimes = controller.getPieceRuntimes();
            if (runtimes == null) {
                return Collections.emptySet();
            }
            Set<BlockPos> positions = new HashSet<>();
            for (PieceRuntime pieceRuntime : runtimes.getAll()) {
                for (long pos : pieceRuntime.getPositions()) {
                    positions.add(BlockPos.fromLong(pos));
                }
            }
            return positions;
        }
        Set<BlockPos> positions = new HashSet<>();
        for (long pos : graph.getPositionIndex().getAllFormedPositions()) {
            positions.add(BlockPos.fromLong(pos));
        }
        return positions;
    }

    @Override
    public void writeInitialSyncData(PacketBuffer buf) {
        super.writeInitialSyncData(buf);
        writePositions(buf);
    }

    private void writePositions(PacketBuffer buf) {
        buf.writeVarInt(validPos == null ? 0 : validPos.size());
        if (validPos == null || validPos.isEmpty()) return;
        buf.writeLong(revision);
        for (BlockPos pos : validPos) buf.writeBlockPos(pos);
    }

    @Override
    public void receiveInitialSyncData(PacketBuffer buf) {
        loadValidPos(buf);
    }

    @Override
    public void writeToNBT(NBTTagCompound data) {
        super.writeToNBT(data);
        data.setFloat("scale", this.scale);
        data.setInteger("rY", this.rotationPitch);
        data.setInteger("rX", this.rotationYaw);
        data.setFloat("spin", this.spin);
        data.setBoolean("connect", this.connect);
    }

    @Override
    public void readFromNBT(NBTTagCompound data) {
        super.readFromNBT(data);
        this.scale = data.hasKey("scale") ? MonitorPluginMath.sanitizeScale(data.getFloat("scale"), 0.6f) : 0.6f;
        this.rotationPitch = data.hasKey("rY") ? MathHelper.clamp(data.getInteger("rY"), 0, 360) : 45;
        this.rotationYaw = data.hasKey("rX") ? MathHelper.clamp(data.getInteger("rX"), -90, 90) : 0;
        this.spin = data.hasKey("spin") ? MonitorPluginMath.sanitizeSpin(data.getFloat("spin"), 0f) : 0f;
        this.connect = data.hasKey("connect") && data.getBoolean("connect");
        configChanged = true;
    }

    @Override
    public void readPluginData(int id, PacketBuffer buf) {
        if (id == GregtechDataCodes.UPDATE_ADVANCED_VALID_POS) {
            loadValidPos(buf);
        } else if (id == GregtechDataCodes.UPDATE_PLUGIN_CONFIG) {
            float newScale = buf.readFloat();
            int newPitch = buf.readVarInt();
            int newYaw = buf.readVarInt();
            float newSpin = buf.readFloat();
            boolean newConnect = buf.readBoolean();
            if (!MonitorPluginMath.isValidAdvancedConfig(newScale, newPitch, newYaw, newSpin)) {
                GTLog.logger.error("Rejected invalid advanced monitor plugin config: scale={}, rY={}, rX={}, spin={}",
                        newScale, newPitch, newYaw, newSpin);
                return;
            }
            this.scale = newScale;
            this.rotationPitch = newPitch;
            this.rotationYaw = newYaw;
            this.spin = newSpin;
            this.connect = newConnect;
            configChanged = true;
        }
    }

    private void loadValidPos(PacketBuffer buf) {
        sceneChanged = true;
        revision = 0;
        validPos = null;
        int size = buf.readVarInt();
        if (size == 0) return;
        if (!MonitorPluginMath.isValidPacketArrayLength(size, buf.readableBytes() - Long.BYTES, Long.BYTES)) {
            GTLog.logger.error("Rejected invalid advanced monitor validPos count {} ({} bytes readable)",
                    size, buf.readableBytes());
            return;
        }
        revision = buf.readLong();
        validPos = new HashSet<>(size);
        for (int i = 0; i < size; i++) validPos.add(buf.readBlockPos());
    }

    static boolean shouldRefreshFormedPositions(boolean isValid, long generation, long lastLifecycleGeneration) {
        return !isValid || generation != lastLifecycleGeneration;
    }

    static boolean canModifyInteraction(boolean spectator, boolean targetModifiable, boolean screenModifiable) {
        return !spectator && targetModifiable && screenModifiable;
    }

    @Override
    public void readPluginAction(EntityPlayerMP player, int id, PacketBuffer buf) {
        if (id != GregtechDataCodes.ACTION_PLUGIN_CONFIG || buf.readableBytes() != 2 * Long.BYTES ||
                player == null || player.isSpectator() || !player.isEntityAlive() ||
                player.openContainer != player.inventoryContainer || screen == null ||
                screen.getWorld() != player.world || !screen.isMonitorPowered() || !screen.canEditScreen(player)) return;
        screen.refreshPlugin();
        if (screen == null || screen.plugin != this) return;
        long expected = buf.readLong();
        BlockPos pos = buf.readBlockPos();
        if (expected != revision || validPos == null || !validPos.contains(pos)) return;
        refreshPositions();
        if (revision != expected || controller == null || !getCommittedFormedPositions(controller).contains(pos) ||
                !ChunkUnloadChecks.isBlockActiveAndLoaded(player.world, pos) ||
                !player.getServerWorld().getPlayerChunkMap().isPlayerWatchingChunk(player,
                        pos.getX() >> 4, pos.getZ() >> 4)) return;
        IGregTechTileEntity member = screen.getHolderFromPos(pos);
        MetaTileEntity target = member == null ? null : member.getMetaTileEntity();
        if (target == null || target.getHolder() != member || !target.isValid() || !target.usesMui2() ||
                !canModifyInteraction(player.isSpectator(), modifiable(player, target), screen.canBeModifiedBy(player)) ||
                !modifiable(player, controller)) return;
        if (screen.traceMonitorHit(player) != null) target.tryOpenMachineUI(player);
    }

    private static boolean modifiable(EntityPlayerMP player, MetaTileEntity machine) {
        return machine.canBeModifiedBy(player) && player.world.isBlockModifiable(player, machine.getPos()) &&
                player.canPlayerEdit(machine.getPos(), machine.getFrontFacing(), player.getHeldItemMainhand());
    }

    @Override
    public boolean onClickLogic(EntityPlayer playerIn, EnumHand hand, EnumFacing facing, boolean isRight, double x,
                                double y) {
        if (isRight && screen != null && screen.getWorld().isRemote) clickScene(x, y);
        return true;
    }

    @SideOnly(Side.CLIENT)
    private void clickScene(double x, double y) {
        if (scene == null || sceneChanged || configChanged) return;
        BlockPos pos = scene.hit(x, y);
        if (pos != null) {
            writePluginAction(GregtechDataCodes.ACTION_PLUGIN_CONFIG, buf -> {
                buf.writeLong(revision);
                buf.writeBlockPos(pos);
            });
        }
    }

    @Override
    public MonitorPluginBaseBehavior createPlugin() {
        return new AdvancedMonitorPluginBehavior();
    }

    @SideOnly(Side.CLIENT)
    private void updateScene() {
        if (sceneChanged) releaseClientResources();
        if (scene == null) return;
        configureScene();
        scene.tick();
    }

    @SideOnly(Side.CLIENT)
    private void configureScene() {
        if (configChanged) {
            scene.configure(scale, rotationPitch, rotationYaw, spin, connect);
            configChanged = false;
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void releaseClientResources() {
        if (scene != null) scene.close();
        scene = null;
        sceneChanged = false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderPlugin(float partialTicks, RayTraceResult rayTraceResult) {
        if (sceneChanged) releaseClientResources();
        if (validPos == null || validPos.isEmpty() || screen == null || screen.getWorld() == null) return;
        if (scene == null) {
            scene = new AdvancedMonitorScene(screen, validPos);
            configChanged = true;
        }
        configureScene();
        scene.render(rayTraceResult);
    }
}
