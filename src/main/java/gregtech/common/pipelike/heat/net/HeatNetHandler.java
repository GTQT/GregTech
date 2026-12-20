package gregtech.common.pipelike.heat.net;

import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.RecipeFailureCode;
import gregtech.api.heat.IThermalEndpoint;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.common.pipelike.heat.tile.HeatTransferMath;
import gregtech.common.pipelike.heat.tile.TileEntityHeatConductor;

import net.minecraft.util.EnumFacing;
import net.minecraft.world.World;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Set;

/**
 * 管道某一面暴露出去的 {@link IHeatable}。
 * <p>
 * 管道只搬运热量、不存储热量，所以这里的"容量"语义是 <b>0</b>：吞吐上限由管道材料的
 * {@link gregtech.api.unification.material.properties.HeatConductorProperties#getHeatTransfer()} 决定，
 * 通过 {@link #transferHeat} 内部限流体现，而不是通过 {@code getHeatCapacity()}。
 */
public class HeatNetHandler implements IHeatable {

    private HeatNet net;
    private RecipeFailureCode lastTransferFailure = RecipeFailureCode.NONE;
    private final OverheatWarning overheatWarning = new OverheatWarning();
    private int lastTransferOverheatLimit;
    private final TileEntityHeatConductor conductor;
    private final EnumFacing facing;

    public HeatNetHandler(HeatNet net, TileEntityHeatConductor conductor, EnumFacing facing) {
        this.net = Objects.requireNonNull(net);
        this.conductor = Objects.requireNonNull(conductor);
        this.facing = facing;
    }

    public HeatNet getNet() {
        return net;
    }

    public void updateNetwork(HeatNet net) {
        this.net = net;
    }

    /**
     * 接收上游热量并把它转交给网络里可达的端点。
     * <p>
     * 关键点：{@code heatToTransfer} 是<b>整次调用的总预算</b>，不是每个端点各拿一份。
     * 早期版本对每条路由都用同一个 {@code heatToTransfer} 去试，结果一台只有 100 HU 的机器
     * 能同时喂饱 50 个端点、凭空生成 4900 HU。现在每交付一份就从预算里扣掉源头实际消耗的部分。
     *
     * @param heatToTransfer   上游愿意给出的热量（源头实际要扣掉的量）
     * @param sourceTemperature 上游温度（K）
     * @return 管道从上游<b>实际取走</b>的热量（含沿途损耗）。
     *         这里必须返回"取走量"而不是"送达量"，否则损耗就没人买单了：
     *         调用方按返回值扣自己的库存，返回送达量等于把损耗算成凭空消失的免费热量。
     */
    @Override
    public long transferHeat(long heatToTransfer, int sourceTemperature) {
        lastTransferOverheatLimit = 0;
        HeatNet network = net;
        if (network == null || facing == null || heatToTransfer <= 0 || conductor.isInvalid()) return 0;
        World world = conductor.getWorld();
        if (world == null || world.isRemote) return 0;

        Set<TileEntityHeatConductor> segments = network.beginTransfer();
        if (segments == null) return 0;
        lastTransferFailure = RecipeFailureCode.NONE;
        int rejectedLimit = 0;
        long budget = heatToTransfer;
        long delivered = 0L;
        long consumed = 0L;
        try {
            long tick = world.getTotalWorldTime();
            for (HeatRoutePath path : network.getNetData(conductor.getPos())) {
                if (budget <= 0) break;
                if (path.getTargetPipe() == null || path.getTargetPipe().isInvalid()) continue;
                if (facing == path.getTargetFacing() &&
                        GTUtility.arePosEqual(conductor.getPos(), path.getTargetPipePos())) continue;

                if (!collectSegments(path, segments)) continue;
                IHeatable target = path.getHandler();
                if (target == null || !target.canAcceptHeat()) continue;

                TileEntityHeatConductor blocked = firstOverheatedSegment(path, sourceTemperature);
                if (blocked != null) {
                    rejectedLimit = blocked.getNodeData().getMaxTemperature();
                    lastTransferFailure = RecipeFailureCode.PIPE_TEMP_MISMATCH;
                    blocked.getOverheatWarning().record(sourceTemperature, rejectedLimit, tick, false);
                    continue;
                }
                long routeBudget = routeBudget(path, segments, budget);
                if (routeBudget <= 0) continue;

                int targetLimit = target.getMaxTemperature();
                if (targetLimit > 0 && sourceTemperature > targetLimit) {
                    rejectedLimit = targetLimit;
                    lastTransferFailure = RecipeFailureCode.PIPE_TEMP_MISMATCH;
                    if (target instanceof IThermalEndpoint endpoint) {
                        OverheatWarning warning = endpoint.getOverheatWarning();
                        if (warning != null) warning.record(sourceTemperature, targetLimit, tick, false);
                    }
                    continue;
                }

                float efficiency = path.getEfficiency();
                long offered = HeatTransferMath.computeOfferedHeat(routeBudget, efficiency);
                if (offered <= 0) continue;

                long accepted = target.transferHeat(offered, sourceTemperature);
                if (accepted < 0 || accepted > offered) {
                    GTLog.logger.error("Heat container {} returned {} HU from a {} HU pipe transfer at {}",
                            target.getClass().getName(), accepted, offered, path.getTargetPipePos());
                    accepted = Math.max(0L, Math.min(accepted, offered));
                }
                if (accepted == 0) continue;

                long spent = HeatTransferMath.computeSourceHeatConsumed(accepted, routeBudget, efficiency);

                for (TileEntityHeatConductor segment : segments) {
                    segment.consumeTransferBudget(spent);
                }
                budget -= spent;
                consumed += spent;
                delivered += accepted;
            }

            if (consumed > 0 && delivered > 0) {
                lastTransferFailure = RecipeFailureCode.NONE;
                network.addHeatInput(consumed);
                network.addHeatOutput(delivered);
                network.reportHeatSource(conductor.getPos(), sourceTemperature);
            }
            if (rejectedLimit > 0) overheatWarning.record(sourceTemperature, rejectedLimit, tick, true);
            lastTransferOverheatLimit = rejectedLimit;
            return consumed;
        } finally {
            network.endTransfer();
        }
    }

    private boolean collectSegments(HeatRoutePath path, Set<TileEntityHeatConductor> segments) {
        segments.clear();
        segments.add(conductor);
        for (TileEntityHeatConductor segment : path.getPath()) {
            if (segment == null || segment.isInvalid()) return false;
            segments.add(segment);
        }
        return true;
    }

    @Nullable
    private TileEntityHeatConductor firstOverheatedSegment(HeatRoutePath path, int sourceTemperature) {
        if (sourceTemperature > conductor.getNodeData().getMaxTemperature()) return conductor;
        for (TileEntityHeatConductor segment : path.getPath()) {
            if (segment != conductor && sourceTemperature > segment.getNodeData().getMaxTemperature()) return segment;
        }
        return null;
    }

    private long routeBudget(HeatRoutePath path, Set<TileEntityHeatConductor> segments, long budget) {
        long remaining = Math.min(budget, path.getMinHeatTransfer());
        for (TileEntityHeatConductor segment : segments) {
            remaining = Math.min(remaining, segment.getRemainingTransferBudget());
        }
        if (remaining <= 0) lastTransferFailure = RecipeFailureCode.PIPE_THROTTLED;
        return remaining;
    }

    @Override
    public int getLastTransferOverheatLimit() {
        return lastTransferOverheatLimit;
    }

    public OverheatWarning getOverheatWarning() {
        return overheatWarning;
    }

    @NotNull
    public RecipeFailureCode getLastTransferFailure() {
        return lastTransferFailure;
    }

    /** 管道不储能，所以恒为 0。 */
    @Override
    public long getHeatStored() {
        return 0;
    }

    /** 管道不储能，所以恒为 0（吞吐看材料属性，见 {@link #transferHeat}）。 */
    @Override
    public long getHeatCapacity() {
        return 0;
    }

    @Override
    public int getTemperature() {
        return net != null ? net.getNetworkTemperature() : conductor.getTemperature();
    }

    @Override
    public void setTemperature(int temperature) {
        // 管道温度由网络广播决定，这里只是让外部能够沿路径写入
        conductor.setTemperature(temperature);
    }

    @Override
    public int getMaxTemperature() {
        return conductor.getNodeData().getMaxTemperature();
    }

    @Override
    public void setMaxTemperature(int maxTemperature) {
        // 管道最大温度由材料决定，不能被外部设置
        GTLog.logger.warn(
                "Do not use setMaxTemperature() on HeatNetHandler! Pipe max temperature is determined by its material.");
    }

    @Override
    public boolean canAcceptHeat() {
        // 这里不能返回 temperature < maxTemperature —— 管道温度等于网络温度，
        // 一旦网络温度被热源顶到材料上限，管道就会开始拒收，热源 20 tick 后过期、
        // 网络降温、又能收热，形成周期性的"断续供热"。
        return true;
    }

    @Override
    public boolean canOutputHeat() {
        return true;
    }

    @Override
    public long changeHeat(long heatToAdd) {
        // 往管道里"存"热量没有意义，热量必须直接交给端点
        GTLog.logger.warn(
                "Do not use changeHeat() for heat conductors directly! Use transferHeat() for heat transfer between blocks.");
        return 0;
    }

    @Override
    public long getInputPerSec() {
        return net != null ? net.getLastHeatInputPerSec() : 0L;
    }

    @Override
    public long getOutputPerSec() {
        return net != null ? net.getLastHeatOutputPerSec() : 0L;
    }
}
