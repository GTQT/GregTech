package gregtech.integration.forestry;

import org.apache.commons.lang3.text.WordUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public final class ForestryAlleleHelper {

    private ForestryAlleleHelper() {}

    @NotNull
    public static String effectAlleleUid(@Nullable String modName, @NotNull String name) {
        if ("ExtraBees".equals(modName)) return "extrabees.effect." + name;
        if ("MagicBees".equals(modName)) return "magicbees.effect" + name;
        if ("GregTech".equals(modName)) return "gregtech.effect." + name;
        return "forestry.effect" + name;
    }

    @NotNull
    public static String flowersAlleleUid(@Nullable String modName, @NotNull String name) {
        if ("ExtraBees".equals(modName)) return "extrabees.flower." + name;
        if ("MagicBees".equals(modName)) return "magicbees.flower" + name;
        if ("GregTech".equals(modName)) return "gregtech.flower." + name;
        return "forestry.flowers" + name;
    }

    @NotNull
    public static String speciesAlleleUid(@Nullable String modName, @NotNull String name) {
        if ("ExtraBees".equals(modName)) return "extrabees.species." + name;
        if ("MagicBees".equals(modName)) return "magicbees.species" + name;
        if ("GregTech".equals(modName)) return "gregtech.species." + name;
        return "forestry.species" + name;
    }

    public static boolean isValidAlleleChance(float chance) {
        return chance > 0.0f && chance <= 1.0f;
    }

    public static float sanitizeAlleleChance(float chance) {
        return isValidAlleleChance(chance) ? chance : 0.1f;
    }

    @NotNull
    public static String speciesUid(@NotNull String enumName) {
        String lowercaseName = enumName.toLowerCase(Locale.ENGLISH);
        return "gregtech.bee.species" + WordUtils.capitalize(lowercaseName);
    }

    @NotNull
    public static String speciesLangKey(@NotNull String enumName) {
        return "for.bees.species." + enumName.toLowerCase(Locale.ENGLISH);
    }

    @NotNull
    public static String speciesDescriptionKey(@NotNull String enumName) {
        return "for.bees.description." + enumName.toLowerCase(Locale.ENGLISH);
    }

    public static int resolveMetaIndex(int meta, int length) {
        if (length <= 0) {
            throw new IllegalArgumentException("length must be positive: " + length);
        }
        return meta < 0 || meta >= length ? 0 : meta;
    }

    public static int combColor(int @NotNull [] colors, int tintIndex) {
        return colors[tintIndex >= 1 ? 1 : 0];
    }

    public static int dropColor(int @NotNull [] colors, int tintIndex) {
        return colors[tintIndex == 0 ? 0 : 1];
    }

    public static int applyFrameWear(int currentDamage, int maxDamage, int wear) {
        int safeWear = Math.max(0, wear);
        int nextDamage = currentDamage + safeWear;
        if (nextDamage >= maxDamage) {
            return -1;
        }
        return nextDamage;
    }
}
