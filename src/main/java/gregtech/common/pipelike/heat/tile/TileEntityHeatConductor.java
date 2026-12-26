package gregtech.common.pipelike.heat.tile;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IHeatable;
import gregtech.api.heat.OverheatWarning;
import gregtech.api.metatileentity.IDataInfoProvider;
import gregtech.api.pipenet.block.material.TileEntityMaterialPipeBase;
import gregtech.api.unification.material.properties.HeatConductorProperties;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.TextFormattingUtil;
import gregtech.common.pipelike.heat.HeatConductorType;
import gregtech.common.pipelike.heat.net.HeatNet;
import gregtech.common.pipelike.heat.net.HeatNetHandler;
import gregtech.common.pipelike.heat.net.WorldHNet;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

import static gregtech.api.capability.GregtechDataCodes.CONDUCTOR_TEMPERATURE;

/**
 * 热导管道。
 * <p>
 * 管道不存储热量，温度完全由 {@link HeatNet} 广播决定（全网共享一个温度）。
 * 因此这里<b>不需要</b>给自己挂 {@code TaskScheduler} 任务：网络的过期与广播由
 * {@link HeatNet} 用"整个网络一个任务"的方式驱动。
 */
public class TileEntityHeatConductor extends TileEntityMaterialPipeBase<HeatConductorType, HeatConductorProperties>
        implements IDataInfoProvider {

    private final EnumMap<EnumFacing, HeatNetHandler> handlers = new EnumMap<>(EnumFacing.class);
    private final IHeatable clientCapability = IHeatable.DEFAULT;
    private HeatNetHandler defaultHandler;
    private WeakReference<HeatNet> currentHeatNet = new WeakReference<>(null);
    private int temperature = HeatNet.AMBIENT_TEMPERATURE;
    private final OverheatWarning overheatWarning = new OverheatWarning();
    private HeatConductorProperties operatingProperties;

    @Override
    public HeatConductorProperties getNodeData() {
        if (operatingProperties == null) operatingProperties = getPipeBlock().createProperties(this);
        return operatingProperties;
    }

    public OverheatWarning getOverheatWarning() {
        return overheatWarning;
    }

    @Override
    public Class<HeatConductorType> getPipeTypeClass() {
        return HeatConductorType.class;
    }

    @Override
    public boolean supportsTicking() {
        return false;
    }

    private void initHandlers() {
        HeatNet net = getHeatNet();
        if (net == null) {
            return;
        }
        for (EnumFacing facing : EnumFacing.VALUES) {
            handlers.put(facing, new HeatNetHandler(net, this, facing));
        }
        defaultHandler = new HeatNetHandler(net, this, null);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        operatingProperties = null;
        if (world != null && !world.isRemote && !TaskScheduler.isPreviewWorld(world.getClass())) {
            // 区块重新加载时把网络当前温度捡回来
            syncNetworkTemperature();
        }
    }

    /**
     * 把管道温度对齐到网络温度
     */
    private void syncNetworkTemperature() {
        HeatNet net = getHeatNet();
        if (net != null) {
            net.refreshProperties(getPos(), getNodeData());
            setTemperature(net.getNetworkTemperature());
        }
    }

    public int getDefaultTemp() {
        return HeatTransferMath.AMBIENT_TEMPERATURE;
    }

    public int getTemperature() {
        return temperature;
    }

    // ===== 吞吐额度 =====
    // 热传导率是"这根管子每 tick 能过多少热"，是管子整体的属性，
    // 不能因为接了 6 个面就变成 6 倍。所以额度记在 TileEntity 上，同一个 tick 内所有面共用。

    private double transferBudgetUsed;
    private long transferBudgetTick = -1L;
    private final HeatNetHandler.Telemetry heatTelemetry = new HeatNetHandler.Telemetry();

    /** Server-thread view. Sample world time T at server tick END, or T - 1 during the next tick. */
    public HeatNetHandler.Telemetry getHeatTelemetry() {
        return heatTelemetry;
    }

    /**
     * 本 tick 这根管子还能通过多少热量（HU）。额度在每个世界 tick 开始时重置。
     */
    public long getRemainingTransferBudget() {
        return (long) remainingTransferHu();
    }

    public double remainingTransferHu() {
        World world = getWorld();
        if (world == null) return 0L;
        long now = world.getTotalWorldTime();
        if (now != transferBudgetTick) {
            transferBudgetTick = now;
            transferBudgetUsed = 0L;
        }
        return Math.max(0, getNodeData().getHeatTransfer() - transferBudgetUsed);
    }

    /** 记下本 tick 实际通过的热量。 */
    public void consumeTransferBudget(long amount) {
        if (amount > 0) consumeTransferHu(amount);
    }

    public void consumeTransferHu(double amount) {
        if (!(amount >= 0) || amount > Math.nextUp(remainingTransferHu())) {
            throw new IllegalStateException("Heat transfer exceeded pipe budget at " + pos);
        }
        transferBudgetUsed += amount;
    }

    public void setTemperature(int temperature) {
        int normalized = HeatTransferMath.clampOperatingTemperature(Math.max(getDefaultTemp(), temperature),
                getNodeData().getMaxTemperature());
        if (this.temperature == normalized) return;
        boolean lightChanged = applyTemperature(normalized);
        if (world != null && !world.isRemote) {
            if (lightChanged || normalized == getDefaultTemp()) {
                writeCustomData(CONDUCTOR_TEMPERATURE, buf -> buf.writeVarInt(normalized));
            }
            markDirty();
        }
    }

    private boolean applyTemperature(int temperature) {
        boolean lightChanged = HeatTransferMath.computeLightValue(this.temperature) !=
                HeatTransferMath.computeLightValue(temperature);
        this.temperature = temperature;
        if (lightChanged && world != null) world.checkLight(pos);
        return lightChanged;
    }

    @Nullable
    @Override
    public <T> T getCapabilityInternal(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == GregtechCapabilities.CAPABILITY_HEAT_CONTAINER) {
            if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass()))
                return GregtechCapabilities.CAPABILITY_HEAT_CONTAINER.cast(clientCapability);
            if (handlers.isEmpty())
                initHandlers();
            checkNetwork();
            return GregtechCapabilities.CAPABILITY_HEAT_CONTAINER.cast(handlers.getOrDefault(facing, defaultHandler));
        }
        return super.getCapabilityInternal(capability, facing);
    }

    public void checkNetwork() {
        if (defaultHandler != null) {
            HeatNet current = getHeatNet();
            if (defaultHandler.getNet() != current) {
                defaultHandler.updateNetwork(current);
                for (HeatNetHandler handler : handlers.values()) {
                    handler.updateNetwork(current);
                }
                // 网络变化时同步温度
                syncNetworkTemperature();
            }
        }
    }

    private HeatNet getHeatNet() {
        if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass()))
            return null;
        HeatNet currentHeatNet = this.currentHeatNet.get();
        if (currentHeatNet != null && currentHeatNet.isValid() &&
                currentHeatNet.containsNode(getPos()))
            return currentHeatNet;
        WorldHNet worldHNet = WorldHNet.getWorldHNet(getWorld());
        currentHeatNet = worldHNet.getNetFromPos(getPos());
        if (currentHeatNet != null) {
            this.currentHeatNet = new WeakReference<>(currentHeatNet);
        }
        return currentHeatNet;
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        this.handlers.clear();
        this.currentHeatNet.clear();
    }

    @Override
    public int getDefaultPaintingColor() {
        return 0x404040;
    }

    @Override
    public void receiveCustomData(int discriminator, PacketBuffer buf) {
        if (discriminator == CONDUCTOR_TEMPERATURE) {
            applyTemperature(buf.readVarInt());
        } else {
            super.receiveCustomData(discriminator, buf);
        }
    }

    @NotNull
    @Override
    public NBTTagCompound writeToNBT(@NotNull NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger("Temp", temperature);
        return compound;
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound compound) {
        super.readFromNBT(compound);
        operatingProperties = null;
        // 缺键时 getInteger 会给出 0，那不是环境温度
        temperature = compound.hasKey("Temp") ? compound.getInteger("Temp") : HeatNet.AMBIENT_TEMPERATURE;
    }

    @NotNull
    @Override
    public List<ITextComponent> getDataInfo() {
        List<ITextComponent> list = new ArrayList<>();
        list.add(new TextComponentTranslation("behavior.tricorder.temperature",
                new TextComponentTranslation(TextFormattingUtil.formatNumbers(this.getTemperature()) + "K")
                        .setStyle(new Style().setColor(TextFormatting.RED))));
        list.add(new TextComponentTranslation("behavior.tricorder.max_temperature",
                new TextComponentTranslation(
                        TextFormattingUtil.formatNumbers(this.getNodeData().getMaxTemperature()) + "K")
                        .setStyle(new Style().setColor(TextFormatting.YELLOW))));
        return list;
    }
}
