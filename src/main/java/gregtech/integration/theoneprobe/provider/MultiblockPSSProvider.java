package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.util.TextComponentUtil;
import gregtech.api.util.TextFormattingUtil;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityPowerSubstation;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.IProbeInfoProvider;
import mcjty.theoneprobe.api.NumberFormat;
import mcjty.theoneprobe.api.ProbeMode;
import mcjty.theoneprobe.apiimpl.elements.ElementProgress;

import java.math.BigInteger;

public class MultiblockPSSProvider implements IProbeInfoProvider {

    @Override
    public String getID() {
        return GTValues.MODID + ":power_station";
    }

    @Override
    public void addProbeInfo(ProbeMode mode, IProbeInfo info, EntityPlayer player, World world,
                             IBlockState state, IProbeHitData data) {
        if (state.getBlock().hasTileEntity(state)) {
            TileEntity tileEntity = world.getTileEntity(data.getPos());
            if (tileEntity instanceof IGregTechTileEntity gtte) {
                MetaTileEntity metaTileEntity = gtte.getMetaTileEntity();
                if (metaTileEntity instanceof MetaTileEntityPowerSubstation pss && pss.isStructureFormed()) {
                    boolean exact = player.isSneaking();
                    BigInteger stored = pss.getStoredByBigInteger();
                    BigInteger capacity = pss.getCapacityByBigInteger();

                    info.progress(PssDisplayHelper.computeProgressPercent(stored, capacity), 100,
                            info.defaultProgressStyle()
                                    .suffix(" / " + ElementProgress.format(100, NumberFormat.FULL, " %"))
                                    .filledColor(0xFFEEE600)
                                    .alternateFilledColor(0xFFEEE600)
                                    .borderColor(0xFF555555));

                    // Fill Percentage Text
                    double fillPercentage = PssDisplayHelper.computeFillPercentage(stored, capacity);
                    ITextComponent percent = TextComponentUtil.translationWithColor(
                            TextFormatting.WHITE,
                            "gregtech.top.pss.details",
                            TextComponentUtil.stringWithColor(
                                    TextFormatting.GREEN,
                                    PssDisplayHelper.formatFillPercentage(fillPercentage)));
                    info.text(percent.getFormattedText());

                    // Stored and Capacity Lines
                    addStoredAndCapacityLines(info, pss, stored, capacity, exact);

                    // IO Line
                    long in = pss.getAverageInLastSec();
                    long out = pss.getAverageOutLastSec();
                    long passive = pss.getPassiveDrain();
                    long io = PssDisplayHelper.computeNetIo(in, out);

                    String ioText = (io > 0 ? TextFormatting.GREEN : TextFormatting.RED) +
                            (exact ? TextFormattingUtil.formatNumbers(io) + " "
                                    : PssDisplayHelper.formatCompactLong(io)) +
                            "EU/t";
                    if (io > 0) {
                        info.text(TextFormatting.WHITE + "{*gregtech.top.averageInLastSec*} " + ioText);
                    } else {
                        info.text(TextFormatting.WHITE + "{*gregtech.top.averageOutLastSec*} " + ioText);
                    }

                    // Additional IO Lines when sneaking
                    if (exact) {
                        addAdditionalIOLines(info, in, out, passive, true);
                    }
                }
            }
        }
    }

    private void addStoredAndCapacityLines(IProbeInfo info, MetaTileEntityPowerSubstation pss,
                                           BigInteger stored, BigInteger capacity, boolean exact) {
        ITextComponent storedS = TextComponentUtil.translationWithColor(
                TextFormatting.WHITE,
                "gregtech.multiblock.power_substation.stored",
                TextComponentUtil.stringWithColor(
                        TextFormatting.WHITE,
                        exact ? pss.getStored() + " EU"
                                : PssDisplayHelper.formatCompactBigInteger(stored) + "EU"));
        info.text(storedS.getFormattedText());

        ITextComponent capacityS = TextComponentUtil.translationWithColor(
                TextFormatting.WHITE,
                "gregtech.multiblock.power_substation.capacity",
                TextComponentUtil.stringWithColor(
                        TextFormatting.WHITE,
                        exact ? pss.getCapacity() + " EU"
                                : PssDisplayHelper.formatCompactBigInteger(capacity) + "EU"));
        info.text(capacityS.getFormattedText());
    }

    private void addAdditionalIOLines(IProbeInfo info, long in, long out, long passive, boolean exact) {
        ITextComponent averageIn = TextComponentUtil.translationWithColor(
                TextFormatting.GREEN,
                "gregtech.multiblock.power_substation.average_in",
                TextComponentUtil.stringWithColor(TextFormatting.WHITE,
                        ProbeNumberFormatHelper.formatEuPerTick(in, exact)));
        info.text(averageIn.getFormattedText());

        ITextComponent averageOut = TextComponentUtil.translationWithColor(
                TextFormatting.RED,
                "gregtech.multiblock.power_substation.average_out",
                TextComponentUtil.stringWithColor(TextFormatting.WHITE,
                        ProbeNumberFormatHelper.formatEuPerTick(out, exact)));
        info.text(averageOut.getFormattedText());

        ITextComponent passiveDrain = TextComponentUtil.translationWithColor(
                TextFormatting.DARK_RED,
                "gregtech.multiblock.power_substation.passive_drain",
                TextComponentUtil.stringWithColor(TextFormatting.WHITE,
                        ProbeNumberFormatHelper.formatEuPerTick(passive, exact)));
        info.text(" " + passiveDrain.getFormattedText());
    }
}
