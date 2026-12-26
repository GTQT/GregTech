package gregtech.integration.tconstruct.materials;

import gregtech.api.items.toolitem.ToolStatMath;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.properties.OreProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.properties.ToolProperty;
import gregtech.api.unification.stack.MaterialStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Maps GregTech material data to the traits a TiC material should receive.
 *
 * <p>
 * Every predicate here is intentionally derived from a GT material's own properties
 * (mass, temperature, hazards, flags, composition, ore byproducts) so that TiC tools
 * reflect what the material actually is instead of an arbitrary tier table.
 */
public final class MaterialNature {

    /** Materials at or below this mass feel light in the hand (aluminium, titanium, ...). */
    public static final long LIGHTWEIGHT_MAX_MASS = 50L;

    /** Materials at or above this mass build up momentum while mining (tungsten, gold, ...). */
    public static final long HEAVY_MIN_MASS = 150L;

    /** Materials at or above this mass are heavy enough for the crushing signature. */
    public static final long VERY_HEAVY_MIN_MASS = 250L;

    /** GT's default tool enchantability is 10; materials above this are considered arcane. */
    public static final int ENCHANTABILITY_THRESHOLD = 15;

    /** Enchantability threshold for the ore-insight trait. */
    public static final int ARCANE_ENCHANTABILITY_THRESHOLD = 18;

    /** Tool speed at or above which the haste-frenzy trait is granted. */
    public static final float FAST_TOOL_SPEED = 16f;

    /** Tool speed at or above which the resonance signature is granted. */
    public static final float VERY_FAST_TOOL_SPEED = 24f;

    /** Durability at or above this value grants the anti-corrosion trait, matching GT's own tool durability scale. */
    public static final int HIGH_DURABILITY_THRESHOLD = 2000;

    /** Durability at or above this value marks an extremely durable tool for the pulverizing signature. */
    public static final int VERY_HIGH_DURABILITY_THRESHOLD = 4096;

    /** Tool durability below this value marks a brittle tool for the heroic signature. */
    public static final int LOW_DURABILITY_THRESHOLD = 1024;

    /** Attack damage at or above which a tool is considered a high-attack weapon. */
    public static final float HIGH_ATTACK_THRESHOLD = 12f;

    /** At this blast temperature a material is hot enough to smelt harvested blocks. */
    public static final int AUTOSMELT_BLAST_TEMPERATURE = 3000;

    /** Chance that mining an ore drops one of the tool material's ore byproducts. */
    public static final float PROSPECTOR_CHANCE = 0.10f;

    /** Chance that mining an ore drops a tiny dust of one of an alloy's components. */
    public static final float AFFINITY_CHANCE = 0.08f;

    /** Chance that a gem tool cuts an ore block out whole. */
    public static final float CRYSTALLINE_CHANCE = 0.10f;

    private static final int MAX_COMPOSITION_DEPTH = 16;

    private MaterialNature() {}

    public static boolean isLightweight(long mass) {
        return mass <= LIGHTWEIGHT_MAX_MASS;
    }

    public static boolean isHeavy(long mass) {
        return mass >= HEAVY_MIN_MASS;
    }

    public static boolean isVeryHeavy(long mass) {
        return mass >= VERY_HEAVY_MIN_MASS;
    }

    public static boolean isEnchantable(int toolEnchantability) {
        return toolEnchantability >= ENCHANTABILITY_THRESHOLD;
    }

    public static boolean isArcane(int toolEnchantability) {
        return toolEnchantability >= ARCANE_ENCHANTABILITY_THRESHOLD;
    }

    public static boolean isFast(ToolProperty toolProperty) {
        return toolProperty.getToolSpeed() >= FAST_TOOL_SPEED;
    }

    public static boolean isVeryFast(ToolProperty toolProperty) {
        return toolProperty.getToolSpeed() >= VERY_FAST_TOOL_SPEED;
    }

    public static boolean isAutosmeltHot(int blastTemperature) {
        return blastTemperature >= AUTOSMELT_BLAST_TEMPERATURE;
    }

    /**
     * GT tool durability after the material's durability multiplier, matching {@code IGTTool}'s own calculation.
     * Plain {@link ToolProperty} instances leave the multiplier at 0, which is treated as unset (1).
     */
    public static int effectiveDurability(ToolProperty toolProperty) {
        int multiplier = Math.max(1, toolProperty.getDurabilityMultiplier());
        return ToolStatMath.saturatingMultiply(toolProperty.getToolDurability(), multiplier);
    }

    public static boolean hasHighDurability(ToolProperty toolProperty) {
        return effectiveDurability(toolProperty) >= HIGH_DURABILITY_THRESHOLD;
    }

    public static boolean hasVeryHighDurability(ToolProperty toolProperty) {
        return effectiveDurability(toolProperty) >= VERY_HIGH_DURABILITY_THRESHOLD;
    }

    public static boolean hasLowDurability(ToolProperty toolProperty) {
        return effectiveDurability(toolProperty) < LOW_DURABILITY_THRESHOLD;
    }

    public static boolean isHighAttack(float attackDamage) {
        return attackDamage >= HIGH_ATTACK_THRESHOLD;
    }

    public static boolean isOrganic(Material material) {
        return material.hasFlag(MaterialFlags.FLAMMABLE) || material.hasFlag(MaterialFlags.STICKY);
    }

    public static boolean hasCold(Material material) {
        return material.hasProperty(PropertyKey.COLD);
    }

    public static boolean isMagnetic(Material material, ToolProperty toolProperty) {
        return toolProperty.isMagnetic() || material.hasFlag(MaterialFlags.IS_MAGNETIC);
    }

    public static boolean isLuminous(Material material) {
        return material.hasProperty(PropertyKey.RADIOACTIVE) || material.isRadioactive();
    }

    /** Radioactivity strength from the GT hazard property; element half-life alone falls back to a nominal value. */
    public static float getRadioactivity(Material material) {
        if (material.hasProperty(PropertyKey.RADIOACTIVE)) {
            return material.getProperty(PropertyKey.RADIOACTIVE).getRadioactivity();
        }
        return material.isRadioactive() ? 1.0f : 0f;
    }

    public static boolean isGlowing(Material material) {
        return material.hasFlag(MaterialFlags.GLOWING);
    }

    public static boolean isGem(Material material) {
        return material.hasProperty(PropertyKey.GEM);
    }

    public static boolean hasOreByproducts(Material material) {
        return !getProspectorPool(material).isEmpty();
    }

    /** Materials that are themselves ores but declare no byproducts. */
    public static boolean hasOreWithoutByproducts(Material material) {
        return material.hasProperty(PropertyKey.ORE) && !hasOreByproducts(material);
    }

    /** Materials whose ore processing is flagged as unusually rich (GT5-style sifter bonus). */
    public static boolean hasHighSifterOutput(Material material) {
        return material.hasFlag(MaterialFlags.HIGH_SIFTER_OUTPUT);
    }

    /**
     * A material is considered an alloy when it is composed of at least two materials and at least one of those
     * components can be shed as a dust. Elemental materials have no components and are therefore excluded.
     */
    public static boolean isAlloy(Material material) {
        return material.getMaterialComponents().size() >= 2 && !getAffinityPool(material).isEmpty();
    }

    /**
     * The byproducts of this material's own ore processing. For an alloy without an ore this is empty.
     */
    public static List<Material> getProspectorPool(Material material) {
        if (!material.hasProperty(PropertyKey.ORE)) return Collections.emptyList();
        OreProperty oreProperty = material.getProperty(PropertyKey.ORE);
        List<Material> pool = new ArrayList<>(oreProperty.getOreByProducts().size());
        for (Material byproduct : oreProperty.getOreByProducts()) {
            if (byproduct != null && byproduct != material && byproduct.hasProperty(PropertyKey.DUST)) {
                pool.add(byproduct);
            }
        }
        return pool;
    }

    /**
     * The dust-form components of an alloy. This is the pool an alloy tool can shed while mining.
     */
    public static List<Material> getAffinityPool(Material material) {
        List<Material> pool = new ArrayList<>();
        for (MaterialStack stack : material.getMaterialComponents()) {
            Material component = stack.material;
            if (component != null && component != material &&
                    component.hasProperty(PropertyKey.DUST) && !pool.contains(component)) {
                pool.add(component);
            }
        }
        return pool;
    }

    /**
     * Whether this material's composition contains the target directly or through a nested alloy/compound. A material
     * always contains itself, so composition rules such as "contains Silver" also apply to a Silver tool.
     */
    public static boolean containsComponent(Material material, Material target) {
        if (material == target) return true;
        return containsComponent(material, target, new HashSet<>(), MAX_COMPOSITION_DEPTH);
    }

    private static boolean containsComponent(Material material, Material target, Set<Material> visited, int depth) {
        if (depth <= 0) return false;
        for (MaterialStack stack : material.getMaterialComponents()) {
            Material component = stack.material;
            if (component == null) continue;
            if (component == target) return true;
            if (visited.add(component) &&
                    containsComponent(component, target, visited, depth - 1)) {
                return true;
            }
        }
        return false;
    }
}
