package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IOpticalComputationHatch;
import gregtech.api.capability.IOpticalComputationProvider;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.AbilityInstances;
import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.util.GTLog;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.pipelike.optical.tile.TileEntityOpticalPipe;
import gregtech.common.wireless.ComputationTickBudget;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static gregtech.api.GTValues.CWT;

public class MetaTileEntityComputationHatch extends MetaTileEntityMultiblockPart
        implements IMultiblockAbilityPart<IOpticalComputationHatch>, IOpticalComputationHatch {

    private final boolean isTransmitter;
    int tier;
    private final ComputationTickBudget tickBudget = new ComputationTickBudget();
    private boolean traversingRequest;
    private boolean traversingMax;
    private boolean traversingBridge;

    public MetaTileEntityComputationHatch(ResourceLocation metaTileEntityId, int tier, boolean isTransmitter) {
        super(metaTileEntityId, tier);
        this.isTransmitter = isTransmitter;
        this.tier = tier;
    }

    public int maxComputation() {
        return CWT[tier];
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityComputationHatch(metaTileEntityId, tier, isTransmitter);
    }

    @Override
    public boolean isTransmitter() {
        return this.isTransmitter;
    }

    @Override
    public void onUnload() {
        super.onUnload();
        tickBudget.clearSimulate();
    }

    @Override
    public void onRemoval() {
        super.onRemoval();
        tickBudget.clearSimulate();
    }

    private static void unwindSeen(Collection<IOpticalComputationProvider> seen, int seenMark,
                                   @Nullable Collection<IOpticalComputationProvider> seenSnapshot) {
        if (seenMark >= 0 && seen instanceof List<?> list) {
            while (list.size() > seenMark) {
                list.remove(list.size() - 1);
            }
        } else if (seenSnapshot != null) {
            seen.retainAll(seenSnapshot);
        }
    }

    @Override
    public int requestCWUt(int cwut, boolean simulate, @NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingRequest || cwut <= 0) return 0;
        var controller = getController();
        if (controller == null || !controller.isStructureFormed()) return 0;
        int remaining = tickBudget.remaining(maxComputation(), simulate, seen,
                ComputationTickBudget.currentTick(getWorld()));
        if (remaining <= 0) return 0;
        int capped = Math.min(cwut, remaining);

        int seenMark = seen instanceof List<?> list ? list.size() : -1;
        Collection<IOpticalComputationProvider> seenSnapshot = seenMark < 0 ? new ArrayList<>(seen) : null;
        if (!seen.contains(this)) seen.add(this);
        traversingRequest = true;
        try {
            if (isTransmitter()) {
                if (controller instanceof IOpticalComputationProvider provider) {
                    if (seen.contains(provider)) return 0;
                    int supplied = Math.min(capped, Math.max(0, provider.requestCWUt(capped, simulate, seen)));
                    tickBudget.record(supplied, simulate);
                    return supplied;
                }
                GTLog.logger.error("Computation Transmission Hatch could not request CWU/t from its controller!");
                return 0;
            }
            IOpticalComputationProvider provider = getOpticalNetProvider();
            if (provider == null || seen.contains(provider)) return 0;
            int supplied = Math.min(capped, Math.max(0, provider.requestCWUt(capped, simulate, seen)));
            tickBudget.record(supplied, simulate);
            return supplied;
        } finally {
            traversingRequest = false;
            unwindSeen(seen, seenMark, seenSnapshot);
        }
    }

    @Override
    public int getMaxCWUt(@NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingMax) return 0;
        var controller = getController();
        if (controller == null || !controller.isStructureFormed()) return 0;
        int seenMark = seen instanceof List<?> list ? list.size() : -1;
        Collection<IOpticalComputationProvider> seenSnapshot = seenMark < 0 ? new ArrayList<>(seen) : null;
        if (!seen.contains(this)) seen.add(this);
        traversingMax = true;
        try {
            if (isTransmitter()) {
                if (controller instanceof IOpticalComputationProvider provider) {
                    if (seen.contains(provider)) return 0;
                    return Math.min(provider.getMaxCWUt(seen), maxComputation());
                }
                GTLog.logger.error("Computation Transmission Hatch could not get maximum CWU/t from its controller!");
                return 0;
            }
            IOpticalComputationProvider provider = getOpticalNetProvider();
            if (provider == null || seen.contains(provider)) return 0;
            return Math.min(provider.getMaxCWUt(seen), maxComputation());
        } finally {
            traversingMax = false;
            unwindSeen(seen, seenMark, seenSnapshot);
        }
    }

    @Override
    public boolean canBridge(@NotNull Collection<IOpticalComputationProvider> seen) {
        if (traversingBridge) return false;
        var controller = getController();
        if (controller == null || !controller.isStructureFormed()) return true;
        int seenMark = seen instanceof List<?> list ? list.size() : -1;
        Collection<IOpticalComputationProvider> seenSnapshot = seenMark < 0 ? new ArrayList<>(seen) : null;
        if (!seen.contains(this)) seen.add(this);
        traversingBridge = true;
        try {
            if (isTransmitter()) {
                if (controller instanceof IOpticalComputationProvider provider) {
                    if (seen.contains(provider)) return false;
                    return provider.canBridge(seen);
                }
                GTLog.logger.error("Computation Transmission Hatch could not test bridge status of its controller!");
                return false;
            }
            IOpticalComputationProvider provider = getOpticalNetProvider();
            if (provider == null) return true;
            if (seen.contains(provider)) return false;
            return provider.canBridge(seen);
        } finally {
            traversingBridge = false;
            unwindSeen(seen, seenMark, seenSnapshot);
        }
    }

    @Nullable
    IOpticalComputationProvider getOpticalNetProvider() {
        TileEntity tileEntity = getNeighbor(getFrontFacing());
        if (tileEntity == null) return null;

        if (tileEntity instanceof TileEntityOpticalPipe) {
            return tileEntity.getCapability(GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER,
                    getFrontFacing().getOpposite());
        }
        return null;
    }

    @Override
    protected boolean openGUIOnRightClick() {
        return false;
    }

    @Override
    public boolean canPartShare() {
        return false;
    }

    @Override
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        super.renderMetaTileEntity(renderState, translation, pipeline);
        if (shouldRenderOverlay()) {
            Textures.OPTICAL_DATA_ACCESS_HATCH.renderSided(getFrontFacing(), renderState, translation, pipeline);
        }
    }

    @Override
    public MultiblockAbility<IOpticalComputationHatch> getAbility() {
        return isTransmitter() ? MultiblockAbility.COMPUTATION_DATA_TRANSMISSION :
                MultiblockAbility.COMPUTATION_DATA_RECEPTION;
    }

    @Override
    public void registerAbilities(@NotNull AbilityInstances abilityInstances) {
        abilityInstances.add(this);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (side == getFrontFacing() && capability == GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER) {
            return GregtechTileCapabilities.CABABILITY_COMPUTATION_PROVIDER.cast(this);
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, @NotNull List<String> tooltip,
                               boolean advanced) {
        super.addInformation(stack, world, tooltip, advanced);
        tooltip.add(I18n.format(this.isTransmitter ? "gregtech.machine.computation_hatch.transmitter.tooltip" :
                "gregtech.machine.computation_hatch.receiver.tooltip"));
        tooltip.add(I18n.format("gregtech.machine.computation_hatch.tier", this.tier));
        tooltip.add(I18n.format("gregtech.machine.computation_hatch.computation", this.maxComputation()));
        tooltip.add(I18n.format("gregtech.universal.disabled"));
    }
}
