package gregtech.api.util;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiFunction;

/**
 * GT5U-compatible advanced prospection data stored on a data stick.
 */
public final class AdvancedProspectionData {

    public static final String RAW_TITLE = "Raw Prospection Data";
    public static final String ANALYZED_TITLE = "Analyzed Prospection Data";

    private static final String TAG_TITLE = "title";
    private static final String TAG_AUTHOR = "author";
    private static final String TAG_PAGES = "pages";
    private static final String TAG_TIER = "prospection_tier";
    private static final String TAG_POS = "prospection_pos";
    private static final String TAG_ORES = "prospection_ores";
    private static final String TAG_OILS = "prospection_oils";
    private static final String TAG_OILS_POS = "prospection_oils_pos";
    private static final String TAG_RADIUS = "prospection_radius";
    private static final String TAG_DIM = "prospection_dim";
    private static final String TAG_X = "prospection_x";
    private static final String TAG_Y = "prospection_y";
    private static final String TAG_Z = "prospection_z";

    private AdvancedProspectionData() {}

    public static void writeRaw(ItemStack stack, int tier, int x, int y, int z, int dimension,
                                List<String> oils, List<String> ores, int radius) {
        NBTTagCompound tag = GTUtility.getOrCreateNbtCompound(stack);
        tag.setString(TAG_TITLE, RAW_TITLE);
        tag.removeTag(TAG_AUTHOR);
        tag.removeTag(TAG_PAGES);
        tag.setByte(TAG_TIER, (byte) tier);
        tag.setInteger(TAG_DIM, dimension);
        tag.setInteger(TAG_X, x);
        tag.setInteger(TAG_Y, y);
        tag.setInteger(TAG_Z, z);
        tag.setString(TAG_POS, formatPosition(dimension, x, y, z));

        Collections.sort(ores);
        tag.setString(TAG_ORES, String.join("|", ores));

        List<String> transformedOils = new ArrayList<>(oils.size());
        for (String oil : oils) {
            String[] stats = oil.split(",");
            if (stats.length >= 3) {
                transformedOils.add(stats[0] + ": " + stats[1] + "L " + stats[2]);
            } else {
                transformedOils.add(oil);
            }
        }
        tag.setString(TAG_OILS, String.join("|", transformedOils));
        tag.setString(TAG_OILS_POS, getOilPositionString(x, z));
        tag.setString(TAG_RADIUS, String.valueOf(radius));
    }

    public static boolean isRaw(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && RAW_TITLE.equals(tag.getString(TAG_TITLE)) && tag.hasKey(TAG_TIER);
    }

    public static boolean hasPages(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasKey(TAG_PAGES, Constants.NBT.TAG_LIST);
    }

    public static String getTitle(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? "" : tag.getString(TAG_TITLE);
    }

    public static String getAuthor(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? "" : tag.getString(TAG_AUTHOR);
    }

    public static NBTTagList getPages(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? new NBTTagList() : tag.getTagList(TAG_PAGES, Constants.NBT.TAG_STRING);
    }

    public static String getPosition(ItemStack stack, BiFunction<String, Object[], String> localizer) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? "" : getLocalizedPosition(tag, localizer);
    }

    /**
     * Builds a display-only copy with pages localized by the client. The stored NBT stays compatible.
     */
    public static ItemStack createLocalizedDisplayCopy(ItemStack stack,
                                                       BiFunction<String, Object[], String> localizer) {
        ItemStack copy = stack.copy();
        NBTTagCompound tag = copy.getTagCompound();
        if (tag == null) return copy;

        String position = getLocalizedPosition(tag, localizer);
        String radius = tag.getString(TAG_RADIUS);
        String[] ores = splitList(tag.getString(TAG_ORES));
        String[] oils = splitList(tag.getString(TAG_OILS));
        String oilsPosition = tag.getString(TAG_OILS_POS);

        NBTTagList pages = new NBTTagList();
        pages.appendTag(new NBTTagString(localizer.apply("behavior.data_item.prospection.page.front",
                new Object[]{position, oils == null ? "0" : String.valueOf(oils.length), radius})));

        if (ores != null) {
            for (int i = 0; i < ores.length; i++) {
                ores[i] = localizeOreLine(ores[i], localizer);
            }
            fillLocalizedBookWithList(pages, "behavior.data_item.prospection.page.ores", "\n", 7, ores, localizer);
        }
        if (oils != null) {
            for (int i = 0; i < oils.length; i++) {
                oils[i] = localizeOilLine(oils[i], localizer);
            }
            fillLocalizedBookWithList(pages, "behavior.data_item.prospection.page.oils", "\n", 9, oils, localizer);
        }

        pages.appendTag(new NBTTagString(localizer.apply("behavior.data_item.prospection.page.grid",
                new Object[0])));
        pages.appendTag(new NBTTagString(localizer.apply("behavior.data_item.prospection.page.oil_location",
                new Object[]{oilsPosition})));
        tag.setString(TAG_TITLE, localizer.apply("behavior.data_item.prospection.analyzed_title", new Object[0]));
        tag.setString(TAG_AUTHOR, position);
        tag.setTag(TAG_PAGES, pages);
        return copy;
    }

    private static String[] splitList(String value) {
        return value.isEmpty() ? null : value.split("\\|");
    }

    private static String getLocalizedPosition(NBTTagCompound tag,
                                               BiFunction<String, Object[], String> localizer) {
        if (tag.hasKey(TAG_DIM) && tag.hasKey(TAG_X) && tag.hasKey(TAG_Y) && tag.hasKey(TAG_Z)) {
            return localizer.apply("behavior.data_item.prospection.page.position", new Object[]{
                    tag.getInteger(TAG_DIM), tag.getInteger(TAG_X), tag.getInteger(TAG_Y), tag.getInteger(TAG_Z)});
        }
        String position = tag.getString(TAG_POS);
        String[] lines = position.split("\\n");
        if (lines.length >= 2 && lines[0].startsWith("Dim:")) {
            String[] coordinates = lines[1].split("\\s+");
            if (coordinates.length == 3 && coordinates[0].startsWith("X: ") &&
                    coordinates[1].startsWith("Y: ") && coordinates[2].startsWith("Z: ")) {
                try {
                    return localizer.apply("behavior.data_item.prospection.page.position", new Object[]{
                            Integer.parseInt(lines[0].substring("Dim:".length()).trim()),
                            Integer.parseInt(coordinates[0].substring("X: ".length())),
                            Integer.parseInt(coordinates[1].substring("Y: ".length())),
                            Integer.parseInt(coordinates[2].substring("Z: ".length()))});
                } catch (NumberFormatException ignored) {
                    // Fall through to the old text form.
                }
            }
        }
        return position.replace('\n', ' ').replace('\r', ' ');
    }

    private static String localizeOreLine(String line, BiFunction<String, Object[], String> localizer) {
        if (line.endsWith(" --------")) {
            return localizer.apply("behavior.data_item.prospection.page.ore_separator",
                    new Object[]{line.substring(0, line.length() - " --------".length())});
        }
        int separator = line.indexOf(" has ");
        if (separator > 0) {
            String[] coords = line.substring(0, separator).split(",");
            if (coords.length == 2) {
                return localizer.apply("behavior.data_item.prospection.page.ore_line", new Object[]{
                        coords[0], coords[1], line.substring(separator + " has ".length())});
            }
        }
        return line;
    }

    private static String localizeOilLine(String line, BiFunction<String, Object[], String> localizer) {
        int indexEnd = line.indexOf(": ");
        int amountEnd = line.indexOf("L ", indexEnd + 2);
        if (indexEnd > 0 && amountEnd > indexEnd) {
            return localizer.apply("behavior.data_item.prospection.page.oil_line", new Object[]{
                    line.substring(0, indexEnd), line.substring(indexEnd + 2, amountEnd),
                    line.substring(amountEnd + 2)});
        }
        return line;
    }

    private static void fillLocalizedBookWithList(NBTTagList book, String pageHeaderKey, String delimiter,
                                                  int itemsPerPage, String[] list,
                                                  BiFunction<String, Object[], String> localizer) {
        int totalPages = list.length / itemsPerPage + (list.length % itemsPerPage > 0 ? 1 : 0);
        int page = 0;
        StringBuilder pageText;
        do {
            pageText = new StringBuilder();
            for (int i = page * itemsPerPage; i < (page + 1) * itemsPerPage && i < list.length; i++) {
                if (pageText.length() > 0) pageText.append(delimiter);
                pageText.append(list[i]);
            }
            if (pageText.length() > 0) {
                String counter = totalPages > 1 ? String.format(" %d/%d", page + 1, totalPages) : "";
                String header = localizer.apply(pageHeaderKey, new Object[]{counter});
                book.appendTag(new NBTTagString(header + pageText));
            }
            page++;
        } while (pageText.length() > 0);
    }

    /**
     * Converts the raw prospection fields into the page list expected by the scanner/printed book.
     */
    public static void convertToAnalyzed(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null || !tag.hasKey(TAG_TIER)) return;

        String position = tag.getString(TAG_POS);
        String radius = tag.getString(TAG_RADIUS);
        String oresString = tag.getString(TAG_ORES);
        String oilsString = tag.getString(TAG_OILS);
        String oilsPos = tag.getString(TAG_OILS_POS);

        String[] ores = oresString.isEmpty() ? null : oresString.split("\\|");
        String[] oils = oilsString.isEmpty() ? null : oilsString.split("\\|");

        NBTTagList pages = new NBTTagList();
        pages.appendTag(new NBTTagString(getFrontPage(position, oils == null ? "0" : String.valueOf(oils.length),
                radius)));
        if (ores != null) {
            fillBookWithList(pages, "Ores Found %s\n\n", "\n", 7, ores);
        }
        if (oils != null) {
            fillBookWithList(pages, "Oils%s\n\n", "\n", 9, oils);
        }
        pages.appendTag(new NBTTagString(getGridPage()));
        pages.appendTag(new NBTTagString(getOilLocationPage(oilsPos)));

        tag.setString(TAG_TITLE, ANALYZED_TITLE);
        tag.setString(TAG_AUTHOR, position);
        tag.setTag(TAG_PAGES, pages);
    }

    public static String formatPosition(int dimension, int x, int y, int z) {
        return "Dim: " + dimension + "\nX: " + x + " Y: " + y + " Z: " + z;
    }

    public static String getOilPositionString(int x, int z) {
        int fieldX = Math.floorDiv(x, 16 * 8) * 16 * 8;
        int fieldZ = Math.floorDiv(z, 16 * 8) * 16 * 8;
        String result = "X: " + fieldX + " Z: " + fieldZ + "\n";
        int xOff = (x - fieldX) / 16;
        int xOffRemain = 7 - xOff;
        int zOff = (z - fieldZ) / 16;
        int zOffRemain = 7 - zOff;

        for (; zOff > 0; zOff--) result = result.concat("--------\n");
        for (; xOff > 0; xOff--) result = result.concat("-");
        result = result.concat("P");
        for (; xOffRemain > 0; xOffRemain--) result = result.concat("-");
        result = result.concat("\n");
        for (; zOffRemain > 0; zOffRemain--) result = result.concat("--------\n");
        return result.concat("            X: " + (Math.floorDiv(x, 16 * 8) + 1) * 16 * 8
                + " Z: " + (Math.floorDiv(z, 16 * 8) + 1) * 16 * 8);
    }

    private static String getFrontPage(String position, String fieldCount, String radius) {
        return "Prospector report\n"
                + position + "\n\n"
                + "Oils: " + fieldCount + "\n\n"
                + "Ores within " + radius + " blocks\n\n"
                + "Location is center of orevein\n"
                + "Check NEI to confirm orevein type";
    }

    private static String getGridPage() {
        return "Oil notes\n\n"
                + "Prospects from NW to SE 576 chunks(9 8x8 oilfields)\n"
                + " around and gives min-max amount\n\n"
                + "[1][2][3]\n"
                + "[4][5][6]\n"
                + "[7][8][9]\n\n"
                + "[5] - Prospector in this 8x8 area";
    }

    private static String getOilLocationPage(String oilsPosition) {
        return "Corners of [5] are \n" + oilsPosition + "\nP - Prospector in 8x8 field";
    }

    private static void fillBookWithList(NBTTagList book, String pageHeader, String delimiter,
                                         int itemsPerPage, String[] list) {
        int totalPages = list.length / itemsPerPage + (list.length % itemsPerPage > 0 ? 1 : 0);
        int page = 0;
        StringBuilder pageText;
        do {
            pageText = new StringBuilder();
            for (int i = page * itemsPerPage; i < (page + 1) * itemsPerPage && i < list.length; i++) {
                if (pageText.length() > 0) pageText.append(delimiter);
                pageText.append(list[i]);
            }
            if (pageText.length() > 0) {
                String counter = totalPages > 1 ? String.format(" %d/%d", page + 1, totalPages) : "";
                book.appendTag(new NBTTagString(String.format(pageHeader, counter) + pageText));
            }
            page++;
        } while (pageText.length() > 0);
    }
}
