package gregtech.integration.tconstruct.materials;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.ToolProperty;
import gregtech.integration.tconstruct.api.TraitRegistry;

import org.jetbrains.annotations.Nullable;
import slimeknights.tconstruct.library.traits.AbstractTrait;
import slimeknights.tconstruct.library.traits.ITrait;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Applies TiC traits to a material using the {@link TraitRegistry} API.
 *
 * <p>
 * A material receives:
 * <ol>
 * <li>one base trait from its {@link MaterialFamily};</li>
 * <li>at most one signature trait, selected by the first matching radiation rule, then the first matching composition
 * rule, then the first matching legacy property rule, then the first matching rule of the family's own trait pool;</li>
 * <li>all dynamic enchantment traits derived from the GT tool property.</li>
 * </ol>
 *
 * <p>
 * This keeps trait assignment bounded by material family and secondary conditions instead of by a hard trait count.
 * Composition lookups traverse nested alloys/compounds and every addition is deduplicated by trait id and slot, so
 * re-running the applier on an already processed TiC material is safe. TiC logs a fatal message when a trait is added
 * twice to the same slot, so the duplicate checks here are required, not defensive.
 */
final class MaterialTraitApplier {

    private MaterialTraitApplier() {}

    static void applyTraits(slimeknights.tconstruct.library.materials.Material ticMaterial,
                            Material gtMaterial, ToolProperty toolProp) {
        Set<String> applied = new HashSet<>();
        MaterialFamily family = MaterialFamily.of(gtMaterial);

        TraitRegistry.TraitEntry baseTrait = TraitRegistry.getFamilyBaseTrait(family);
        if (baseTrait != null) {
            applyTrait(ticMaterial, baseTrait.getTrait(), baseTrait.getSlot(), applied);
        }

        if (!applyRadioactiveSignature(ticMaterial, gtMaterial, toolProp, applied) &&
                !applyCompositionSignature(ticMaterial, gtMaterial, applied) &&
                !applyLegacyPropertySignature(ticMaterial, gtMaterial, toolProp, applied)) {
            applyFamilySignature(ticMaterial, gtMaterial, toolProp, family, applied);
        }

        toolProp.getEnchantments().forEach((enchantment, enchLevel) -> {
            int level = enchLevel.getLevel(toolProp.getToolHarvestLevel());
            if (level > 0) {
                applyTrait(ticMaterial,
                        TraitRegistry.getOrCreateEnchantmentTrait(enchantment, level), "head", applied);
            }
        });
    }

    /** Radioactive materials use their radiation pool first, so their signature trait is always radiation-specific. */
    private static boolean applyRadioactiveSignature(
            slimeknights.tconstruct.library.materials.Material ticMaterial,
            Material gtMaterial, ToolProperty toolProp, Set<String> applied) {
        for (TraitRegistry.PropertyEntry entry : TraitRegistry.getRadioactiveTraits()) {
            if (!entry.getCondition().test(gtMaterial, toolProp)) continue;
            applyTrait(ticMaterial, entry.getTrait(), entry.getSlot(), applied);
            return true;
        }
        return false;
    }

    /** Composition rules form the first signature pool; only the first matching rule is used. */
    private static boolean applyCompositionSignature(
            slimeknights.tconstruct.library.materials.Material ticMaterial,
            Material gtMaterial, Set<String> applied) {
        for (Map.Entry<Material, List<TraitRegistry.TraitEntry>> composition :
                TraitRegistry.getCompositionTraits().entrySet()) {
            if (!MaterialNature.containsComponent(gtMaterial, composition.getKey())) continue;
            for (TraitRegistry.TraitEntry entry : composition.getValue()) {
                applyTrait(ticMaterial, entry.getTrait(), entry.getSlot(), applied);
                return true;
            }
        }
        return false;
    }

    /** Legacy global property rules are still supported as a signature source for compatibility. */
    private static boolean applyLegacyPropertySignature(
            slimeknights.tconstruct.library.materials.Material ticMaterial,
            Material gtMaterial, ToolProperty toolProp, Set<String> applied) {
        for (TraitRegistry.PropertyEntry entry : TraitRegistry.getPropertyTraits()) {
            if (!entry.getCondition().test(gtMaterial, toolProp)) continue;
            applyTrait(ticMaterial, entry.getTrait(), entry.getSlot(), applied);
            return true;
        }
        return false;
    }

    /** The first matching rule of the material family's own pool becomes the signature trait. */
    private static void applyFamilySignature(
            slimeknights.tconstruct.library.materials.Material ticMaterial,
            Material gtMaterial, ToolProperty toolProp, MaterialFamily family, Set<String> applied) {
        for (TraitRegistry.PropertyEntry entry : TraitRegistry.getFamilyTraits(family)) {
            if (!entry.getCondition().test(gtMaterial, toolProp)) continue;
            applyTrait(ticMaterial, entry.getTrait(), entry.getSlot(), applied);
            return;
        }
    }

    private static void applyTrait(slimeknights.tconstruct.library.materials.Material ticMaterial,
                                   AbstractTrait trait, @Nullable String slot, Set<String> applied) {
        String key = trait.getIdentifier() + '@' + (slot == null ? "*" : slot);
        if (!applied.add(key)) return;
        if (hasTrait(ticMaterial, trait.getIdentifier(), slot)) return;
        if (slot != null) {
            ticMaterial.addTrait(trait, slot);
        } else {
            ticMaterial.addTrait(trait);
        }
    }

    /** Checks the target slot without relying on {@code hasTrait(id, null)}, which always returns false in TiC. */
    private static boolean hasTrait(slimeknights.tconstruct.library.materials.Material ticMaterial,
                                    String traitId, @Nullable String slot) {
        if (slot != null) return ticMaterial.hasTrait(traitId, slot);
        for (ITrait present : ticMaterial.getDefaultTraits()) {
            if (present.getIdentifier().equals(traitId)) return true;
        }
        return false;
    }
}
