package gregtech.common.pipelike.cable.tile;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.metatileentity.IDataInfoProvider;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.api.pipenet.block.material.TileEntityMaterialPipeBase;
import gregtech.api.unification.material.properties.WireProperties;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.TextFormattingUtil;
import gregtech.client.particle.GTOverheatParticle;
import gregtech.client.particle.GTParticleManager;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.pipelike.cable.BlockCable;
import gregtech.common.pipelike.cable.Insulation;
import gregtech.common.pipelike.cable.net.EnergyNet;
import gregtech.common.pipelike.cable.net.EnergyNetHandler;
import gregtech.common.pipelike.cable.net.WorldENet;

import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.vec.Cuboid6;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

import static gregtech.api.capability.GregtechDataCodes.CABLE_TEMPERATURE;
import static gregtech.api.capability.GregtechDataCodes.UPDATE_CONNECTIONS;

public class TileEntityCable extends TileEntityMaterialPipeBase<Insulation, WireProperties>
                             implements IDataInfoProvider {

    private static final int meltTemp = CableThermalMath.MELT_TEMPERATURE;

    private final EnumMap<EnumFacing, EnergyNetHandler> handlers = new EnumMap<>(EnumFacing.class);
    private final PerTickLongCounter maxVoltageCounter = new PerTickLongCounter();
    private final AveragingPerTickCounter averageVoltageCounter = new AveragingPerTickCounter();
    private final AveragingPerTickCounter averageAmperageCounter = new AveragingPerTickCounter();
    private EnergyNetHandler defaultHandler;
    // the EnergyNetHandler can only be created on the server, so we have an empty placeholder for the client
    private final IEnergyContainer clientCapability = IEnergyContainer.DEFAULT;
    private WeakReference<EnergyNet> currentEnergyNet = new WeakReference<>(null);
    @SideOnly(Side.CLIENT)
    private GTOverheatParticle particle;
    private int heatQueue;
    private int temperature = getDefaultTemp();
    private boolean isTicking = false;

    public long getWorldTime() {
        return hasWorld() ? getWorld().getTotalWorldTime() : 0L;
    }

    @Override
    public Class<Insulation> getPipeTypeClass() {
        return Insulation.class;
    }

    @Override
    public boolean supportsTicking() {
        return false;
    }

    @Override
    public boolean canHaveBlockedFaces() {
        return false;
    }

    private void initHandlers() {
        EnergyNet net = getEnergyNet();
        if (net == null) {
            return;
        }
        for (EnumFacing facing : EnumFacing.VALUES) {
            handlers.put(facing, new EnergyNetHandler(net, this, facing));
        }
        defaultHandler = new EnergyNetHandler(net, this, null);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return;
        setTemperature(temperature);
        scheduleTemperatureTick();
    }

    /**
     * 排一个"温度 tick"任务：累积热量、降温、必要时熔断。
     * <p>
     * 任务用弱引用持有电缆，所以区块卸载后它不会把 TileEntity 钉在内存里、也不会在旧对象上继续跑；
     * {@code onChunkUnload}/{@code invalidate} 会把 {@code isTicking} 复位让任务自然结束。
     * <p>
     * 早期版本直接 {@code scheduleTask(world, this::update)}，而且 {@code onLoad} 那条路径忘了置
     * {@code isTicking}，于是随后的 {@code applyHeat} 会再排一个任务 —— 同一根电缆可以并发跑好几个。
     */
    private void scheduleTemperatureTick() {
        if (isTicking || world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return;
        if (!CableThermalMath.shouldTickTemperature(temperature, heatQueue)) return;

        isTicking = true;
        WeakReference<TileEntityCable> ref = new WeakReference<>(this);
        TaskScheduler.scheduleTask(world, () -> {
            TileEntityCable cable = ref.get();
            if (cable == null || cable.isInvalid() || !cable.isTicking) return false;
            if (cable.update()) return true;
            cable.isTicking = false;
            return false;
        });
    }

    /**
     * Should only be called internally
     *
     * @return if the cable should be destroyed
     */
    public boolean incrementAmperage(long amps, long voltage) {
        if (voltage > maxVoltageCounter.get(getWorld())) {
            maxVoltageCounter.set(getWorld(), voltage);
        }
        averageVoltageCounter.increment(getWorld(), voltage);
        averageAmperageCounter.increment(getWorld(), amps);

        int heat = CableThermalMath.computeOverAmperageHeat(averageAmperageCounter.getLast(getWorld()),
                getMaxAmperage());
        if (heat > 0) {
            applyHeat(heat);
            return true;
        }

        return false;
    }

    public void applyHeat(int amount) {
        heatQueue = CableThermalMath.accumulateHeat(heatQueue, amount);
        scheduleTemperatureTick();
    }

    private boolean update() {
        CableThermalMath.ThermalStep step = CableThermalMath.stepTemperatureTick(
                temperature, heatQueue, getPipeType().insulationLevel >= 0, GTValues.RNG.nextFloat());
        if (step.getTemperature() != temperature) {
            setTemperature(step.getTemperature());
        }
        switch (step.getAction()) {
            case MELT:
                world.setBlockState(pos, Blocks.FIRE.getDefaultState());
                isTicking = false;
                return false;
            case STOP:
                isTicking = false;
                return false;
            case UNINSULATE:
                uninsulate();
                isTicking = false;
                return false;
            default:
                heatQueue = step.getHeatQueue();
                return true;
        }
    }

    private void uninsulate() {
        int temp = temperature;
        setTemperature(getDefaultTemp());
        int index = getPipeType().insulationLevel;
        BlockCable newBlock = MetaBlocks.CABLES.get(getPipeBlock().getMaterialRegistry().getModid())[index];
        world.setBlockState(pos, newBlock.getDefaultState());
        TileEntityCable newCable = (TileEntityCable) world.getTileEntity(pos);
        if (newCable != null) { // should never be null
            // TODO: use transfer data method
            newCable.setPipeData(newBlock, newBlock.getItemPipeType(null), getPipeMaterial());
            for (EnumFacing facing : EnumFacing.VALUES) {
                if (isConnected(facing)) {
                    newCable.setConnection(facing, true, true);
                }
            }
            newCable.setTemperature(temp);
            newCable.scheduleTemperatureTick();
        }
    }

    public void setTemperature(int temperature) {
        this.temperature = temperature;
        if (world == null) return;
        world.checkLight(pos);
        if (!world.isRemote) {
            writeCustomData(CABLE_TEMPERATURE, buf -> buf.writeVarInt(temperature));
        } else {
            if (temperature <= getDefaultTemp()) {
                if (isParticleAlive())
                    particle.setExpired();
            } else {
                if (!isParticleAlive()) {
                    createParticle();
                }
                particle.setTemperature(temperature);
            }
        }
    }

    public int getDefaultTemp() {
        return CableThermalMath.DEFAULT_TEMPERATURE;
    }

    public int getTemperature() {
        return temperature;
    }

    public int getMeltTemp() {
        return meltTemp;
    }

    @SideOnly(Side.CLIENT)
    public void createParticle() {
        particle = new GTOverheatParticle(this, meltTemp, getPipeBoxes(), getPipeType().insulationLevel >= 0);
        GTParticleManager.INSTANCE.addEffect(particle);
    }

    @SideOnly(Side.CLIENT)
    public void killParticle() {
        if (isParticleAlive()) {
            particle.setExpired();
            particle = null;
        }
    }

    public double getAverageAmperage() {
        return averageAmperageCounter.getAverage(getWorld());
    }

    public long getCurrentMaxVoltage() {
        return maxVoltageCounter.get(getWorld());
    }

    public double getAverageVoltage() {
        return averageVoltageCounter.getAverage(getWorld());
    }

    public long getMaxAmperage() {
        return getNodeData().getAmperage();
    }

    public long getMaxVoltage() {
        return getNodeData().getVoltage();
    }

    @Nullable
    @Override
    public <T> T getCapabilityInternal(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER) {
            if (world.isRemote)
                return GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER.cast(clientCapability);
            if (handlers.isEmpty())
                initHandlers();
            checkNetwork();
            return GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER.cast(handlers.getOrDefault(facing, defaultHandler));
        }
        return super.getCapabilityInternal(capability, facing);
    }

    public void checkNetwork() {
        if (defaultHandler != null) {
            EnergyNet current = getEnergyNet();
            if (defaultHandler.getNet() != current) {
                defaultHandler.updateNetwork(current);
                for (EnergyNetHandler handler : handlers.values()) {
                    handler.updateNetwork(current);
                }
            }
        }
    }

    private EnergyNet getEnergyNet() {
        if (world == null || world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return null;
        EnergyNet currentEnergyNet = this.currentEnergyNet.get();
        if (currentEnergyNet != null && currentEnergyNet.isValid() &&
                currentEnergyNet.containsNode(getPos()))
            return currentEnergyNet; // return current net if it is still valid
        WorldENet worldENet = WorldENet.getWorldENet(getWorld());
        currentEnergyNet = worldENet.getNetFromPos(getPos());
        if (currentEnergyNet != null) {
            this.currentEnergyNet = new WeakReference<>(currentEnergyNet);
        }
        return currentEnergyNet;
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        this.handlers.clear();
        // 让弱引用任务在下一次运行时自己结束，不要继续操作已卸载区块里的实体
        this.isTicking = false;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        this.isTicking = false;
    }

    @Override
    public int getDefaultPaintingColor() {
        return 0x404040;
    }

    @Override
    public void receiveCustomData(int discriminator, PacketBuffer buf) {
        if (discriminator == CABLE_TEMPERATURE) {
            setTemperature(buf.readVarInt());
        } else {
            super.receiveCustomData(discriminator, buf);
            if (isParticleAlive() && discriminator == UPDATE_CONNECTIONS) {
                particle.updatePipeBoxes(getPipeBoxes());
            }
        }
    }

    @SideOnly(Side.CLIENT)
    public boolean isParticleAlive() {
        return particle != null && particle.isAlive();
    }

    protected List<Cuboid6> getPipeBoxes() {
        List<Cuboid6> pipeBoxes = new ArrayList<>();
        float thickness = getPipeType().getThickness();
        if ((getConnections() & 63) < 63) {
            pipeBoxes.add(BlockPipe.getSideBox(null, thickness));
        }
        for (EnumFacing facing : EnumFacing.VALUES) {
            if (isConnected(facing))
                pipeBoxes.add(BlockPipe.getSideBox(facing, thickness));
        }
        return pipeBoxes;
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
        temperature = compound.hasKey("Temp") ? compound.getInteger("Temp") : getDefaultTemp();
    }

    @NotNull
    @Override
    public List<ITextComponent> getDataInfo() {
        List<ITextComponent> list = new ArrayList<>();
        list.add(new TextComponentTranslation("behavior.tricorder.eut_per_sec",
                new TextComponentTranslation(TextFormattingUtil.formatNumbers(this.getAverageVoltage()))
                        .setStyle(new Style().setColor(TextFormatting.RED))));
        list.add(new TextComponentTranslation("behavior.tricorder.amp_per_sec",
                new TextComponentTranslation(TextFormattingUtil.formatNumbers(this.getAverageAmperage()))
                        .setStyle(new Style().setColor(TextFormatting.RED))));
        return list;
    }
}
