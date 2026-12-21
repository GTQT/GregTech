package gregtech.integration.jei;

import gregtech.api.GTValues;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Pure sorting, color-shading, grid-layout, and hit-test helpers shared across JEI categories and module registration.
 */
public final class JeiCategoryLayoutHelper {

    public static final int ORE_BYPRODUCT_SIFTER_START_INDEX = 28;

    private JeiCategoryLayoutHelper() {}

    public static int compareCategoryUids(@Nullable String uidA, @Nullable String uidB,
                                          @NotNull List<String> backIds, @NotNull List<String> frontIds) {
        int backA = backSortKey(uidA, backIds);
        int backB = backSortKey(uidB, backIds);
        int backCmp = Integer.compare(backA, backB);
        if (backCmp != 0) {
            return backCmp;
        }
        return Integer.compare(frontSortKey(uidA, frontIds), frontSortKey(uidB, frontIds));
    }

    private static int backSortKey(@Nullable String uid, @NotNull List<String> backIds) {
        int idx = uid == null ? -1 : backIds.indexOf(uid);
        return idx >= 0 ? idx : Integer.MIN_VALUE;
    }

    private static int frontSortKey(@Nullable String uid, @NotNull List<String> frontIds) {
        int idx = uid == null ? -1 : frontIds.indexOf(uid);
        return idx >= 0 ? idx : Integer.MAX_VALUE;
    }

    public static int compareMteNamespaces(@NotNull String namespaceA, @NotNull String namespaceB) {
        boolean isGtA = GTValues.MODID.equals(namespaceA);
        boolean isGtB = GTValues.MODID.equals(namespaceB);
        if (isGtA && !isGtB) {
            return -1;
        }
        if (!isGtA && isGtB) {
            return 1;
        }
        return namespaceA.compareTo(namespaceB);
    }

    public static int shadeColor(int base, int grey) {
        int clampedGrey = Math.max(0, Math.min(0xFF, grey));
        int red = ((base >> 16) & 0xFF) * clampedGrey / 0xFF;
        int green = ((base >> 8) & 0xFF) * clampedGrey / 0xFF;
        int blue = (base & 0xFF) * clampedGrey / 0xFF;
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    public static boolean isValidVoltageTier(int tier, int colorArrayLength) {
        return tier >= 0 && tier < colorArrayLength;
    }

    public static @NotNull int[][] computeIntCircuitPositions(int circuitMax, int slotSize,
                                                              int rowLength, int firstSlotScale) {
        if (circuitMax <= 0 || rowLength <= firstSlotScale || firstSlotScale <= 0) {
            return new int[0][];
        }
        int shortenedRowLength = rowLength - firstSlotScale;
        int topRightCount = Math.min(circuitMax, shortenedRowLength * firstSlotScale);
        int bottomCount = Math.max(0, circuitMax - topRightCount);
        int[][] positions = new int[topRightCount + bottomCount][2];
        for (int i = 0; i < topRightCount; i++) {
            positions[i][0] = slotSize * firstSlotScale + slotSize * (i % shortenedRowLength);
            positions[i][1] = slotSize * (i / shortenedRowLength);
        }
        for (int i = 0; i < bottomCount; i++) {
            positions[topRightCount + i][0] = slotSize * (i % rowLength);
            positions[topRightCount + i][1] = slotSize * firstSlotScale + slotSize * (i / rowLength);
        }
        return positions;
    }

    public static boolean shouldDrawOreByProductOutputSlot(int outputIndex, boolean outputExists, boolean hasSifter) {
        return outputExists || (outputIndex >= ORE_BYPRODUCT_SIFTER_START_INDEX && hasSifter);
    }

    public static @NotNull String layeredVeinLabelKey(int layerIndex) {
        switch (layerIndex) {
            case 0:
                return "gregtech.jei.ore.primary_1";
            case 1:
                return "gregtech.jei.ore.secondary_1";
            case 2:
                return "gregtech.jei.ore.between_1";
            case 3:
                return "gregtech.jei.ore.sporadic_1";
            default:
                return "";
        }
    }

    public static @Nullable String findFluidVeinTooltipKey(int mouseX, int mouseY, int leftPadding,
                                                           int startY, int fontHeight, @Nullable int[] lineWidths) {
        if (lineWidths == null || lineWidths.length < 6) {
            return null;
        }
        if (isPointWithinRange(leftPadding, startY, lineWidths[0], fontHeight, mouseX, mouseY)) {
            return "gregtech.jei.fluid.weight_hover";
        }
        if (isPointWithinRange(leftPadding, startY + fontHeight + 1, lineWidths[1], fontHeight + 1, mouseX, mouseY)) {
            return "gregtech.jei.fluid.min_hover";
        }
        if (isPointWithinRange(leftPadding, startY + 2 * fontHeight + 1, lineWidths[2], fontHeight + 1, mouseX, mouseY)) {
            return "gregtech.jei.fluid.max_hover";
        }
        if (isPointWithinRange(leftPadding, startY + 3 * fontHeight + 1, lineWidths[3], fontHeight + 1, mouseX, mouseY)) {
            return "gregtech.jei.fluid.dep_chance_hover";
        }
        if (isPointWithinRange(leftPadding, startY + 4 * fontHeight + 1, lineWidths[4], fontHeight + 1, mouseX, mouseY)) {
            return "gregtech.jei.fluid.dep_amount_hover";
        }
        if (isPointWithinRange(leftPadding, startY + 5 * fontHeight + 1, lineWidths[5], fontHeight + 1, mouseX, mouseY)) {
            return "gregtech.jei.fluid.dep_yield_hover";
        }
        return null;
    }

    public static boolean isPointWithinRange(int initialX, int initialY, int width, int height,
                                             int pointX, int pointY) {
        return initialX <= pointX && pointX <= initialX + width &&
                initialY <= pointY && pointY <= initialY + height;
    }

    /**
     * Evaluates visibility for Material Tree arrows against the 29 prefix presence flags.
     */
    public static boolean isMaterialTreeArrowVisible(int arrowIndex, @Nullable List<Boolean> e) {
        if (e == null || e.size() < 29) {
            return false;
        }
        switch (arrowIndex) {
            case 0: return e.get(0) && e.get(1);
            case 1: return e.get(1) && e.get(2);
            case 2: return !e.get(5) && !e.get(6) && e.get(1) && e.get(7);
            case 3: return e.get(1) && e.get(4);
            case 4: return !e.get(4) && e.get(1) && (e.get(5) || e.get(6));
            case 5: return e.get(4) && e.get(5);
            case 6: return e.get(7) && (e.get(5) || e.get(6));
            case 7: return e.get(5) && e.get(8);
            case 8: return e.get(9) && (e.get(5) || e.get(6));
            case 9: return e.get(5) && e.get(10);
            case 10: return e.get(5) && e.get(11);
            case 11: return !e.get(8) && e.get(5) && e.get(12);
            case 12: return e.get(7) && e.get(11);
            case 13: return e.get(8) && e.get(3);
            case 14: return e.get(8) && e.get(12);
            case 15: return e.get(9) && e.get(13);
            case 16: return e.get(9) && e.get(18);
            case 17: return e.get(9) && e.get(19);
            case 18: return e.get(9) && e.get(22);
            case 19: return e.get(9) && e.get(23);
            case 20: return e.get(9) && e.get(25);
            case 21: return e.get(9) && e.get(26);
            case 22: return e.get(10) && e.get(14);
            case 23: return e.get(11) && (e.get(15) || e.get(16));
            case 24: return e.get(11) && e.get(19);
            case 25: return e.get(11) && e.get(20);
            case 26: return e.get(11) && e.get(23);
            case 27: return e.get(11) && e.get(24);
            case 28: return e.get(11) && e.get(27);
            case 29: return e.get(11) && e.get(28);
            case 30: return e.get(18) && e.get(17);
            case 31: return e.get(22) && e.get(21);
            default: return false;
        }
    }
}
