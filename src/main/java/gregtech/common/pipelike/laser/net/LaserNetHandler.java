package gregtech.common.pipelike.laser.net;

import gregtech.api.capability.ILaserContainer;
import gregtech.common.pipelike.laser.tile.TileEntityLaserPipe;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class LaserNetHandler implements ILaserContainer {

    private LaserPipeNet net;
    private final TileEntityLaserPipe pipe;
    private final EnumFacing facing;

    public LaserNetHandler(LaserPipeNet net, @NotNull TileEntityLaserPipe pipe, @Nullable EnumFacing facing) {
        this.net = net;
        this.pipe = pipe;
        this.facing = facing;
    }

    public void updateNetwork(LaserPipeNet net) {
        this.net = net;
    }

    /** 上次点亮全网的 tick，用于把 O(N) 的全网扫描限制到每 tick 一次。 */
    private long lastActivateTick = -1L;

    private void setPipesActive() {
        if (net == null) return;
        World world = pipe.getWorld();
        long now = world.getTotalWorldTime();
        // 点亮只是视觉效果：同一个 tick 里被多个消费端各扫一遍全网没有任何意义
        if (now == lastActivateTick) return;
        lastActivateTick = now;

        for (BlockPos pos : net.getAllNodes().keySet()) {
            // 必须先判区块是否加载：World#getTileEntity 对未加载区块的行为不适合这里
            if (!world.isBlockLoaded(pos)) continue;
            if (world.getTileEntity(pos) instanceof TileEntityLaserPipe laserPipe) {
                laserPipe.setActive(true, 100);
            }
        }
    }

    @Nullable
    private ILaserContainer getInnerContainer() {
        if (net == null || pipe == null || pipe.isInvalid() || facing == null) {
            return null;
        }

        LaserRoutePath data = net.getNetData(pipe.getPipePos(), facing);
        if (data == null) {
            return null;
        }

        return data.getHandler();
    }

    @Override
    public long acceptEnergyFromNetwork(EnumFacing side, long voltage, long amperage) {
        ILaserContainer handler = getInnerContainer();
        if (handler == null) return 0;
        setPipesActive();
        return handler.acceptEnergyFromNetwork(side, voltage, amperage);
    }

    @Override
    public boolean inputsEnergy(EnumFacing side) {
        ILaserContainer handler = getInnerContainer();
        if (handler == null) return false;
        return handler.inputsEnergy(side);
    }

    @Override
    public boolean outputsEnergy(EnumFacing side) {
        ILaserContainer handler = getInnerContainer();
        if (handler == null) return false;
        return handler.outputsEnergy(side);
    }

    @Override
    public long changeEnergy(long amount) {
        ILaserContainer handler = getInnerContainer();
        if (handler == null) return 0;
        setPipesActive();
        return handler.changeEnergy(amount);
    }

    @Override
    public long insertEnergy(long maxInsert) {
        if (maxInsert <= 0L) return 0L;
        ILaserContainer handler = getInnerContainer();
        if (handler == null) return 0L;
        long transferred = handler.insertEnergy(maxInsert);
        if (transferred > 0L) {
            setPipesActive();
        }
        return transferred;
    }

    @Override
    public long extractEnergy(long maxExtract) {
        if (maxExtract <= 0L) return 0L;
        ILaserContainer handler = getInnerContainer();
        if (handler == null) return 0L;
        long transferred = handler.extractEnergy(maxExtract);
        if (transferred > 0L) {
            setPipesActive();
        }
        return transferred;
    }

    @Override
    public long getEnergyStored() {
        ILaserContainer handler = getInnerContainer();
        if (handler == null) return 0;
        return handler.getEnergyStored();
    }

    @Override
    public long getEnergyCapacity() {
        ILaserContainer handler = getInnerContainer();
        if (handler == null) return 0;
        return handler.getEnergyCapacity();
    }

    @Override
    public long getInputAmperage() {
        return 0;
    }

    @Override
    public long getInputVoltage() {
        return 0;
    }

    public LaserPipeNet getNet() {
        return net;
    }

    @Override
    public boolean isOneProbeHidden() {
        return true;
    }
}
