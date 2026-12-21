package gregtech.integration.theoneprobe.provider;

import gregtech.api.util.TextFormattingUtil;

import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.IProbeInfo;
import mcjty.theoneprobe.api.TextStyleClass;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Pure formatting and mode-selection helper for {@link CoverInfoProvider}.
 */
public final class CoverDisplayHelper {

    private CoverDisplayHelper() {}

    public static @NotNull String lang(@NotNull String key) {
        return IProbeInfo.STARTLOC + key + IProbeInfo.ENDLOC;
    }

    public static @NotNull String formatTransferRate(boolean isImport, @NotNull String rateUnit,
                                                     int rate, int updateTime) {
        String modeText = isImport ? lang("gregtech.top.mode.import") : lang("gregtech.top.mode.export");
        return TextStyleClass.OK + modeText + " " + TextStyleClass.LABEL +
                TextFormattingUtil.formatNumbers(rate) + rateUnit + updateTime + "tick";
    }

    public static @NotNull String formatTransferMode(@NotNull String modeNameKey, boolean isTransferAny,
                                                     @NotNull String rateUnit, int rate, int updateTime,
                                                     boolean hasFilter) {
        String text = TextStyleClass.OK + lang(modeNameKey);
        if (!hasFilter && !isTransferAny) {
            text += TextStyleClass.LABEL + " " + TextFormattingUtil.formatNumbers(rate) + " " +
                    rateUnit + updateTime + "tick";
        }
        return text;
    }

    public static @NotNull String formatVoiding(@NotNull String modeNameKey, boolean isVoidAny,
                                                @NotNull String unit, int amount, boolean hasFilter) {
        String text = TextFormatting.RED + lang(modeNameKey);
        if (!isVoidAny && !hasFilter) {
            text += " " + TextFormattingUtil.formatNumbers(amount) + " " + unit;
        }
        return text;
    }

    public static @NotNull String formatFilterMode(@NotNull String modeNameKey) {
        return TextStyleClass.WARNING + lang(modeNameKey);
    }

    public static @Nullable String formatOreDictFilterLine(@Nullable String expression) {
        if (expression == null || expression.isEmpty()) {
            return null;
        }
        return TextStyleClass.INFO + lang("gregtech.top.filter.label") + expression;
    }

    public static @NotNull String formatSmartFilterLine(@NotNull String filteringModeKey) {
        return TextStyleClass.INFO + lang("gregtech.top.filter.label") + lang(filteringModeKey);
    }

    public static @Nullable String formatLinkColorLine(@Nullable String colorStr) {
        if (colorStr == null || colorStr.isEmpty()) {
            return null;
        }
        return TextStyleClass.INFO + lang("gregtech.top.link_cover.color") + " " + colorStr;
    }

    public static int scaleFluidAmount(int amountMb, boolean bucketMode) {
        return bucketMode ? amountMb / 1000 : amountMb;
    }

    public static @NotNull String pumpRateUnitKey(boolean bucketMode) {
        return bucketMode ? "cover.bucket.mode.bucket_rate" : "cover.bucket.mode.milli_bucket_rate";
    }

    public static @NotNull String fluidUnitKey(boolean bucketMode) {
        return bucketMode ? "gregtech.top.unit.fluid_buckets" : "gregtech.top.unit.fluid_milibuckets";
    }

    public static int effectiveLinkRate(boolean ioEnabled, boolean linked, int baseRate) {
        return ioEnabled && linked ? baseRate : 0;
    }

    public static boolean shouldShowRegularRate(boolean isSpecialized, boolean isTransferAny) {
        return !isSpecialized || isTransferAny;
    }

    public static boolean isWhitelistFilterActive(boolean hasFilter, boolean isBlacklist) {
        return hasFilter && !isBlacklist;
    }
}
