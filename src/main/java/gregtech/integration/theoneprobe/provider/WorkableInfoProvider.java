package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IWorkable;
import gregtech.api.capability.impl.ComputationRecipeLogic;
import gregtech.api.capability.impl.MultiblockRecipeLogic;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.common.capabilities.Capability;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.NumberFormat;
import org.jetbrains.annotations.NotNull;

public class WorkableInfoProvider extends CapabilityInfoProvider<IWorkable> {

    @Override
    public String getID() {
        return GTValues.MODID + ":workable_provider";
    }

    @NotNull
    @Override
    protected Capability<IWorkable> getCapability() {
        return GregtechTileCapabilities.CAPABILITY_WORKABLE;
    }

    @Override
    protected void addProbeInfo(@NotNull IWorkable capability, @NotNull IProbeInfo probeInfo,
                                @NotNull EntityPlayer player, @NotNull TileEntity tileEntity,
                                @NotNull IProbeHitData data) {
        if (!capability.isActive()) return;

        int currentProgress = capability.getProgress();
        int maxProgress = capability.getMaxProgress();

        if (capability instanceof ComputationRecipeLogic logic && !logic.shouldShowDuration()) {
            // Show as total computation instead
            WorkableProgressHelper.ProgressDisplay computation = WorkableProgressHelper.buildComputationProgress(
                    currentProgress, maxProgress, capability.isWorkingEnabled());
            probeInfo.progress(computation.current, computation.max, probeInfo.defaultProgressStyle()
                    .suffix(computation.suffix)
                    .filledColor(computation.color)
                    .alternateFilledColor(computation.color)
                    .borderColor(0xFF555555));
            return;
        }

        // Standard progress bar (in cross-recipe mode, shows display slot progress)
        WorkableProgressHelper.ProgressDisplay progress = WorkableProgressHelper.buildDurationProgress(
                currentProgress, maxProgress, capability.isWorkingEnabled());
        if (progress.visible) {
            probeInfo.progress(progress.current, progress.max, probeInfo.defaultProgressStyle()
                    .suffix(progress.suffix)
                    .filledColor(progress.color)
                    .alternateFilledColor(progress.color)
                    .borderColor(0xFF555555).numberFormat(NumberFormat.COMMAS));
        }

        // Cross-recipe parallel: show active slot details (up to 2 lines + ellipsis)
        if (capability instanceof MultiblockRecipeLogic logic &&
                logic.usesParallelScheduler() && logic.getCrossRecipeScheduler() != null) {
            for (String line : WorkableProgressHelper.buildMergedSlotLines(
                    logic.getCrossRecipeScheduler().getMergedDisplaySlots(),
                    WorkableProgressHelper.DEFAULT_MAX_SLOT_DISPLAY)) {
                probeInfo.text(line);
            }
        }
    }
}
