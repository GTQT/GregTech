package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IMultiblockController;
import gregtech.api.util.TextComponentUtil;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityActiveTransformer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.capabilities.Capability;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import org.jetbrains.annotations.NotNull;

public class ActiveTransformerInfoProvider extends CapabilityInfoProvider<IMultiblockController> {

    @Override
    public String getID() {
        return GTValues.MODID + ":active_transformer_info_provider";
    }

    @Override
    protected boolean allowDisplaying(@NotNull IMultiblockController capability) {
        return capability instanceof MetaTileEntityActiveTransformer activeTransformer && activeTransformer.isActive();
    }

    @Override
    protected @NotNull Capability<IMultiblockController> getCapability() {
        return GregtechCapabilities.CAPABILITY_MULTIBLOCK_CONTROLLER;
    }

    @Override
    protected void addProbeInfo(IMultiblockController capability, IProbeInfo probeInfo, EntityPlayer player,
                                TileEntity tileEntity, IProbeHitData data) {
        long averageIO = ((MetaTileEntityActiveTransformer) capability).getAverageIOLastSec();
        ITextComponent text = TextComponentUtil.translationWithColor(
                TextFormatting.AQUA,
                "gregtech.multiblock.active_transformer.average_io",
                TextComponentUtil.stringWithColor(TextFormatting.WHITE,
                        ProbeNumberFormatHelper.formatEuPerTick(averageIO, player.isSneaking())));

        probeInfo.text(text.getFormattedText());
    }
}
