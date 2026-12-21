package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverHolder;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverFluidFilter;
import gregtech.common.covers.CoverFluidRegulator;
import gregtech.common.covers.CoverFluidVoiding;
import gregtech.common.covers.CoverFluidVoidingAdvanced;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.covers.CoverItemVoidingAdvanced;
import gregtech.common.covers.CoverPump;
import gregtech.common.covers.CoverRoboticArm;
import gregtech.common.covers.IIOMode;
import gregtech.common.covers.TransferMode;
import gregtech.common.covers.VoidingMode;
import gregtech.common.covers.ender.CoverEnderFluidLink;
import gregtech.common.covers.ender.CoverEnderItemLink;
import gregtech.common.covers.filter.BaseFilter;
import gregtech.common.covers.filter.FluidFilterContainer;
import gregtech.common.covers.filter.ItemFilterContainer;
import gregtech.common.covers.filter.OreDictionaryItemFilter;
import gregtech.common.covers.filter.SmartItemFilter;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.IStringSerializable;
import net.minecraftforge.common.capabilities.Capability;

import mcjty.theoneprobe.api.IProbeHitData;
import mcjty.theoneprobe.api.IProbeInfo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class CoverInfoProvider extends CapabilityInfoProvider<CoverHolder> {

    /**
     * Displays text for {@link CoverConveyor} related covers
     *
     * @param probeInfo the info to add the text to
     * @param conveyor  the conveyor to get data from
     */
    private static void conveyorInfo(@NotNull IProbeInfo probeInfo, @NotNull CoverConveyor conveyor) {
        String rateUnit = lang("cover.conveyor.transfer_rate");

        if (conveyor instanceof CoverItemVoiding) {
            itemVoidingInfo(probeInfo, (CoverItemVoiding) conveyor);
        } else if (CoverDisplayHelper.shouldShowRegularRate(conveyor instanceof CoverRoboticArm,
                conveyor instanceof CoverRoboticArm arm && arm.getTransferMode() == TransferMode.TRANSFER_ANY)) {
            // only display the regular rate if the cover does not have a specialized rate
            transferRateText(probeInfo, conveyor.getConveyorMode(), " " + rateUnit, conveyor.getTransferRate(),
                    conveyor.getUpdateTime());
        }

        ItemFilterContainer filter = conveyor.getItemFilterContainer();
        if (conveyor instanceof CoverRoboticArm roboticArm) {
            if (roboticArm.getTransferMode() != TransferMode.TRANSFER_ANY)
                rateUnit = lang("cover.robotic_arm.exact");

            transferModeText(probeInfo, roboticArm.getTransferMode(), rateUnit,
                    filter.getTransferSize(), conveyor.getUpdateTime(), filter.hasFilter());
        }
        itemFilterText(probeInfo, filter.getFilter());
    }

    /**
     * Displays info for {@link CoverItemVoiding} related covers
     *
     * @param probeInfo the info to add the text to
     * @param voiding   the voiding cover to get data from
     */
    private static void itemVoidingInfo(@NotNull IProbeInfo probeInfo, @NotNull CoverItemVoiding voiding) {
        String unit = lang("gregtech.top.unit.items");

        ItemFilterContainer container = voiding.getItemFilterContainer();
        if (voiding instanceof CoverItemVoidingAdvanced advanced) {
            VoidingMode mode = advanced.getVoidingMode();
            voidingText(probeInfo, mode, unit, container.getTransferSize(),
                    CoverDisplayHelper.isWhitelistFilterActive(container.hasFilter(), container.isBlacklistFilter()));
        }
    }

    /**
     * Displays text for {@link CoverPump} related covers
     *
     * @param probeInfo the info to add the text to
     * @param pump      the pump to get data from
     */
    private static void pumpInfo(@NotNull IProbeInfo probeInfo, @NotNull CoverPump pump) {
        boolean bucketMode = pump.getBucketMode() == CoverPump.BucketMode.BUCKET;
        String rateUnit = lang(CoverDisplayHelper.pumpRateUnitKey(bucketMode));

        if (pump instanceof CoverFluidVoiding) {
            fluidVoidingInfo(probeInfo, (CoverFluidVoiding) pump);
        } else if (CoverDisplayHelper.shouldShowRegularRate(pump instanceof CoverFluidRegulator,
                pump instanceof CoverFluidRegulator reg && reg.getTransferMode() == TransferMode.TRANSFER_ANY)) {
            // do not display the regular rate if the cover has a specialized rate
            transferRateText(probeInfo, pump.getPumpMode(), " " + rateUnit,
                    CoverDisplayHelper.scaleFluidAmount(pump.getTransferRate(), bucketMode), pump.getUpdateTime());
        }

        FluidFilterContainer filter = pump.getFluidFilterContainer();
        if (pump instanceof CoverFluidRegulator regulator) {
            if (regulator.getTransferMode() != TransferMode.TRANSFER_ANY) {
                rateUnit = lang(CoverDisplayHelper.fluidUnitKey(
                        regulator.getBucketMode() == CoverPump.BucketMode.BUCKET));
            }

            transferModeText(probeInfo, regulator.getTransferMode(), rateUnit, regulator
                            .getFluidFilterContainer().getTransferSize(), pump.getUpdateTime(),
                    CoverDisplayHelper.isWhitelistFilterActive(filter.hasFilter(), filter.isBlacklistFilter()));
        }
        fluidFilterText(probeInfo, filter.getFilter());
    }

    /**
     * Displays info for {@link CoverFluidVoiding} related covers
     *
     * @param probeInfo the info to add the text to
     * @param voiding   the voiding cover to get data from
     */
    private static void fluidVoidingInfo(@NotNull IProbeInfo probeInfo, @NotNull CoverFluidVoiding voiding) {
        boolean bucketMode = voiding.getBucketMode() == CoverPump.BucketMode.BUCKET;
        String unit = lang(CoverDisplayHelper.fluidUnitKey(bucketMode));
        var container = voiding.getFluidFilterContainer();

        if (voiding instanceof CoverFluidVoidingAdvanced advanced) {
            VoidingMode mode = advanced.getVoidingMode();
            // do not display amount in overflow when a filter is present
            voidingText(probeInfo, mode, unit,
                    CoverDisplayHelper.scaleFluidAmount(advanced.getTransferAmount(), bucketMode),
                    CoverDisplayHelper.isWhitelistFilterActive(container.hasFilter(), container.isBlacklistFilter()));
        }
    }

    /**
     * Displays text for {@link CoverItemFilter} related covers
     *
     * @param probeInfo  the info to add the text to
     * @param itemFilter the filter to get data from
     */
    private static void itemFilterInfo(@NotNull IProbeInfo probeInfo, @NotNull CoverItemFilter itemFilter) {
        filterModeText(probeInfo, itemFilter.getFilterMode());
        itemFilterText(probeInfo, itemFilter.getFilter());
    }

    /**
     * Displays text for {@link CoverFluidFilter} related covers
     *
     * @param probeInfo   the info to add the text to
     * @param fluidFilter the filter to get data from
     */
    private static void fluidFilterInfo(@NotNull IProbeInfo probeInfo, @NotNull CoverFluidFilter fluidFilter) {
        filterModeText(probeInfo, fluidFilter.getFilterMode());
        fluidFilterText(probeInfo, fluidFilter.getFilter());
    }

    /**
     * Displays text for {@link CoverEnderFluidLink} related covers
     *
     * @param probeInfo      the info to add the text to
     * @param enderFluidLink the ender fluid link cover to get data from
     */
    private static void enderFluidLinkInfo(@NotNull IProbeInfo probeInfo, @NotNull CoverEnderFluidLink enderFluidLink) {
        transferRateText(probeInfo, enderFluidLink.getPumpMode(), " " + lang("cover.ender_fluid_link.transfer_unit"),
                CoverDisplayHelper.effectiveLinkRate(enderFluidLink.isIoEnabled(), enderFluidLink.isLinked(),
                        CoverEnderFluidLink.TRANSFER_RATE), 20);
        fluidFilterText(probeInfo, enderFluidLink.getFluidFilterContainer().getFilter());

        String colorLine = CoverDisplayHelper.formatLinkColorLine(enderFluidLink.getColorStr());
        if (colorLine != null) {
            probeInfo.text(colorLine);
        }
    }

    private static void enderIItemLinkInfo(@NotNull IProbeInfo probeInfo, @NotNull CoverEnderItemLink enderItemLink) {
        transferRateText(probeInfo, enderItemLink.getConveyorMode(), " " + lang("cover.ender_item_link.transfer_unit"),
                CoverDisplayHelper.effectiveLinkRate(enderItemLink.isIOEnabled(), enderItemLink.isLinked(),
                        CoverEnderItemLink.TRANSFER_RATE), 20);
        itemFilterText(probeInfo, enderItemLink.getItemFilterContainer().getFilter());

        String colorLine = CoverDisplayHelper.formatLinkColorLine(enderItemLink.getColorStr());
        if (colorLine != null) {
            probeInfo.text(colorLine);
        }
    }

    /**
     * Displays text for {@link IIOMode} covers
     *
     * @param probeInfo the info to add the text to
     * @param mode      the transfer mode of the cover
     * @param rateUnit  the unit of what is transferred
     * @param rate      the transfer rate of the mode
     */
    private static void transferRateText(@NotNull IProbeInfo probeInfo, @NotNull IIOMode mode, @NotNull String rateUnit,
                                         int rate, int updateTime) {
        probeInfo.text(CoverDisplayHelper.formatTransferRate(mode.isImport(), rateUnit, rate, updateTime));
    }

    /**
     * Displays text for {@link TransferMode} covers
     *
     * @param probeInfo the info to add the text to
     * @param mode      the transfer mode of the cover
     * @param rate      the transfer rate of the mode
     * @param hasFilter whether the cover has a filter installed
     */
    private static void transferModeText(@NotNull IProbeInfo probeInfo, @NotNull TransferMode mode,
                                         @NotNull String rateUnit, int rate, int updateTime, boolean hasFilter) {
        probeInfo.text(CoverDisplayHelper.formatTransferMode(mode.getName(), mode == TransferMode.TRANSFER_ANY,
                rateUnit, rate, updateTime, hasFilter));
    }

    /**
     * Displays text for {@link VoidingMode} covers
     *
     * @param probeInfo the info to add the text to
     * @param mode      the transfer mode of the cover
     * @param unit      the unit of what is transferred
     * @param amount    the transfer rate of the mode
     * @param hasFilter whether the cover has a filter in it or not
     */
    private static void voidingText(@NotNull IProbeInfo probeInfo, @NotNull VoidingMode mode, @NotNull String unit,
                                    int amount, boolean hasFilter) {
        probeInfo.text(CoverDisplayHelper.formatVoiding(mode.getName(), mode == VoidingMode.VOID_ANY,
                unit, amount, hasFilter));
    }

    /**
     * Displays text for {@link net.minecraft.util.IStringSerializable} covers
     *
     * @param probeInfo the info to add the text to
     * @param mode      the filter mode of the cover
     */
    private static void filterModeText(@NotNull IProbeInfo probeInfo, @NotNull IStringSerializable mode) {
        probeInfo.text(CoverDisplayHelper.formatFilterMode(mode.getName()));
    }

    /**
     * Displays text for {@link BaseFilter} item covers
     *
     * @param probeInfo the info to add the text to
     * @param filter    the filter to display info from
     */
    private static void itemFilterText(@NotNull IProbeInfo probeInfo, @Nullable BaseFilter filter) {
        if (filter instanceof OreDictionaryItemFilter) {
            String line = CoverDisplayHelper.formatOreDictFilterLine(((OreDictionaryItemFilter) filter).getExpression());
            if (line != null) {
                probeInfo.text(line);
            }
        } else if (filter instanceof SmartItemFilter smartItemFilter) {
            probeInfo.text(CoverDisplayHelper.formatSmartFilterLine(smartItemFilter.getFilteringMode().getName()));
        }
    }

    /**
     * Displays text for {@link BaseFilter} fluid covers
     *
     * @param probeInfo the info to add the text to
     * @param filter    the filter to display info from
     */
    private static void fluidFilterText(@NotNull IProbeInfo probeInfo, @Nullable BaseFilter filter) {
        // TODO If more unique fluid filtration is added, providers for it go here
    }

    private static String lang(String lang) {
        return CoverDisplayHelper.lang(lang);
    }

    @NotNull
    @Override
    protected Capability<CoverHolder> getCapability() {
        return GregtechTileCapabilities.CAPABILITY_COVER_HOLDER;
    }

    @Override
    public String getID() {
        return GTValues.MODID + ":coverable_provider";
    }

    @Override
    protected void addProbeInfo(@NotNull CoverHolder capability, @NotNull IProbeInfo probeInfo,
                                @NotNull EntityPlayer player, @NotNull TileEntity tileEntity,
                                @NotNull IProbeHitData data) {
        Cover cover = capability.getCoverAtSide(data.getSideHit());
        if (cover instanceof CoverConveyor conveyor) {
            conveyorInfo(probeInfo, conveyor);
        } else if (cover instanceof CoverPump coverPump) {
            pumpInfo(probeInfo, coverPump);
        } else if (cover instanceof CoverItemFilter itemFilter) {
            itemFilterInfo(probeInfo, itemFilter);
        } else if (cover instanceof CoverFluidFilter fluidFilter) {
            fluidFilterInfo(probeInfo, fluidFilter);
        } else if (cover instanceof CoverEnderFluidLink enderFluidLink) {
            enderFluidLinkInfo(probeInfo, enderFluidLink);
        } else if (cover instanceof CoverEnderItemLink enderItemLink) {
            enderIItemLinkInfo(probeInfo, enderItemLink);
        }
    }
}
