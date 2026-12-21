package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.ILaserContainer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.capabilities.Capability;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.NumberFormat;
import org.jetbrains.annotations.NotNull;

public class ElectricContainerInfoProvider extends CapabilityInfoProvider<IEnergyContainer> {

    @Override
    public String getID() {
        return GTValues.MODID + ":energy_container_provider";
    }

    @NotNull
    @Override
    protected Capability<IEnergyContainer> getCapability() {
        return GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
    }

    @Override
    protected boolean allowDisplaying(@NotNull IEnergyContainer capability) {
        return !capability.isOneProbeHidden() && !(capability instanceof ILaserContainer);
    }

    @Override
    protected void addProbeInfo(@NotNull IEnergyContainer capability, @NotNull IProbeInfo probeInfo,
                                EntityPlayer player, @NotNull TileEntity tileEntity, @NotNull IProbeHitData data) {
        long maxStorage = capability.getEnergyCapacity();
        long stored = capability.getEnergyStored();
        if (!ProbeNumberFormatHelper.hasValidCapacity(maxStorage)) return; // do not add empty max storage progress bar
        boolean exact = player.isSneaking();
        probeInfo.progress(stored, maxStorage, probeInfo.defaultProgressStyle()
                .numberFormat(ProbeNumberFormatHelper.selectProgressFormat(stored, exact, NumberFormat.COMMAS))
                .suffix(ProbeNumberFormatHelper.formatProgressSuffix(maxStorage, exact,
                        NumberFormat.COMMAS, " EU", "EU"))
                .filledColor(0xFFEEE600)
                .alternateFilledColor(0xFFEEE600)
                .borderColor(0xFF555555));
    }
}
