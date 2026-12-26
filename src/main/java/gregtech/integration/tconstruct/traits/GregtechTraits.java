package gregtech.integration.tconstruct.traits;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.util.ResourceLocation;

import slimeknights.tconstruct.library.modifiers.Modifier;
import slimeknights.tconstruct.library.traits.AbstractTrait;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry for all gregtech custom TiC traits.
 *
 * <p>
 * Static traits are auto-registered with {@code TinkerRegistry} on class initialisation. Their display names and
 * descriptions live in the mod's lang files ({@code assets/gregtech/lang/}) under {@code modifier.<id>.name} /
 * {@code modifier.<id>.desc}.
 *
 * <p>
 * Note: undead bonus-damage is handled by TiC's built-in {@code TinkerTraits#holy}; this class only defines traits that
 * have no TiC equivalent.
 *
 * <p>
 * Dynamic enchantment traits are created on demand via {@link #getOrCreateEnchantmentTrait(Enchantment, int)} and their
 * translations are injected at runtime because the set of enchantments is not known at compile time.
 */
public final class GregtechTraits {

    /** Mining speed +30 % in the Nether — blast temperature ≥ 2500 K. */
    public static final AbstractTrait HEAT_RESISTANT = new TraitHeatResistant();

    /** 15 % chance to negate durability loss — non-unbreakable materials with durability ≥ 2000. */
    public static final AbstractTrait ANTI_CORROSION = new TraitAntiCorrosion();

    /**
     * Applies Slowness on hit. Kept for API compatibility; GTMT no longer auto-assigns it by blast temperature.
     * Cold materials now receive {@code TinkerTraits.aquadynamic} instead.
     */
    public static final AbstractTrait CRYOGENIC = new TraitCryogenic();

    /** Knockback +50 % — materials with attack damage ≥ 10. */
    public static final AbstractTrait HEAVY_BLOW = new TraitHeavyBlow();

    /** Bonus damage vs armored targets — GT harvest level ≥ 5 (Cobalt tier and above). */
    public static final AbstractTrait PIERCER = new TraitPiercer();

    /** +50 % mining speed and +3 damage at night — materials containing Gold, Platinum, Palladium, or Iridium. */
    public static final AbstractTrait MOONLIT = new TraitMoonlit();

    /** Zero durability loss — GT {@code isUnbreakable} flag. */
    public static final AbstractTrait UNBREAKABLE = new TraitUnbreakable();

    /** Mined drops go straight into the player's inventory — GT magnetic materials (IS_MAGNETIC flag or tool flag). */
    public static final AbstractTrait MAGNETIC = new TraitMagnetic();

    /** Night Vision while held — radioactive materials. Glowing materials receive ore insight instead. */
    public static final AbstractTrait LUMINOUS = new TraitLuminous();

    /** Radiation signature for moderately radioactive materials — hits inflict Wither I and make the target glow. */
    public static final AbstractTrait IRRADIATED = new TraitIrradiated();

    /** Radiation signature for highly radioactive materials — hits inflict Wither II and make the target glow. */
    public static final AbstractTrait FISSILE = new TraitFissile();

    /** Very fast materials — hits can knock the target away. */
    public static final AbstractTrait RESONANCE = new TraitResonance();

    /** Very heavy materials — mining stone yields sand, gravel, cobblestone, or stone. */
    public static final AbstractTrait CRUSHING = new TraitCrushing();

    /** High-attack materials — killing mobs can duplicate one of their drops. */
    public static final AbstractTrait SLAUGHTERING = new TraitSlaughtering();

    /** Brittle, high-attack materials — damage rises when the tool or player is close to death. */
    public static final AbstractTrait HEROIC = new TraitHeroic();

    /** Arcane gems — break, hit, and kill at night to repair the tool. */
    public static final AbstractTrait ARCANE = new TraitArcane();

    /** High-sifter materials — more experience, at the cost of some drops. */
    public static final AbstractTrait ANALYSING = new TraitAnalysing();

    /** Glowing materials — occasional Night Vision and a glow while held. */
    public static final AbstractTrait GLIMMER = new TraitGlimmer();

    /** Flammable or sticky materials — repair near grass and leaves, wear elsewhere. */
    public static final AbstractTrait NATURE_BOUND = new TraitNatureBound();

    /** Light, low-damage materials — faster on soft blocks, occasional failure on hard blocks. */
    public static final AbstractTrait SOFTY = new TraitSofty();

    /** Extremely durable materials — faster as they wear down, but drops can be lost. */
    public static final AbstractTrait PULVERIZING = new TraitPulverizing();

    /**
     * Mining a GT ore has a chance to drop one of this material's own ore byproducts — materials that are themselves
     * ores.
     */
    public static final AbstractTrait PROSPECTOR = new TraitProspector();

    /**
     * Mining a GT ore has a chance to drop a tiny dust of one of this alloy's components — alloys with dust-form
     * constituents.
     */
    public static final AbstractTrait AFFINITY = new TraitAffinity();

    /** Mining a GT ore has a chance to drop the ore block itself — gem materials. */
    public static final AbstractTrait CRYSTALLINE = new TraitCrystalline();

    /** Mining an ore sometimes repairs the tool — ore materials that declare no byproducts. */
    public static final AbstractTrait EARTH_EMISSARY = new TraitEarthEmissary();

    /** Mining an ore grants a short Haste + Speed burst — light or exceptionally fast materials. */
    public static final AbstractTrait HASTE_FRENZY = new TraitHasteFrenzy();

    /** Highlights nearby ores when an ore is broken — glowing or highly enchantable materials. */
    public static final AbstractTrait ORE_INSIGHT = new TraitOreInsight();

    /** Mining an ore sometimes drops a random raw ore — high-sifter-output or byproduct-rich materials. */
    public static final AbstractTrait SERENDIPITY = new TraitSerendipity();

    /** Consumes GT electric energy (GTEU) instead of durability. Cost: 1 modifier slot. */
    public static final ModifierGTElectric MODIFIER_GT_ELECTRIC = new ModifierGTElectric();

    /** All GT modifiers that carry additional capability providers. */
    public static final List<Modifier> MODIFIERS = Collections.singletonList(
            MODIFIER_GT_ELECTRIC
    );

    private static final Map<String, AbstractTrait> enchantmentTraitCache = new HashMap<>();

    private GregtechTraits() {}

    /**
     * Returns a TiC trait that applies the given vanilla enchantment to tools. Instances are cached by
     * {@code "<enchantment>_<level>"} to avoid duplicate registrations with {@code TinkerRegistry}. Display name and
     * description are provided directly by {@link TraitEnchantment} via its overridden {@code getLocalizedName()} /
     * {@code getLocalizedDesc()} methods.
     */
    public static AbstractTrait getOrCreateEnchantmentTrait(Enchantment enchantment, int level) {
        if (enchantment == null) {
            throw new IllegalArgumentException("enchantment must not be null");
        }
        ResourceLocation registryName = enchantment.getRegistryName();
        if (registryName == null) {
            throw new IllegalArgumentException("enchantment must be registered: " + enchantment);
        }
        String id = TraitMathHelper.enchantmentTraitId(registryName.getPath(), level);
        return enchantmentTraitCache.computeIfAbsent(id, k -> {
            int typeOrdinal = enchantment.type != null ? enchantment.type.ordinal() : -1;
            int color = TraitMathHelper.enchantmentTraitColor(typeOrdinal);
            return new TraitEnchantment(id, color, enchantment, level);
        });
    }
}
