package gregtech.integration.theoneprobe.provider;

import gregtech.api.recipes.logic.CrossRecipeParallelScheduler.MergedSlotDisplay;
import gregtech.api.util.TextFormattingUtil;

import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.TextStyleClass;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Shared pure progress-bar and cross-recipe parallel slot formatting for
 * {@link WorkableInfoProvider} and {@link MultiblockThreadProvider}.
 */
public final class WorkableProgressHelper {

    public static final int DEFAULT_MAX_SLOT_DISPLAY = 2;
    public static final int COLOR_ACTIVE_WORK = 0xFF4CBB17;
    public static final int COLOR_ACTIVE_COMPUTATION = 0xFF00D4CE;
    public static final int COLOR_PAUSED = 0xFFBB1C28;

    private WorkableProgressHelper() {}

    public static final class ProgressDisplay {

        public final int current;
        public final int max;
        public final @NotNull String suffix;
        public final int color;
        public final boolean visible;

        public ProgressDisplay(int current, int max, @NotNull String suffix, int color, boolean visible) {
            this.current = current;
            this.max = max;
            this.suffix = suffix;
            this.color = color;
            this.visible = visible;
        }
    }

    public static @NotNull ProgressDisplay buildDurationProgress(int currentProgress, int maxProgress,
                                                                 boolean workingEnabled) {
        int color = workingEnabled ? COLOR_ACTIVE_WORK : COLOR_PAUSED;
        if (maxProgress <= 0) {
            return new ProgressDisplay(0, 0, "", color, false);
        }
        int clampedCurrent = Math.max(0, currentProgress);
        if (maxProgress < 20) {
            return new ProgressDisplay(clampedCurrent, maxProgress, " / " + maxProgress + " t", color, true);
        }
        int displayCurrent = Math.round(clampedCurrent / 20.0F);
        int displayMax = Math.round(maxProgress / 20.0F);
        String suffix = " / " + TextFormattingUtil.formatNumbers(displayMax) + " s";
        return new ProgressDisplay(displayCurrent, displayMax, suffix, color, true);
    }

    public static @NotNull ProgressDisplay buildComputationProgress(int currentProgress, int maxProgress,
                                                                    boolean workingEnabled) {
        int color = workingEnabled ? COLOR_ACTIVE_COMPUTATION : COLOR_PAUSED;
        return new ProgressDisplay(Math.max(0, currentProgress), Math.max(0, maxProgress),
                " / " + maxProgress + " CWU", color, maxProgress > 0);
    }

    public static @NotNull List<String> buildMergedSlotLines(@Nullable List<MergedSlotDisplay> mergedSlots,
                                                             int maxDisplay) {
        if (mergedSlots == null || mergedSlots.isEmpty() || maxDisplay <= 0) {
            return Collections.emptyList();
        }
        List<String> lines = new ArrayList<>(Math.min(mergedSlots.size(), maxDisplay) + 1);
        int displayed = 0;
        for (MergedSlotDisplay merged : mergedSlots) {
            if (displayed >= maxDisplay) {
                lines.add(TextStyleClass.INFO + TextFormatting.GRAY.toString() + "...");
                break;
            }
            lines.add(TextStyleClass.INFO + formatMergedSlotLine(merged));
            displayed++;
        }
        return lines;
    }

    public static @NotNull String formatMergedSlotLine(@NotNull MergedSlotDisplay merged) {
        return formatMergedSlotLine(merged.slotIndex, merged.recipeName, merged.progress, merged.maxProgress,
                merged.totalParallelCount, merged.totalOperations);
    }

    public static @NotNull String formatMergedSlotLine(int slotIndex, @Nullable String recipeName,
                                                       int progress, int maxProgress,
                                                       int totalParallelCount, int totalOperations) {
        float percent = maxProgress > 0 ? (float) progress / maxProgress * 100.0F : 0.0F;
        int displayCount = Math.max(totalParallelCount, totalOperations);
        boolean isBatched = totalOperations > totalParallelCount;

        StringBuilder sb = new StringBuilder();
        sb.append(TextFormatting.GRAY).append("  #").append(slotIndex + 1).append(": ");

        if (recipeName != null && !recipeName.isEmpty()) {
            sb.append(TextFormatting.YELLOW).append(recipeName);
            if (displayCount > 1) {
                sb.append(TextFormatting.AQUA).append(" x").append(displayCount);
                if (isBatched) {
                    int batchFactor = totalOperations / Math.max(1, totalParallelCount);
                    sb.append(TextFormatting.GOLD).append("(×").append(batchFactor).append(")");
                }
            }
            sb.append(TextFormatting.GRAY).append(" - ");
        }

        sb.append(TextFormatting.WHITE);
        if (maxProgress < 20) {
            sb.append(progress).append("/").append(maxProgress).append("t");
        } else {
            sb.append(String.format(Locale.ROOT, "%.1fs/%.1fs", progress / 20.0F, maxProgress / 20.0F));
        }
        sb.append(TextFormatting.GRAY).append(String.format(Locale.ROOT, " (%.0f%%)", percent));
        return sb.toString();
    }
}
