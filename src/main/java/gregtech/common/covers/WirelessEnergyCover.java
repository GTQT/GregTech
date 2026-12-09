package gregtech.common.covers;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.cover.CoverBase;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.wireless.TransferContext;
import gregtech.api.wireless.TransferResult;
import gregtech.api.wireless.WirelessEnergyService;
import gregtech.client.renderer.texture.Textures;
import gregtech.client.renderer.texture.cube.SimpleSidedCubeRenderer;
import gregtech.common.wireless.WirelessEnergyServiceImpl;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Cuboid6;
import codechicken.lib.vec.Matrix4;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

import static gregtech.api.GTValues.V;
import static gregtech.common.wireless.WirelessEnergyNetwork.DEFAULT_CHANNEL_ID;

public class WirelessEnergyCover extends CoverBase implements ITickable {

    private final long EUt;
    private final boolean isTransparent;

    public WirelessEnergyCover(@NotNull CoverDefinition definition, @NotNull CoverableView coverableView,
                           @NotNull EnumFacing attachedSide, int tier, boolean isTransparent) {
        super(definition, coverableView, attachedSide);
        this.EUt = V[tier];
        this.isTransparent = isTransparent; //true 从无线电网拉，按照每tick EUt 插入机器
    }

    @Override
    public boolean canAttach(@NotNull CoverableView coverable, @NotNull EnumFacing side) {
        return getAttachedSide() == EnumFacing.UP &&
                coverable.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null) != null;
    }

    @Override
    public void renderCover(@NotNull CCRenderState renderState, @NotNull Matrix4 translation,
                            IVertexOperation[] pipeline, @NotNull Cuboid6 plateBox, @NotNull BlockRenderLayer layer) {
        Textures.WIRELESS_ENERGY.renderSided(getAttachedSide(), plateBox, renderState, pipeline, translation);
    }
    public static @Nullable MetaTileEntity getMetaTileEntity(@Nullable TileEntity te) {
        return te instanceof IGregTechTileEntity gtte ? gtte.getMetaTileEntity() : null;
    }
    @Override
    public void update() {
        CoverableView coverable = getCoverableView();
        MetaTileEntity metaTileEntity = getMetaTileEntity(getTileEntityHere());
        if (metaTileEntity == null) return;

        UUID ownerId = metaTileEntity.getOwnerGT();
        if (ownerId == null) return;

        WirelessEnergyService service = WirelessEnergyServiceImpl.getService();
        if (service == null) return;

        IEnergyContainer energyContainer = coverable.getCapability(
                GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, getAttachedSide());
        if (energyContainer == null) return;

        if (isTransparent) {
            pullEnergy(energyContainer, getAttachedSide(), EUt, service, ownerId, getPos());
        } else {
            CoverWirelessEnergy.pushEnergy(energyContainer, getAttachedSide(), EUt, service, ownerId,
                    DEFAULT_CHANNEL_ID, getPos());
        }
    }

    static void pullEnergy(IEnergyContainer container, EnumFacing side, long maxTransfer, WirelessEnergyService service,
                           UUID owner, BlockPos pos) {
        if (!container.inputsEnergy(side)) return;
        long transferable = Math.min(container.getEnergyCanBeInserted(), maxTransfer);
        if (transferable <= 0L) return;

        TransferResult extraction = service.extractUpTo(owner, transferable, TransferContext.HATCH);
        long pulled = extraction.isSuccess() ? extraction.getAmountLong() : 0L;
        if (pulled <= 0L) return;

        long unaccepted = pulled - container.insertEnergy(pulled);
        if (unaccepted > 0L) {
            TransferResult refund = service.insert(owner, unaccepted, TransferContext.HATCH);
            long refunded = refund.isSuccess() ? refund.getAmountLong() : 0L;
            if (refunded < unaccepted) {
                GTLog.logger.error("Wireless energy input cover at {} could not return {} EU to owner {} ({})",
                        pos, unaccepted - refunded, owner, refund.getStatus());
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    protected @NotNull TextureAtlasSprite getPlateSprite() {
        return Textures.VOLTAGE_CASINGS[GTUtility.getTierByVoltage(this.EUt)]
                .getSpriteOnSide(SimpleSidedCubeRenderer.RenderSide.SIDE);
    }
}
