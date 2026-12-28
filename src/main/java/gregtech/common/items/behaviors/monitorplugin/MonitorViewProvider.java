package gregtech.common.items.behaviors.monitorplugin;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IWorkable;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.pattern.StructureRuntime;
import gregtech.api.util.FacingPos;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.common.covers.CoverDigitalInterface;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityCentralMonitor;
import gregtech.common.metatileentities.multi.electric.centralmonitor.MetaTileEntityMonitorScreen;
import gregtech.core.network.packets.ServerPacketTargetHelper;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

final class MonitorViewProvider {

    private static long nextRevision;

    private long revision;
    private long pluginGeneration;
    private long generation;
    private long monitorGeneration;
    private StructureRuntime runtime;
    private StructureRuntime monitorRuntime;
    private CoverDigitalInterface proxy;
    private MetaTileEntity host;
    private MetaTileEntity target;
    private IGregTechTileEntity hostHolder;
    private IGregTechTileEntity targetHolder;
    private int part;
    private String title;
    private boolean available;
    private boolean canOpen;
    private boolean canControl;
    private boolean working;
    private IControllable control;

    @Nullable
    static <T> T select(T host, int part, boolean formed, List<T> parts, Function<T, BlockPos> position) {
        if (part == 0) return host;
        if (!formed || part < 0 || part > parts.size()) return null;
        parts.sort(Comparator.comparing(position,
                Comparator.comparingInt(BlockPos::hashCode).thenComparingLong(BlockPos::toLong)));
        return parts.get(part - 1);
    }

    @Nullable
    private static MetaTileEntity resolve(MetaTileEntity host, StructureRuntime runtime, int part) {
        boolean formed = runtime != null && runtime.getLifecycleState().isFormed();
        List<MetaTileEntity> machines = new ArrayList<>();
        if (formed && part > 0) {
            for (IMultiblockPart member : runtime.getLifecycleState().getParts()) {
                if (member instanceof MetaTileEntity machine) {
                    if (machine.getPos() == null) return null;
                    machines.add(machine);
                }
            }
        }
        return select(host, part, formed, machines, MetaTileEntity::getPos);
    }

    void invalidate() {
        host = target = null;
        hostHolder = targetHolder = null;
        proxy = null;
        runtime = monitorRuntime = null;
        control = null;
        available = false;
        revision = ++nextRevision;
    }

    private static boolean loaded(World world, MetaTileEntity machine, IGregTechTileEntity holder) {
        return machine != null && holder != null && machine.getWorld() == world && machine.getHolder() == holder &&
                machine.isValid() && ChunkUnloadChecks.isBlockActiveAndLoaded(world, machine.getPos()) &&
                world.getTileEntity(machine.getPos()) == holder;
    }

    private boolean bind(FakeGuiPluginBehavior plugin, int index) {
        MetaTileEntityMonitorScreen screen = plugin.getScreen();
        if (screen == null || screen.plugin != plugin || screen.mode != CoverDigitalInterface.MODE.PROXY ||
                !(screen.peekActiveController() instanceof MetaTileEntityCentralMonitor monitor) ||
                !monitor.isActive()) return false;
        World world = screen.getWorld();
        FacingPos key = screen.coverPos;
        if (world == null || world.isRemote || !loaded(world, screen, screen.getHolder()) ||
                key == null || !monitor.hasMonitorCover(key) ||
                !ChunkUnloadChecks.isBlockActiveAndLoaded(world, key.getPos())) return false;
        CoverDigitalInterface cover = screen.getCoverFromPosSide(key);
        IGregTechTileEntity holder = screen.getHolderFromPos(key.getPos());
        if (cover == null || !cover.isProxy() || holder == null || holder != plugin.getHolder() ||
                cover.getCoveredTE() != holder || cover.getCoveredFacing() != key.getFacing()) return false;
        MetaTileEntity machine = holder.getMetaTileEntity();
        if (!loaded(world, machine, holder)) return false;
        StructureRuntime structure = machine instanceof MultiblockControllerBase multi ?
                multi.getStructureRuntime() : null;
        long current = structure == null ? 0 : structure.getLifecycleGeneration();
        StructureRuntime monitorStructure = monitor.getStructureRuntime();
        if (monitorStructure == null) return false;
        long currentMonitor = monitorStructure.getLifecycleGeneration();
        if (host != machine || hostHolder != holder || proxy != cover || runtime != structure ||
                generation != current || pluginGeneration != screen.getPluginGeneration() || part != index ||
                monitorRuntime != monitorStructure || monitorGeneration != currentMonitor) {
            host = machine;
            hostHolder = holder;
            proxy = cover;
            part = index;
            runtime = structure;
            generation = current;
            monitorRuntime = monitorStructure;
            monitorGeneration = currentMonitor;
            pluginGeneration = screen.getPluginGeneration();
            target = resolve(host, runtime, index);
            targetHolder = target == null ? null : target.getHolder();
            title = target == null ? "" : target.getMetaFullName();
            revision = ++nextRevision;
        }
        return true;
    }

    MonitorView capture(FakeGuiPluginBehavior plugin, int index) {
        if (!bind(plugin, index)) {
            if (host != null || revision == 0) invalidate();
            return MonitorView.unavailable(revision);
        }
        if (!loaded(host.getWorld(), target, targetHolder)) {
            if (available) invalidate();
            return MonitorView.unavailable(revision);
        }

        boolean openable = target.usesMui2() && target.hasMachineUI();
        IWorkable work = target instanceof IWorkable directWork ? directWork :
                target.getCapability(GregtechTileCapabilities.CAPABILITY_WORKABLE, null);
        control = target instanceof IControllable directControl ? directControl :
                target.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null);
        if (control == null) control = work;
        IEnergyContainer power = target.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null);
        if (power == null && target instanceof RecipeMapMultiblockController multi && multi.isStructureFormed()) {
            power = multi.getEnergyContainer();
        }
        boolean supported = openable || control != null || power != null;
        boolean enabled = control != null && control.isWorkingEnabled();
        if (available != supported || canOpen != openable || canControl != (control != null) || working != enabled) {
            available = supported;
            canOpen = openable;
            canControl = control != null;
            working = enabled;
            revision = ++nextRevision;
        }
        if (!supported) return MonitorView.unavailable(revision);
        return MonitorView.machine(revision, target.getPos(), title, openable,
                work == null ? target.isActive() : work.isActive() && enabled, canControl, working,
                work == null ? 0 : work.getProgress(), work == null ? 0 : work.getMaxProgress(),
                power == null ? 0 : power.getEnergyStored(), power == null ? 0 : power.getEnergyCapacity());
    }

    private static boolean modifiable(EntityPlayerMP player, MetaTileEntity machine) {
        return machine.canBeModifiedBy(player) && player.world.isBlockModifiable(player, machine.getPos()) &&
                player.canPlayerEdit(machine.getPos(), machine.getFrontFacing(), player.getHeldItemMainhand());
    }

    boolean execute(FakeGuiPluginBehavior plugin, int index, EntityPlayerMP player, long expected,
                    MonitorView.Action requested) {
        MetaTileEntityMonitorScreen screen = plugin.getScreen();
        if (player == null || screen == null || player.world != screen.getWorld() || !player.isEntityAlive() ||
                player.openContainer != player.inventoryContainer || player.isSpectator()) return false;
        MonitorView view = capture(plugin, index);
        if (!view.available() || view.revision != expected) return false;
        boolean inReach = ServerPacketTargetHelper.inReach(player.dimension, screen.getWorld().provider.getDimension(),
                player.getDistanceSqToCenter(screen.getPos()), ServerPacketTargetHelper.monitorReach(screen.scale));
        if (!inReach) return false;
        double[] hit = screen.traceMonitorHit(player);
        if (hit == null || !view.accepts(expected, requested, view.hit(player.isSneaking(), true, hit[0], hit[1]),
                player.isSpectator(), inReach, screen.canEditScreen(player) && screen.canBeModifiedBy(player),
                modifiable(player, host), modifiable(player, target))) return false;
        if (requested == MonitorView.Action.OPEN) {
            BlockPos pos = target.getPos();
            if (!player.getServerWorld().getPlayerChunkMap().isPlayerWatchingChunk(player,
                    pos.getX() >> 4, pos.getZ() >> 4)) return false;
            return target.tryOpenMachineUI(player);
        }
        control.setWorkingEnabled(requested == MonitorView.Action.ENABLE);
        target.markDirty();
        return true;
    }
}
