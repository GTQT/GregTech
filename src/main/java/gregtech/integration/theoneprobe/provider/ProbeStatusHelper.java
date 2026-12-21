package gregtech.integration.theoneprobe.provider;

import gregtech.api.GTValues;
import gregtech.api.util.GTUtility;
import gregtech.api.util.TextFormattingUtil;

import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.TextStyleClass;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure bitmask decoding and status text formatting helper for maintenance, color-channel,
 * recipe-logic, transformer, and long-distance pipe TOP providers.
 */
public final class ProbeStatusHelper {

    public static final int MAINTENANCE_PROBLEM_COUNT = 6;

    private ProbeStatusHelper() {}

    public static @NotNull int[] missingMaintenanceToolIndices(int problemBitmask) {
        int count = 0;
        for (int i = 0; i < MAINTENANCE_PROBLEM_COUNT; i++) {
            if (((problemBitmask >> i) & 1) == 0) {
                count++;
            }
        }
        int[] missing = new int[count];
        int idx = 0;
        for (int i = 0; i < MAINTENANCE_PROBLEM_COUNT; i++) {
            if (((problemBitmask >> i) & 1) == 0) {
                missing[idx++] = i;
            }
        }
        return missing;
    }

    public static @Nullable String maintenanceToolKey(int problemIndex) {
        switch (problemIndex) {
            case 0:
                return "gregtech.top.maintenance.wrench";
            case 1:
                return "gregtech.top.maintenance.screwdriver";
            case 2:
                return "gregtech.top.maintenance.soft_mallet";
            case 3:
                return "gregtech.top.maintenance.hard_hammer";
            case 4:
                return "gregtech.top.maintenance.wire_cutter";
            case 5:
                return "gregtech.top.maintenance.crowbar";
            default:
                return null;
        }
    }

    public static @NotNull String formatColorChannelEntry(@Nullable TextFormatting formatting,
                                                          @NotNull String dyeName) {
        String token = "{*item.dyePowder." + dyeName + ".name*}";
        return formatting == null ? token : formatting + token;
    }

    public static @Nullable String formatColorChannelSummary(@Nullable List<String> channelEntries,
                                                             boolean hasUncolored) {
        if (channelEntries == null || channelEntries.isEmpty()) {
            return null;
        }
        List<String> entries = new ArrayList<>(channelEntries.size() + (hasUncolored ? 1 : 0));
        entries.addAll(channelEntries);
        if (hasUncolored) {
            entries.add(TextFormatting.GRAY + "{*gregtech.top.color_channel.uncolored*}");
        }
        return TextStyleClass.INFO + "{*gregtech.top.color_channel*} " +
                String.join(TextFormatting.GRAY + ", ", entries);
    }

    public static @NotNull String formatRecipeEnergyValue(long eut, boolean isSteam, boolean isHeat,
                                                          @Nullable String steamUnlocalizedName) {
        if (isHeat) {
            return TextFormatting.AQUA + TextFormattingUtil.formatNumbers(eut) +
                    TextStyleClass.INFO + " H/t 热量";
        }
        if (isSteam && steamUnlocalizedName != null) {
            return TextFormatting.AQUA + TextFormattingUtil.formatNumbers(eut) +
                    TextStyleClass.INFO + " L/t {*" + steamUnlocalizedName + "*}";
        }
        return TextFormatting.RED + TextFormattingUtil.formatNumbers(eut) + TextStyleClass.INFO +
                " EU/t" + TextFormatting.GREEN +
                " (" + GTValues.VOCNF[GTUtility.getOCTierByVoltage(eut)] + TextFormatting.GREEN + ")";
    }

    public static boolean shouldDisplayParallel(boolean active, int parallelLimit) {
        return active && parallelLimit > 1 && parallelLimit < Integer.MAX_VALUE;
    }

    public static @NotNull String formatTierAmperage(long voltage, long amperage) {
        return GTValues.VNF[GTUtility.getTierByVoltage(voltage)] +
                TextFormatting.GREEN + " (" + TextFormattingUtil.formatNumbers(amperage) + "A)";
    }

    public static @NotNull String formatTransformerDirection(boolean inverted,
                                                             @NotNull String input,
                                                             @NotNull String output) {
        String direction = inverted
                ? TextFormatting.RED + "{*gregtech.top.transform_up*} " + TextFormatting.RESET
                : TextFormatting.GREEN + "{*gregtech.top.transform_down*} " + TextFormatting.RESET;
        return TextStyleClass.INFO + direction + input + " -> " + output;
    }

    public static @Nullable String formatLdEndpointCoords(boolean isInput, boolean isOutput,
                                                          int x, int y, int z) {
        String prefix;
        if (isInput) {
            prefix = "{*gregtech.top.ld_pipe_input_endpoint*}";
        } else if (isOutput) {
            prefix = "{*gregtech.top.ld_pipe_output_endpoint*}";
        } else {
            return null;
        }
        return TextStyleClass.INFO + prefix +
                TextStyleClass.INFO + " x: " + TextStyleClass.OK + x +
                TextStyleClass.INFO + " y: " + TextStyleClass.OK + y +
                TextStyleClass.INFO + " z: " + TextStyleClass.OK + z;
    }
}
