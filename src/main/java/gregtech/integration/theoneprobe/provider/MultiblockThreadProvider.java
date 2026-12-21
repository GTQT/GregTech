package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.IThreadMultiblock;
import gregtech.api.capability.impl.MultiblockRecipeLogic;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.multiblock.RecipeMapMultiblockController;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import mcjty.theoneprobe.api.ElementAlignment;
import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.IProbeInfoProvider;
import mcjty.theoneprobe.api.NumberFormat;
import mcjty.theoneprobe.api.ProbeMode;
import mcjty.theoneprobe.api.TextStyleClass;

public class MultiblockThreadProvider implements IProbeInfoProvider {

    @Override
    public String getID() {
        return GTValues.MODID + ":multiblock_thread_provider";
    }

    private static IProbeInfo newVertical(final IProbeInfo probeInfo) {
        return probeInfo.vertical(probeInfo.defaultLayoutStyle().spacing(0));
    }

    private static IProbeInfo newBox(final IProbeInfo info) {
        return info.horizontal(info.defaultLayoutStyle().borderColor(0x801E90FF));
    }

    @Override
    public void addProbeInfo(ProbeMode probeMode, IProbeInfo iProbeInfo, EntityPlayer entityPlayer, World world,
                             IBlockState iBlockState, IProbeHitData iProbeHitData) {
        if (iBlockState.getBlock().hasTileEntity(iBlockState)) {
            TileEntity te = world.getTileEntity(iProbeHitData.getPos());
            if (te instanceof IGregTechTileEntity igtte) {
                MetaTileEntity mte = igtte.getMetaTileEntity();

                if (mte instanceof RecipeMapMultiblockController controller &&
                        mte instanceof IThreadMultiblock threadController) {

                    if (threadController.getThread() <= 1) return;

                    IProbeInfo horizontalPane = iProbeInfo.horizontal(
                            iProbeInfo.defaultLayoutStyle().alignment(ElementAlignment.ALIGN_CENTER));
                    horizontalPane.text(TextStyleClass.INFO + "{*gregtech.top.thread*}");
                    horizontalPane.text(
                            TextStyleClass.INFO + " " + TextFormatting.RED + threadController.getThread() + " ");

                    MultiblockRecipeLogic logic = controller.getRecipeMapWorkable();
                    if (!logic.isActive()) return;

                    IProbeInfo box = newBox(iProbeInfo);
                    IProbeInfo leftInfo = newVertical(box);

                    WorkableProgressHelper.ProgressDisplay progress = WorkableProgressHelper.buildDurationProgress(
                            logic.getProgress(), logic.getMaxProgress(), logic.isWorkingEnabled());
                    if (progress.visible) {
                        leftInfo.progress(progress.current, progress.max, leftInfo.defaultProgressStyle()
                                .suffix(progress.suffix)
                                .filledColor(progress.color)
                                .alternateFilledColor(progress.color)
                                .borderColor(0xFF555555).numberFormat(NumberFormat.COMMAS));
                    }

                    CrossRecipeParallelScheduler scheduler = logic.getCrossRecipeScheduler();
                    if (logic.usesParallelScheduler() && scheduler != null) {
                        // The scheduler's limit is the whole budget the slots are drawing from, not one slot's share
                        leftInfo.text("{*gregtech.top.parallel*}" + TextFormatting.DARK_PURPLE +
                                scheduler.getParallelLimit());
                        for (String line : WorkableProgressHelper.buildMergedSlotLines(
                                scheduler.getMergedDisplaySlots(), WorkableProgressHelper.DEFAULT_MAX_SLOT_DISPLAY)) {
                            leftInfo.text(line);
                        }
                    } else {
                        leftInfo.text("{*gregtech.top.parallel*}" + TextFormatting.DARK_PURPLE +
                                logic.getParallelLimit());
                    }
                }
            }
        }
    }
}
