package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.common.metatileentities.electric.MetaTileEntityTransformer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.TextStyleClass;
import org.jetbrains.annotations.NotNull;

public class TransformerInfoProvider extends ElectricContainerInfoProvider {

    @Override
    public String getID() {
        return GTValues.MODID + ":transformer_info_provider";
    }

    @Override
    protected void addProbeInfo(@NotNull IEnergyContainer capability, @NotNull IProbeInfo probeInfo,
                                EntityPlayer player, @NotNull TileEntity tileEntity, @NotNull IProbeHitData data) {
        if (tileEntity instanceof IGregTechTileEntity) {
            MetaTileEntity metaTileEntity = ((IGregTechTileEntity) tileEntity).getMetaTileEntity();
            if (metaTileEntity instanceof MetaTileEntityTransformer transformer) {
                String input = ProbeStatusHelper.formatTierAmperage(
                        capability.getInputVoltage(), capability.getInputAmperage());
                String output = ProbeStatusHelper.formatTierAmperage(
                        capability.getOutputVoltage(), capability.getOutputAmperage());

                // Step Up/Step Down line
                probeInfo.text(ProbeStatusHelper.formatTransformerDirection(transformer.isInverted(), input, output));

                // Input/Output side line
                if (capability.inputsEnergy(data.getSideHit())) {
                    probeInfo.text(TextStyleClass.INFO + TextFormatting.GOLD.toString() +
                            "{*gregtech.top.transform_input*} " + TextFormatting.RESET + input);
                } else if (capability.outputsEnergy(data.getSideHit())) {
                    probeInfo.text(TextStyleClass.INFO + TextFormatting.BLUE.toString() +
                            "{*gregtech.top.transform_output*} " + TextFormatting.RESET + output);
                }
            }
        }
    }
}
