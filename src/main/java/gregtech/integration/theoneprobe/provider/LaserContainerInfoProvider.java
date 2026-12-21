package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.ILaserContainer;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.capabilities.Capability;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.NumberFormat;
import org.jetbrains.annotations.NotNull;

public class LaserContainerInfoProvider extends CapabilityInfoProvider<ILaserContainer> {

    @NotNull
    @Override
    protected Capability<ILaserContainer> getCapability() {
        return GregtechTileCapabilities.CAPABILITY_LASER;
    }

    @Override
    protected boolean allowDisplaying(@NotNull ILaserContainer capability) {
        return !capability.isOneProbeHidden();
    }

    @Override
    protected void addProbeInfo(ILaserContainer capability, IProbeInfo probeInfo, EntityPlayer player,
                                TileEntity tileEntity, IProbeHitData data) {
        long maxStorage = capability.getEnergyCapacity();
        long stored = capability.getEnergyStored();
        if (!ProbeNumberFormatHelper.hasValidCapacity(maxStorage)) return; // do not add empty max storage progress bar
        boolean exact = player.isSneaking();
        probeInfo.progress(stored, maxStorage, probeInfo.defaultProgressStyle()
                .numberFormat(ProbeNumberFormatHelper.selectProgressFormat(stored, exact, NumberFormat.FULL))
                .suffix(ProbeNumberFormatHelper.formatProgressSuffix(maxStorage, exact,
                        NumberFormat.FULL, " EU", "EU"))
                .filledColor(0xFFEEE600)
                .alternateFilledColor(0xFFEEE600)
                .borderColor(0xFF555555));
    }

    @Override
    public String getID() {
        return GTValues.MODID + ":laser_container_provider";
    }
}
