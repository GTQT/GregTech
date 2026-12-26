package gregtech.integration.tconstruct.api;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.material.info.MaterialFlag;
import gregtech.api.unification.material.properties.HazardProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.properties.ToolProperty;
import gregtech.integration.tconstruct.materials.MaterialFamily;
import gregtech.integration.tconstruct.materials.MaterialNature;
import gregtech.integration.tconstruct.traits.GregtechTraits;

import net.minecraft.enchantment.Enchantment;

import org.jetbrains.annotations.Nullable;
import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.tools.TinkerTraits;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry for TiC trait assignment rules and accessors for GTMT's custom traits.
 *
 * <p>
 * Three types of rules can be registered:
 * <ul>
 * <li><b>Composition rules</b> ({@link #registerCompositionTrait}) — triggered when a
 * GT material's direct composition contains a specific material
 * (e.g. contains Silver → Holy).</li>
 * <li><b>Family base traits</b> ({@link #registerFamilyBaseTrait}) — one always-applied
 * trait per {@link MaterialFamily} (for example Crystalline for gems or Affinity for alloys).</li>
 * <li><b>Family signature rules</b> ({@link #registerFamilyTrait}) — the first matching rule in
 * the material family's own pool supplies one additional trait. A rule combines a family with a
 * secondary material/ToolProperty condition; matches are ordered by priority.</li>
 * <li><b>Radiation rules</b> ({@link #registerRadioactiveTrait}) — a cross-family signature pool
 * checked first for radioactive materials, so radiation is always represented by its own trait.</li>
 * </ul>
 *
 * <p>
 * {@link #registerPropertyTrait} is retained as a legacy global signature source. Its rules are
 * consulted after composition rules and before the family pool, and only the first match is applied.
 *
 * <p>
 * All registrations must occur before GTMT's {@code registerBlocks} phase
 * (your mod's {@code preInit} or {@code init}).
 */
public final class TraitRegistry {

    // -------------------------------------------------------------------------
    // Shared types
    // -------------------------------------------------------------------------

    private static final Map<Material, List<TraitEntry>> COMPOSITION_TRAITS = new LinkedHashMap<>();
    private static final List<PropertyEntry> PROPERTY_TRAITS = new ArrayList<>();
    private static final List<PropertyEntry> RADIOACTIVE_TRAITS = new ArrayList<>();
    private static final Map<MaterialFamily, List<PropertyEntry>> FAMILY_TRAITS = new LinkedHashMap<>();
    private static final Map<MaterialFamily, TraitEntry> FAMILY_BASE_TRAITS = new LinkedHashMap<>();

    private static final TraitCondition CONDITION_MAGNETIC =
            (mat, prop) -> MaterialNature.isMagnetic(mat, prop);
    private static final TraitCondition CONDITION_UNBREAKABLE = (mat, prop) -> prop.getUnbreakable();
    private static final TraitCondition CONDITION_LUMINOUS =
            (mat, prop) -> MaterialNature.isLuminous(mat);
    private static final TraitCondition CONDITION_PROSPECTOR =
            (mat, prop) -> MaterialNature.hasOreByproducts(mat);
    private static final TraitCondition CONDITION_SERENDIPITY =
            (mat, prop) -> MaterialNature.hasHighSifterOutput(mat) ||
                    MaterialNature.getProspectorPool(mat).size() >= 2;
    private static final TraitCondition CONDITION_EARTH_EMISSARY =
            (mat, prop) -> MaterialNature.hasOreWithoutByproducts(mat);
    private static final TraitCondition CONDITION_COLD = (mat, prop) -> MaterialNature.hasCold(mat);
    private static final TraitCondition CONDITION_AUTOSMELT =
            (mat, prop) -> MaterialNature.isAutosmeltHot(mat.getBlastTemperature());
    private static final TraitCondition CONDITION_HEAT_RESISTANT =
            (mat, prop) -> mat.getBlastTemperature() >= 2500;
    private static final TraitCondition CONDITION_ORE_INSIGHT =
            (mat, prop) -> prop.getToolHarvestLevel() >= 6;
    private static final TraitCondition CONDITION_ENCHANTABLE =
            (mat, prop) -> MaterialNature.isEnchantable(prop.getToolEnchantability());
    private static final TraitCondition CONDITION_LIGHTWEIGHT =
            (mat, prop) -> MaterialNature.isLightweight(mat.getMass());
    private static final TraitCondition CONDITION_HEAVY =
            (mat, prop) -> MaterialNature.isHeavy(mat.getMass());
    private static final TraitCondition CONDITION_HASTE =
            (mat, prop) -> MaterialNature.isFast(prop) || MaterialNature.isLightweight(mat.getMass());
    private static final TraitCondition CONDITION_ANTI_CORROSION =
            (mat, prop) -> !prop.getUnbreakable() && MaterialNature.hasHighDurability(prop);
    private static final TraitCondition CONDITION_HEAVY_BLOW =
            (mat, prop) -> prop.getToolAttackDamage() >= 10f;
    private static final TraitCondition CONDITION_PIERCER =
            (mat, prop) -> prop.getToolHarvestLevel() >= 5;
    private static final TraitCondition CONDITION_UNNATURAL =
            (mat, prop) -> prop.getToolHarvestLevel() >= 5;
    private static final TraitCondition CONDITION_GLIMMER =
            (mat, prop) -> MaterialNature.isGlowing(mat);
    private static final TraitCondition CONDITION_ANALYSING =
            (mat, prop) -> MaterialNature.hasHighSifterOutput(mat);
    private static final TraitCondition CONDITION_NATURE_BOUND =
            (mat, prop) -> MaterialNature.isOrganic(mat);
    private static final TraitCondition CONDITION_ARCANE =
            (mat, prop) -> MaterialNature.isArcane(prop.getToolEnchantability());
    private static final TraitCondition CONDITION_CRUSHING =
            (mat, prop) -> MaterialNature.isVeryHeavy(mat.getMass());
    private static final TraitCondition CONDITION_RESONANCE =
            (mat, prop) -> MaterialNature.isVeryFast(prop);
    private static final TraitCondition CONDITION_SOFTY =
            (mat, prop) -> MaterialNature.isLightweight(mat.getMass()) &&
                    prop.getToolAttackDamage() <= 4f;
    private static final TraitCondition CONDITION_PULVERIZING =
            (mat, prop) -> !prop.getUnbreakable() && MaterialNature.hasVeryHighDurability(prop);
    private static final TraitCondition CONDITION_HEROIC =
            (mat, prop) -> MaterialNature.hasLowDurability(prop) &&
                    prop.getToolAttackDamage() >= 8f;
    private static final TraitCondition CONDITION_SLAUGHTERING =
            (mat, prop) -> MaterialNature.isHighAttack(prop.getToolAttackDamage());

    static {
        // Silver → Holy (bonus damage vs undead)
        registerCompositionTrait(Materials.Silver, TinkerTraits.holy, "head");

        // Precious metals → Moonlit (night speed + damage bonus).
        // GT provides no "precious metal" flag or periodic-table group API;
        // composition checking is the best available approach.
        registerCompositionTrait(Materials.Gold, GregtechTraits.MOONLIT, "head");
        registerCompositionTrait(Materials.Platinum, GregtechTraits.MOONLIT, "head");
        registerCompositionTrait(Materials.Palladium, GregtechTraits.MOONLIT, "head");
        registerCompositionTrait(Materials.Iridium, GregtechTraits.MOONLIT, "head");
    }

    // -------------------------------------------------------------------------
    // Composition-trait registry
    // -------------------------------------------------------------------------

    static {
        // Radioactive materials get a radiation signature independent of their material family.
        registerRadioactiveTrait(
                (mat, prop) -> MaterialNature.getRadioactivity(mat) >= 2.5f,
                GregtechTraits.FISSILE, "head", 30);
        registerRadioactiveTrait(
                (mat, prop) -> MaterialNature.getRadioactivity(mat) >= 1.0f,
                GregtechTraits.IRRADIATED, "head", 20);
        registerRadioactiveTrait(
                (mat, prop) -> MaterialNature.isLuminous(mat),
                GregtechTraits.LUMINOUS, null, 10);

        // Every material receives exactly one base trait from its family.
        registerFamilyBaseTrait(MaterialFamily.GEM, GregtechTraits.CRYSTALLINE, "head");
        registerFamilyBaseTrait(MaterialFamily.ALLOY, GregtechTraits.AFFINITY, "head");
        registerFamilyBaseTrait(MaterialFamily.METAL, TinkerTraits.unnatural, "head");
        registerFamilyBaseTrait(MaterialFamily.POLYMER, TinkerTraits.aquadynamic, "head");

        // One additional signature trait is selected from the family's own pool by secondary conditions.
        registerSignaturePool(MaterialFamily.GEM, false, false, true);
        registerSignaturePool(MaterialFamily.ALLOY, true, true, true);
        registerSignaturePool(MaterialFamily.METAL, true, false, true);
        registerSignaturePool(MaterialFamily.POLYMER, false, false, false);
    }

    private TraitRegistry() {}

    /**
     * Registers the ordered signature rules of one material family. Only the first matching rule is applied to a
     * material, so a high-tier material picks one signature trait instead of collecting every matching threshold.
     */
    private static void registerSignaturePool(MaterialFamily family, boolean includeCombat,
                                              boolean includeUnnatural, boolean includeAquadynamic) {
        registerFamilyTrait(family, CONDITION_MAGNETIC, GregtechTraits.MAGNETIC, null, 100);
        registerFamilyTrait(family, CONDITION_UNBREAKABLE, GregtechTraits.UNBREAKABLE, null, 95);
        registerFamilyTrait(family, CONDITION_LUMINOUS, GregtechTraits.LUMINOUS, null, 90);
        registerFamilyTrait(family, CONDITION_GLIMMER, GregtechTraits.GLIMMER, "head", 89);
        registerFamilyTrait(family, CONDITION_ANALYSING, GregtechTraits.ANALYSING, "head", 87);
        registerFamilyTrait(family, CONDITION_PROSPECTOR, GregtechTraits.PROSPECTOR, "head", 85);
        registerFamilyTrait(family, CONDITION_NATURE_BOUND, GregtechTraits.NATURE_BOUND, "head", 84);
        registerFamilyTrait(family, CONDITION_SERENDIPITY, GregtechTraits.SERENDIPITY, "head", 80);
        registerFamilyTrait(family, CONDITION_EARTH_EMISSARY, GregtechTraits.EARTH_EMISSARY, "head", 75);
        if (includeAquadynamic) {
            registerFamilyTrait(family, CONDITION_COLD, TinkerTraits.aquadynamic, "head", 72);
        }
        registerFamilyTrait(family, CONDITION_AUTOSMELT, TinkerTraits.autosmelt, "head", 70);
        registerFamilyTrait(family, CONDITION_HEAT_RESISTANT, GregtechTraits.HEAT_RESISTANT, "head", 68);
        registerFamilyTrait(family, CONDITION_ARCANE, GregtechTraits.ARCANE, "head", 66);
        registerFamilyTrait(family, CONDITION_ORE_INSIGHT, GregtechTraits.ORE_INSIGHT, "head", 65);
        registerFamilyTrait(family, CONDITION_ENCHANTABLE, TinkerTraits.established, "head", 60);
        registerFamilyTrait(family, CONDITION_CRUSHING, GregtechTraits.CRUSHING, "head", 61);
        registerFamilyTrait(family, CONDITION_SOFTY, GregtechTraits.SOFTY, "head", 58);
        registerFamilyTrait(family, CONDITION_LIGHTWEIGHT, TinkerTraits.lightweight, "head", 57);
        registerFamilyTrait(family, CONDITION_HEAVY, TinkerTraits.momentum, "head", 56);
        registerFamilyTrait(family, CONDITION_HASTE, GregtechTraits.HASTE_FRENZY, "head", 55);
        registerFamilyTrait(family, CONDITION_PULVERIZING, GregtechTraits.PULVERIZING, "head", 53);
        registerFamilyTrait(family, CONDITION_ANTI_CORROSION, GregtechTraits.ANTI_CORROSION, null, 50);
        if (includeCombat) {
            registerFamilyTrait(family, CONDITION_RESONANCE, GregtechTraits.RESONANCE, "head", 59);
            registerFamilyTrait(family, CONDITION_HEROIC, GregtechTraits.HEROIC, "head", 52);
            registerFamilyTrait(family, CONDITION_SLAUGHTERING, GregtechTraits.SLAUGHTERING, "head", 51);
            registerFamilyTrait(family, CONDITION_HEAVY_BLOW, GregtechTraits.HEAVY_BLOW, "head", 45);
            registerFamilyTrait(family, CONDITION_PIERCER, GregtechTraits.PIERCER, "head", 40);
        }
        if (includeUnnatural) {
            registerFamilyTrait(family, CONDITION_UNNATURAL, TinkerTraits.unnatural, "head", 35);
        }
    }

    /**
     * Registers the always-applied base trait of a material family.
     */
    public static void registerFamilyBaseTrait(MaterialFamily family, AbstractTrait trait,
                                               @Nullable String slot) {
        if (family == null) throw new IllegalArgumentException("family must not be null");
        if (trait == null) throw new IllegalArgumentException("trait must not be null");
        FAMILY_BASE_TRAITS.put(family, new TraitEntry(trait, slot));
    }

    @Nullable
    public static TraitEntry getFamilyBaseTrait(MaterialFamily family) {
        return FAMILY_BASE_TRAITS.get(family);
    }

    /**
     * Registers a candidate signature trait for a material family. The highest-priority matching rule wins.
     */
    public static void registerFamilyTrait(MaterialFamily family, TraitCondition condition,
                                           AbstractTrait trait, @Nullable String slot, int priority) {
        if (family == null) throw new IllegalArgumentException("family must not be null");
        if (condition == null) throw new IllegalArgumentException("condition must not be null");
        if (trait == null) throw new IllegalArgumentException("trait must not be null");
        List<PropertyEntry> entries = FAMILY_TRAITS.computeIfAbsent(family, k -> new ArrayList<>());
        entries.add(new PropertyEntry(condition, trait, slot, priority));
        entries.sort((left, right) -> Integer.compare(right.getPriority(), left.getPriority()));
    }

    public static List<PropertyEntry> getFamilyTraits(MaterialFamily family) {
        return Collections.unmodifiableList(FAMILY_TRAITS.getOrDefault(family, Collections.emptyList()));
    }

    /**
     * Registers a radiation-specific signature rule. Radioactive materials use this pool before composition and family
     * rules, so they always receive a radiation trait.
     */
    public static void registerRadioactiveTrait(TraitCondition condition, AbstractTrait trait,
                                                @Nullable String slot, int priority) {
        if (condition == null) throw new IllegalArgumentException("condition must not be null");
        if (trait == null) throw new IllegalArgumentException("trait must not be null");
        RADIOACTIVE_TRAITS.add(new PropertyEntry(condition, trait, slot, priority));
        RADIOACTIVE_TRAITS.sort((left, right) -> Integer.compare(right.getPriority(), left.getPriority()));
    }

    public static List<PropertyEntry> getRadioactiveTraits() {
        return Collections.unmodifiableList(RADIOACTIVE_TRAITS);
    }

    /**
     * Returns an unmodifiable view of the composition-trait registry. Used internally by {@code TiCMaterials} when
     * assigning traits.
     */
    public static Map<Material, List<TraitEntry>> getCompositionTraits() {
        return Collections.unmodifiableMap(COMPOSITION_TRAITS);
    }

    /**
     * Registers a composition-based trait rule.
     *
     * <p>
     * Any GT material whose composition contains {@code component} (directly or through a nested alloy/compound) is a
     * candidate for this rule. Composition rules are checked first and the first matching rule supplies the material's
     * single signature trait to {@code slot}; traversal is depth-limited and cycle-safe.
     *
     * <p>
     * Example — assign a custom "shiny" trait to materials containing Osmium:
     *
     * <pre>
     * {@code
     * TraitRegistry.registerCompositionTrait(Materials.Osmium, MyTraits.SHINY, "head");
     * }
     * </pre>
     *
     * @param component the trigger material (must not be null)
     * @param trait     the trait to add (must not be null)
     * @param slot      the part slot, or {@code null} for the whole tool
     */
    public static void registerCompositionTrait(Material component, AbstractTrait trait,
                                                @Nullable String slot) {
        if (component == null) throw new IllegalArgumentException("component must not be null");
        if (trait == null) throw new IllegalArgumentException("trait must not be null");
        COMPOSITION_TRAITS.computeIfAbsent(component, k -> new ArrayList<>())
                .add(new TraitEntry(trait, slot));
    }

    // -------------------------------------------------------------------------
    // Property-trait registry
    // -------------------------------------------------------------------------

    /**
     * Returns an unmodifiable view of the property-trait registry. Used internally by {@code TiCMaterials} when
     * assigning traits.
     */
    public static List<PropertyEntry> getPropertyTraits() {
        return Collections.unmodifiableList(PROPERTY_TRAITS);
    }

    /**
     * Registers a legacy global signature trait rule.
     *
     * <p>
     * When GTMT processes a GT material, {@code condition} is evaluated against the material and its
     * {@link ToolProperty}. It is evaluated after composition rules and before the material family pool; the first
     * matching rule becomes the material's single signature trait.
     *
     * <p>
     * Example — assign a "legendary" trait to materials with GT harvest level ≥ 8:
     *
     * <pre>
     * {@code
     * TraitRegistry.registerPropertyTrait(
     *     (mat, prop) -> prop.getToolHarvestLevel() >= 8,
     *     MyTraits.LEGENDARY, "head");
     * }
     * </pre>
     *
     * @param condition the predicate (must not be null)
     * @param trait     the trait to add (must not be null)
     * @param slot      the part slot, or {@code null} for all slots
     */
    public static void registerPropertyTrait(TraitCondition condition, AbstractTrait trait,
                                             @Nullable String slot) {
        registerPropertyTrait(condition, trait, slot, 0);
    }

    /**
     * Registers a legacy global signature trait rule with an explicit ordering priority. Higher priorities are checked
     * first; only the first matching rule is applied.
     *
     * @param condition the predicate (must not be null)
     * @param trait     the trait to add (must not be null)
     * @param slot      the part slot, or {@code null} for the whole tool
     * @param priority  ordering priority; higher is applied first
     */
    public static void registerPropertyTrait(TraitCondition condition, AbstractTrait trait,
                                             @Nullable String slot, int priority) {
        if (condition == null) throw new IllegalArgumentException("condition must not be null");
        if (trait == null) throw new IllegalArgumentException("trait must not be null");
        PROPERTY_TRAITS.add(new PropertyEntry(condition, trait, slot, priority));
        PROPERTY_TRAITS.sort((left, right) -> Integer.compare(right.getPriority(), left.getPriority()));
    }

    /**
     * Registers a trait that applies whenever the material carries the given GT material flag.
     */
    public static void registerFlagTrait(MaterialFlag flag, AbstractTrait trait, @Nullable String slot) {
        if (flag == null) throw new IllegalArgumentException("flag must not be null");
        registerPropertyTrait((mat, prop) -> mat.hasFlag(flag), trait, slot);
    }

    /**
     * Registers a trait that applies when the material carries the given hazard substance property at or above the
     * supplied damage per second.
     */
    public static void registerHazardTrait(PropertyKey<? extends HazardProperty> propertyKey, float minIntensity,
                                           AbstractTrait trait, @Nullable String slot) {
        if (propertyKey == null) throw new IllegalArgumentException("propertyKey must not be null");
        if (!(minIntensity > 0f)) throw new IllegalArgumentException("minIntensity must be positive: " + minIntensity);
        registerPropertyTrait((mat, prop) -> {
            if (!mat.hasProperty(propertyKey)) return false;
            HazardProperty hazard = mat.getProperty(propertyKey);
            return hazard != null && hazard.getHazardDamage() >= minIntensity;
        }, trait, slot);
    }

    /** Mining speed +30 % in the Nether (blast temp ≥ 2500 K). */
    public static AbstractTrait getHeatResistantTrait() {
        return GregtechTraits.HEAT_RESISTANT;
    }

    /** 15 % chance to negate durability loss (durability ≥ 2000, non-unbreakable). */
    public static AbstractTrait getAntiCorrosionTrait() {
        return GregtechTraits.ANTI_CORROSION;
    }

    // -------------------------------------------------------------------------
    // Trait accessors
    // -------------------------------------------------------------------------

    /** Applies Slowness on hit. No longer auto-assigned; retained for API compatibility. */
    public static AbstractTrait getCryogenicTrait() {
        return GregtechTraits.CRYOGENIC;
    }

    /** Knockback +50 % (attack damage ≥ 10). */
    public static AbstractTrait getHeavyBlowTrait() {
        return GregtechTraits.HEAVY_BLOW;
    }

    /** Bonus damage vs armored targets (GT harvest level ≥ 5). */
    public static AbstractTrait getPiercerTrait() {
        return GregtechTraits.PIERCER;
    }

    /** +50 % mining speed and +3 damage at night (contains a precious metal). */
    public static AbstractTrait getMoonlitTrait() {
        return GregtechTraits.MOONLIT;
    }

    /** Zero durability loss (GT {@code isUnbreakable} flag). */
    public static AbstractTrait getUnbreakableTrait() {
        return GregtechTraits.UNBREAKABLE;
    }

    /** Mined drops go straight into the player's inventory. */
    public static AbstractTrait getMagneticTrait() {
        return GregtechTraits.MAGNETIC;
    }

    /** Night Vision while held (low-intensity radioactive materials). */
    public static AbstractTrait getLuminousTrait() {
        return GregtechTraits.LUMINOUS;
    }

    /** Wither I + glowing on hit (moderately radioactive materials). */
    public static AbstractTrait getIrradiatedTrait() {
        return GregtechTraits.IRRADIATED;
    }

    /** Wither II + glowing on hit (highly radioactive materials). */
    public static AbstractTrait getFissileTrait() {
        return GregtechTraits.FISSILE;
    }

    /** Chance to knock targets away (very fast materials). */
    public static AbstractTrait getResonanceTrait() {
        return GregtechTraits.RESONANCE;
    }

    /** Stone drops sand/gravel/cobblestone/stone (very heavy materials). */
    public static AbstractTrait getCrushingTrait() {
        return GregtechTraits.CRUSHING;
    }

    /** Extra mob drops (high-attack materials). */
    public static AbstractTrait getSlaughteringTrait() {
        return GregtechTraits.SLAUGHTERING;
    }

    /** Bonus damage when the tool or holder is near death (brittle high-attack materials). */
    public static AbstractTrait getHeroicTrait() {
        return GregtechTraits.HEROIC;
    }

    /** Night-time repair (arcane gem materials). */
    public static AbstractTrait getArcaneTrait() {
        return GregtechTraits.ARCANE;
    }

    /** More experience, some drops vanish (high-sifter materials). */
    public static AbstractTrait getAnalysingTrait() {
        return GregtechTraits.ANALYSING;
    }

    /** Night Vision chance and glowing while held (glowing materials). */
    public static AbstractTrait getGlimmerTrait() {
        return GregtechTraits.GLIMMER;
    }

    /** Repair near grass/leaves, wear elsewhere (organic materials). */
    public static AbstractTrait getNatureBoundTrait() {
        return GregtechTraits.NATURE_BOUND;
    }

    /** Faster on soft blocks, occasional failure on hard blocks (light, low-damage materials). */
    public static AbstractTrait getSoftyTrait() {
        return GregtechTraits.SOFTY;
    }

    /** Faster as the tool wears down (extremely durable materials). */
    public static AbstractTrait getPulverizingTrait() {
        return GregtechTraits.PULVERIZING;
    }

    /** Chance to drop one of the material's own ore byproducts when mining an ore. */
    public static AbstractTrait getProspectorTrait() {
        return GregtechTraits.PROSPECTOR;
    }

    /** Chance to drop a tiny dust of one of an alloy's components when mining an ore. */
    public static AbstractTrait getAffinityTrait() {
        return GregtechTraits.AFFINITY;
    }

    /** Chance to drop an ore block itself when mining an ore (gem materials). */
    public static AbstractTrait getCrystallineTrait() {
        return GregtechTraits.CRYSTALLINE;
    }

    /** Chance to repair the tool when mining an ore (ore materials without byproducts). */
    public static AbstractTrait getEarthEmissaryTrait() {
        return GregtechTraits.EARTH_EMISSARY;
    }

    /** Short Haste/Speed burst when mining an ore (light or fast materials). */
    public static AbstractTrait getHasteFrenzyTrait() {
        return GregtechTraits.HASTE_FRENZY;
    }

    /** Highlights nearby ores when mining an ore (glowing or highly enchantable materials). */
    public static AbstractTrait getOreInsightTrait() {
        return GregtechTraits.ORE_INSIGHT;
    }

    /** Chance to drop a random raw ore when mining an ore (rich/high-sifter materials). */
    public static AbstractTrait getSerendipityTrait() {
        return GregtechTraits.SERENDIPITY;
    }

    /**
     * Returns a TiC trait that permanently applies the given vanilla enchantment to a tool. Instances are cached by
     * {@code "<enchantment>_<level>"} so the same combination always returns the same registered trait object.
     *
     * @param enchantment the vanilla enchantment to apply
     * @param level       the enchantment level (≥ 1)
     * @return the cached or newly created trait
     */
    public static AbstractTrait getOrCreateEnchantmentTrait(Enchantment enchantment, int level) {
        return GregtechTraits.getOrCreateEnchantmentTrait(enchantment, level);
    }

    /**
     * Predicate evaluated against a GT material and its {@link ToolProperty} to decide whether a trait should be
     * assigned.
     */
    @FunctionalInterface
    public interface TraitCondition {

        boolean test(Material material, ToolProperty toolProp);
    }

    /** A trait assignment paired with an optional tool-part slot. */
        public static class TraitEntry {

        private final AbstractTrait trait;
            private final String slot;

            public TraitEntry(AbstractTrait trait, @Nullable String slot) {
                this.trait = trait;
                this.slot = slot;
            }

            /** The TiC trait to add. */
            public AbstractTrait getTrait() {
                return trait;
            }

            /** The part slot (e.g. {@code "head"}), or {@code null} to apply to all slots. */
            @Nullable
            public String getSlot() {
                return slot;
            }
        }

    /** A condition paired with the trait to apply when it evaluates to {@code true}. */
        public static class PropertyEntry {

        private final TraitCondition condition;
            private final AbstractTrait trait;
            private final String slot;
            private final int priority;

            public PropertyEntry(TraitCondition condition, AbstractTrait trait, @Nullable String slot) {
                this(condition, trait, slot, 0);
            }

            public PropertyEntry(TraitCondition condition, AbstractTrait trait, @Nullable String slot, int priority) {
                this.condition = condition;
                this.trait = trait;
                this.slot = slot;
                this.priority = priority;
            }

            /** The predicate to evaluate. */
            public TraitCondition getCondition() {
                return condition;
            }

            /** The trait to add when the condition is true. */
            public AbstractTrait getTrait() {
                return trait;
            }

            /** The part slot, or {@code null} for all slots. */
            @Nullable
            public String getSlot() {
                return slot;
            }

            /** Higher priorities are assigned first. */
            public int getPriority() {
                return priority;
            }
        }
}
