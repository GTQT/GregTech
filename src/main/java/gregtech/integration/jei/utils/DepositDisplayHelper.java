package gregtech.integration.jei.utils;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Pure formatting, wrapping, hit-testing, and key-normalization helper for JEI utilities.
 */
public final class DepositDisplayHelper {

    public static final int DEFAULT_PAGE_WIDTH = 176;
    public static final int INTERACTABLE_TEXT_HEIGHT = 10;

    private DepositDisplayHelper() {}

    public static final class PositionedLabel {

        public final @NotNull String text;
        public final int x;
        public final int y;

        public PositionedLabel(@NotNull String text, int x, int y) {
            this.text = text;
            this.x = x;
            this.y = y;
        }
    }

    public static @NotNull String formatDimensionToken(int dimId, @Nullable String dimName, boolean isLast) {
        StringBuilder sb = new StringBuilder().append(dimId);
        if (dimName != null) {
            sb.append(" (").append(dimName).append(')');
        }
        if (!isLast) {
            sb.append(", ");
        }
        return sb.toString();
    }

    public static @NotNull List<PositionedLabel> layoutDimensionLines(@Nullable int[] dimensionIDs,
                                                                      @NotNull IntFunction<String> nameLookup,
                                                                      @NotNull ToIntFunction<String> widthMeasure,
                                                                      int startX, int startY, int initialX,
                                                                      int pageWidth, int lineHeight) {
        if (dimensionIDs == null || dimensionIDs.length == 0) {
            return Collections.emptyList();
        }
        List<PositionedLabel> labels = new ArrayList<>(dimensionIDs.length);
        int cursorX = initialX;
        int cursorY = startY;
        for (int i = 0; i < dimensionIDs.length; i++) {
            String token = formatDimensionToken(dimensionIDs[i], nameLookup.apply(dimensionIDs[i]),
                    i == dimensionIDs.length - 1);
            int width = widthMeasure.applyAsInt(token);
            if (width > (pageWidth - cursorX)) {
                cursorY += lineHeight;
                cursorX = startX;
            }
            labels.add(new PositionedLabel(token, cursorX, cursorY));
            cursorX += width;
        }
        return labels;
    }

    public static boolean isBiomeModified(int modifier) {
        return modifier != 0;
    }

    public static int computeModifiedBiomeWeight(int originalWeight, int modifier) {
        return originalWeight + modifier;
    }

    public static boolean isBiomeNoSpawn(int finalWeight) {
        return finalWeight <= 0;
    }

    public static @NotNull String stripTrailingSlotCountAndVoltage(@NotNull String tierlessKey,
                                                                   @NotNull Predicate<String> isVoltageName) {
        int dot = tierlessKey.lastIndexOf('.');
        if (dot <= 0) {
            return tierlessKey;
        }
        if (!isAllDigits(tierlessKey.substring(dot + 1))) {
            return tierlessKey;
        }
        String withoutCount = tierlessKey.substring(0, dot);
        int voltageDot = withoutCount.lastIndexOf('.');
        if (voltageDot <= 0) {
            return tierlessKey;
        }
        if (!isVoltageName.test(withoutCount.substring(voltageDot + 1))) {
            return tierlessKey;
        }
        return withoutCount.substring(0, voltageDot);
    }

    public static boolean isAllDigits(@NotNull String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    public static @NotNull String formatSubtypeKey(int metadata, @Nullable String additionalData) {
        return metadata + ";" + (additionalData == null ? "" : additionalData);
    }

    public static boolean isWithinInclusiveRect(int mouseX, int mouseY, float x, float y, int width, int height) {
        return mouseX >= x && mouseY >= y && mouseX <= x + width && mouseY <= y + height;
    }

    public static int computeInteractableTextX(int x, int textWidth, boolean invertX, int recipeWidth) {
        return invertX ? recipeWidth - x - textWidth : x;
    }

    public static boolean isHoveringInteractableText(int mouseX, int mouseY, int x, int y, int textWidth,
                                                     boolean invertX, int recipeWidth) {
        if (mouseY < y || mouseY > y + INTERACTABLE_TEXT_HEIGHT) {
            return false;
        }
        if (invertX) {
            return recipeWidth - textWidth - x <= mouseX && mouseX <= recipeWidth - x;
        }
        return mouseX >= x && mouseX <= x + textWidth;
    }
}
