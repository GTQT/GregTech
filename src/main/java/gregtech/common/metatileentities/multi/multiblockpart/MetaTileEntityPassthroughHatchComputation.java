package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IOpticalComputationHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.gui.ModularUI;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.IPassthroughHatch;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.pipelike.optical.tile.TileEntityOpticalPipe;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;

public class MetaTileEntityPassthroughHatchComputation extends MetaTileEntityMultiblockPart
        implements IPassthroughHatch,
                   IMultiblockAbilityPart<IPassthroughHatch>, IOpticalComputationHatch {

    private boolean traversingRequest;
    private boolean traversingMax;
    private boolean traversingBridge;

    public MetaTileEntityPassthroughHatchComputation(ResourceLocation metaTileEntityId, int tier) {
        super(metaTileEntityId, tier);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity iGregTechTileEntity) {
        return new MetaTileEntityPassthroughHatchComputation(this.metaTileEntityId, getTier());
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (shouldRenderOverlay()) {

            Textures.OPTICAL_DATA_ACCESS_HATCH.renderSided(getFrontFacing(), renderState, translation, pipeline);
            Textures.OPTICAL_DATA_ACCESS_HATCH.renderSided(getFrontFacing().getOpposite(), renderState, translation,
                    pipeline);
        }
    }

    @Override
    protected ModularUI createUI(EntityPlayer entityPlayer) {
        return null;
    }

    @Override
    public MultiblockAbility<IPassthroughHatch> getAbility() {
        return MultiblockAbility.PASSTHROUGH_HATCH;
    }

    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        abilityInstances.add(this);
    }

    @Override
    public @NotNull Class<?> getPassthroughType() {
        return IOpticalComputationProvider.class;
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (side == getFrontFacing().getOpposite() &&
                capability == GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER) {
            return GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER.cast(this);
        }
        return super.getCapability(capability, side);
    }

    IOpticalComputationProvider getOpticalNetProvider() {
        TileEntity tileEntity = getNeighbor(getFrontFacing());
        if (tileEntity == null) return null;

        if (tileEntity instanceof TileEntityOpticalPipe) {
            if (tileEntity.hasCapability(GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER,
                    getFrontFacing().getOpposite())) {
                return tileEntity.getCapability(GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER,
                        getFrontFacing().getOpposite());
            } else return null;
        }
        return null;
    }

    @Override
    public boolean isTransmitter() {
        return true;
    }

    @Override
    public int requestCWUt(int cwut, boolean simulate, @NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingRequest) return 0;
        boolean added = !seen.contains(this);
        if (added) seen.add(this);
        traversingRequest = true;
        try {
            IOpticalComputationProvider providerin = getOpticalNetProvider();
            return providerin == null ? 0 : providerin.requestCWUt(cwut, simulate, seen);
        } finally {
            traversingRequest = false;
            if (added) seen.remove(this);
        }
    }

    @Override
    public int getMaxCWUt(@NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingMax) return 0;
        boolean added = !seen.contains(this);
        if (added) seen.add(this);
        traversingMax = true;
        try {
            IOpticalComputationProvider providerin = getOpticalNetProvider();
            return providerin == null ? 0 : providerin.getMaxCWUt(seen);
        } finally {
            traversingMax = false;
            if (added) seen.remove(this);
        }
    }

    @Override
    public boolean canBridge(@NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingBridge) return false;
        boolean added = !seen.contains(this);
        if (added) seen.add(this);
        traversingBridge = true;
        try {
            IOpticalComputationProvider provider = getOpticalNetProvider();
            if (provider == null) return true; // nothing found, so don't report a problem, just pass quietly
            return provider.canBridge(seen);
        } finally {
            traversingBridge = false;
            if (added) seen.remove(this);
        }
    }

}
