package gregtech.common.metatileentities.electric;

import gregtech.api.GTValues;
import gregtech.api.capability.IControllable;
import gregtech.api.capability.IHeatable;
import gregtech.api.capability.impl.HeatContainerHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.TieredMetaTileEntityWithControl;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.pipenet.block.BlockPipe;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.pipelike.heat.BlockHeatConductor;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

import static gregtech.api.GTValues.V;
import static gregtech.api.capability.GregtechCapabilities.CAPABILITY_HEAT_CONTAINER;
import static gregtech.api.capability.GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
import static gregtech.api.capability.impl.HeatContainerHandler.AMBIENT_TEMPERATURE;

public class MetaTileEntityElectricHeater extends TieredMetaTileEntityWithControl implements IControllable {

    protected final IHeatable heatable;
    private final long warmupTarget;
    private long warmupHu;

    public MetaTileEntityElectricHeater(ResourceLocation metaTileEntityId, int tier) {
        super(metaTileEntityId, tier);
        this.warmupTarget = 32L * V[tier];
        this.heatable = HeatContainerHandler.emitterContainer(this, V[tier] * 64L, (tier + 1) * 200 + 273,
                V[tier] * 20);
        ((HeatContainerHandler) this.heatable).setSideOutputCondition(s -> s == getFrontFacing());
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity iGregTechTileEntity) {
        return new MetaTileEntityElectricHeater(metaTileEntityId, getTier());
    }

    @Override
    public void update() {
        World world = getWorld();
        if (world == null) return;
        super.update();
        if (world.isRemote) return;

        long tierPower = V[getTier()];
        boolean powered = energyContainer.getEnergyStored() >= tierPower;
        if (isWorkingEnabled() && powered) {
            long warmupSpace = warmupTarget - warmupHu;
            long heatSpace = heatable.getHeatCapacity() - heatable.getHeatStored();
            long paid = energyContainer.extractEnergy(Math.min(tierPower, warmupSpace + heatSpace));
            long warming = Math.min(warmupSpace, paid);
            warmupHu += warming;
            updateTemperature();
            if (paid > warming) heatable.changeHeat(paid - warming);
            setActive(paid > 0);
        } else {
            setActive(false);
            if (!powered && warmupHu > 0 && heatable.getHeatStored() == 0 && getOffsetTimer() % 20 == 0) {
                warmupHu = Math.max(0L, warmupHu - warmupForDelta(5));
                updateTemperature();
                markDirty();
            }
        }
    }

    private long warmupForDelta(int deltaK) {
        if (deltaK <= 0) return 0L;
        return Math.round(deltaK * (double) warmupTarget / (heatable.getMaxTemperature() - AMBIENT_TEMPERATURE));
    }

    private void updateTemperature() {
        int range = heatable.getMaxTemperature() - AMBIENT_TEMPERATURE;
        heatable.setTemperature(AMBIENT_TEMPERATURE + (int) Math.round(range * (double) warmupHu / warmupTarget));
    }

    @Override
    public NBTTagCompound writeToNBT(@NotNull NBTTagCompound data) {
        super.writeToNBT(data);
        data.setLong("WarmupHu", warmupHu);
        return data;
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound data) {
        super.readFromNBT(data);
        if (!data.hasKey("WarmupHu") || !data.hasKey("isWorkingEnabled")) setWorkingEnabled(true);
        long saved = data.hasKey("WarmupHu") ? data.getLong("WarmupHu") :
                warmupForDelta(heatable.getTemperature() - AMBIENT_TEMPERATURE);
        warmupHu = Math.max(0L, Math.min(warmupTarget, saved));
        updateTemperature();
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        Textures.HEATER_OVERLAY.renderOrientedState(renderState, translation, pipeline, getFrontFacing(),
                isActive(), isWorkingEnabled());
    }

    @Override
    public boolean hasFixedDirectionalPipePort(@NotNull BlockPipe<?, ?, ?> pipeBlock) {
        return pipeBlock instanceof BlockHeatConductor;
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability == CAPABILITY_HEAT_CONTAINER) {
            return side == null || side == getFrontFacing() ? CAPABILITY_HEAT_CONTAINER.cast(heatable) : null;
        }
        if (capability == CAPABILITY_CONTROLLABLE) return CAPABILITY_CONTROLLABLE.cast(this);
        return super.getCapability(capability, side);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        tooltip.add(I18n.format("gregtech.machine.electric_heater.tooltip"));
        tooltip.add(I18n.format("gregtech.universal.tooltip.heat_out_till", GTValues.V[getTier()] * 20));
        tooltip.add(I18n.format("gregtech.universal.tooltip.max_temperature", heatable.getMaxTemperature()));
        tooltip.add(I18n.format("gregtech.universal.tooltip.heat_storage_capacity", heatable.getHeatCapacity()));
        tooltip.add(I18n.format("gregtech.universal.enabled"));
    }

}
