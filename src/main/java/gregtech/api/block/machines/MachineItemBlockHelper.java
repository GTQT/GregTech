package gregtech.api.block.machines;

import gregtech.api.GTValues;
import gregtech.api.pipenet.tile.IPipeTile;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Pure Java 8 helper for {@link MachineItemBlock} creative tabs, fluid containers, pipe-port attachment, and tooltips
 * with zero static initialization.
 */
public final class MachineItemBlockHelper {

    public static final int CONTAINER_DRAIN_AMOUNT = 1000;

    private MachineItemBlockHelper() {}

    public static void validateAdditionalCreativeTab(@Nullable CreativeTabs creativeTab,
                                                     @Nullable CreativeTabs defaultMachinesTab,
                                                     @Nullable CreativeTabs searchTab) {
        if (creativeTab == null) {
            throw new NullPointerException("creativeTab");
        }
        if (creativeTab == defaultMachinesTab) {
            throw new IllegalArgumentException("Adding " + defaultMachinesTab.tabLabel +
                    " as additional creative tab is redundant.");
        }
        if (creativeTab == searchTab) {
            throw new IllegalArgumentException(
                    "Adding " + searchTab.tabLabel + " as additional creative tab is redundant.");
        }
    }

    @NotNull
    public static CreativeTabs[] buildCreativeTabs(@NotNull Set<CreativeTabs> additionalTabs,
                                                   @Nullable CreativeTabs primaryTab) {
        CreativeTabs[] tabs = additionalTabs.toArray(new CreativeTabs[additionalTabs.size() + 1]);
        tabs[tabs.length - 1] = primaryTab;
        return tabs;
    }

    @NotNull
    public static BlockPos resolveClickedPipePos(@NotNull BlockPos placedPos, @NotNull EnumFacing clickedSide) {
        return placedPos.offset(clickedSide.getOpposite());
    }

    public static boolean connectPipeIfAllowed(@Nullable IPipeTile<?, ?> pipe, @NotNull EnumFacing side) {
        if (pipe == null) {
            return false;
        }
        pipe.onNeighborChanged(side);
        if (pipe.canConnectToNeighbor(side)) {
            pipe.setConnection(side, true, false);
            return true;
        }
        return false;
    }

    @NotNull
    public static String resolveCreatorModId(@Nullable ResourceLocation metaTileEntityId) {
        return metaTileEntityId == null ? GTValues.MODID : metaTileEntityId.getNamespace();
    }

    public static boolean hasMultipleDistinctFluids(@NotNull IFluidHandlerItem handler) {
        IFluidTankProperties[] props = handler.getTankProperties();
        if (props == null) {
            return false;
        }
        FluidStack firstFluid = null;
        for (int i = 0; i < props.length; i++) {
            FluidStack contents = props[i].getContents();
            if (contents == null || contents.amount <= 0) {
                continue;
            }
            if (firstFluid == null) {
                firstFluid = contents;
            } else if (!firstFluid.isFluidEqual(contents)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasFluidContainerItem(@Nullable IFluidHandlerItem handler) {
        return handler != null && !hasMultipleDistinctFluids(handler);
    }

    public static boolean tryDrainFluidContainer(@Nullable IFluidHandlerItem handler) {
        if (handler == null) {
            return false;
        }
        FluidStack drained = handler.drain(CONTAINER_DRAIN_AMOUNT, true);
        return drained != null && drained.amount == CONTAINER_DRAIN_AMOUNT;
    }

    @NotNull
    public static String buildTooltipKey(@NotNull String metaName) {
        return metaName + ".tooltip";
    }

    public static boolean shouldCheckTierlessTooltip(@NotNull String tooltipLocale,
                                                     @Nullable String tierlessTooltipLocale) {
        return tierlessTooltipLocale != null && !tooltipLocale.equals(tierlessTooltipLocale);
    }

    @NotNull
    public static String formatDebugMetaTileEntityId(@NotNull ResourceLocation metaTileEntityId) {
        return "MetaTileEntity Id: " + metaTileEntityId;
    }
}
