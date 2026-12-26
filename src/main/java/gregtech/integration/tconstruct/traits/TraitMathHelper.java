package gregtech.integration.tconstruct.traits;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.jetbrains.annotations.NotNull;

final class TraitMathHelper {

    static final float CORROSION_NEGATE_CHANCE = 0.15f;
    static final float HEAT_RESISTANT_BONUS = 0.3f;
    static final float HEAVY_BLOW_BONUS = 0.5f;
    static final float MOONLIT_SPEED_BONUS = 0.5f;
    static final float MOONLIT_DAMAGE_BONUS = 3.0f;
    static final float PIERCER_DAMAGE_BONUS = 0.5f;

    private TraitMathHelper() {}

    @NotNull
    static String enchantmentTraitId(@NotNull String registryPath, int level) {
        if (registryPath.isEmpty()) {
            throw new IllegalArgumentException("Enchantment registry path must not be empty");
        }
        if (level < 1) {
            throw new IllegalArgumentException("Enchantment level must be >= 1: " + level);
        }
        return "gregtech_ench_" + registryPath + (level > 1 ? "_" + level : "");
    }

    static int enchantmentTraitColor(int typeOrdinal) {
        return typeOrdinal >= 0 ? typeOrdinal * 0x112233 + 0x4488BB : 0xFFD700;
    }

    static boolean applyEnchantmentToNbt(@NotNull NBTTagCompound rootCompound, int enchId, int level) {
        if (enchId < 0 || level < 1) {
            return false;
        }
        NBTTagList enchList = rootCompound.getTagList("ench", 10);
        for (int i = 0; i < enchList.tagCount(); i++) {
            NBTTagCompound tag = enchList.getCompoundTagAt(i);
            if (tag.getShort("id") == enchId) {
                if (tag.getShort("lvl") < level) {
                    tag.setShort("lvl", (short) level);
                    return true;
                }
                return false;
            }
        }
        NBTTagCompound enchTag = new NBTTagCompound();
        enchTag.setShort("id", (short) enchId);
        enchTag.setShort("lvl", (short) level);
        enchList.appendTag(enchTag);
        rootCompound.setTag("ench", enchList);
        return true;
    }

    static boolean shouldNegateCorrosionDamage(float randomRoll) {
        return randomRoll < CORROSION_NEGATE_CHANCE;
    }

    static float calcHeatResistantSpeed(float speed, int dimension) {
        return dimension == -1 ? speed * (1.0f + HEAT_RESISTANT_BONUS) : speed;
    }

    static float calcHeavyBlowKnockback(float baseKnockback, float currentKnockback) {
        return currentKnockback + baseKnockback * HEAVY_BLOW_BONUS;
    }

    static float calcMoonlitSpeed(float speed, boolean isDaytime) {
        return isDaytime ? speed : speed * (1.0f + MOONLIT_SPEED_BONUS);
    }

    static float calcMoonlitDamage(float currentDamage, boolean isDaytime) {
        return isDaytime ? currentDamage : currentDamage + MOONLIT_DAMAGE_BONUS;
    }

    static float calcPiercerDamage(float baseDamage, float currentDamage, int targetArmor) {
        return targetArmor > 0 ? currentDamage + baseDamage * PIERCER_DAMAGE_BONUS : currentDamage;
    }

    /** Returns true when a {@code [0, 1)} roll falls inside a chance in {@code (0, 1]}. */
    static boolean rollChance(float roll, float chance) {
        if (!(chance > 0f && chance <= 1f)) {
            throw new IllegalArgumentException("chance must be in (0, 1]: " + chance);
        }
        return roll >= 0f && roll < chance;
    }

    /** Chance that mining an ore restores a little durability for the earth-emissary trait. */
    static float calcEarthEmissaryChance(int harvestLevel) {
        return Math.min(0.5f, 0.05f * Math.max(1, harvestLevel - 1));
    }

    /** Durability restored on a successful earth-emissary roll. */
    static int calcEarthEmissaryRestore(int harvestLevel) {
        return Math.min(32, 2 + Math.max(1, harvestLevel) * 2);
    }

    /** Upper bound (exclusive) for the random extra seconds added to the haste-frenzy burst. */
    static int calcHasteFrenzyExtraSeconds(int harvestLevel) {
        return Math.min(6, Math.max(1, harvestLevel - 2));
    }

    /** Potion amplifier for the haste-frenzy burst. */
    static int calcHasteFrenzyAmplifier(int harvestLevel) {
        return Math.min(2, Math.max(0, (harvestLevel - 3) / 2));
    }

    /** Radius of the ore-insight scan. */
    static int calcOreInsightRadius(int harvestLevel) {
        return Math.min(10, 4 + Math.max(0, harvestLevel) / 2);
    }

    /** Chance that an ore break drops a random raw ore for the serendipity trait. */
    static float calcSerendipityChance(int harvestLevel) {
        return Math.min(0.25f, 0.05f + 0.01f * Math.max(0, harvestLevel));
    }
}
