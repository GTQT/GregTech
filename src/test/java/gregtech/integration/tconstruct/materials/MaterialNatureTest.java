package gregtech.integration.tconstruct.materials;

import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.info.MaterialFlags;
import gregtech.api.unification.material.properties.OreProperty;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.properties.RadioactiveProperty;
import gregtech.api.unification.material.properties.ToolProperty;
import gregtech.api.unification.stack.MaterialStack;

import com.google.common.collect.ImmutableList;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MaterialNatureTest {

    @Test
    void numericThresholdsAreInclusiveAtConfiguredBoundaries() {
        assertTrue(MaterialNature.isLightweight(MaterialNature.LIGHTWEIGHT_MAX_MASS));
        assertFalse(MaterialNature.isLightweight(MaterialNature.LIGHTWEIGHT_MAX_MASS + 1));
        assertTrue(MaterialNature.isHeavy(MaterialNature.HEAVY_MIN_MASS));
        assertFalse(MaterialNature.isHeavy(MaterialNature.HEAVY_MIN_MASS - 1));
        assertTrue(MaterialNature.isVeryHeavy(MaterialNature.VERY_HEAVY_MIN_MASS));
        assertFalse(MaterialNature.isVeryHeavy(MaterialNature.VERY_HEAVY_MIN_MASS - 1));
        assertTrue(MaterialNature.isEnchantable(MaterialNature.ENCHANTABILITY_THRESHOLD));
        assertFalse(MaterialNature.isEnchantable(MaterialNature.ENCHANTABILITY_THRESHOLD - 1));
        assertTrue(MaterialNature.isAutosmeltHot(MaterialNature.AUTOSMELT_BLAST_TEMPERATURE));
        assertFalse(MaterialNature.isAutosmeltHot(MaterialNature.AUTOSMELT_BLAST_TEMPERATURE - 1));
        assertTrue(MaterialNature.isHighAttack(MaterialNature.HIGH_ATTACK_THRESHOLD));
        assertFalse(MaterialNature.isHighAttack(MaterialNature.HIGH_ATTACK_THRESHOLD - 0.01f));
    }

    @Test
    void effectiveDurabilityAppliesMultiplierAndSaturates() {
        ToolProperty plain = new ToolProperty(1f, 1f, 1000, 2);
        ToolProperty boosted = new ToolProperty(1f, 1f, 1000, 2).setDurabilityMultiplier(2);
        ToolProperty saturated = new ToolProperty(1f, 1f, Integer.MAX_VALUE, 2).setDurabilityMultiplier(2);

        assertEquals(1000, MaterialNature.effectiveDurability(plain));
        assertEquals(2000, MaterialNature.effectiveDurability(boosted));
        assertEquals(Integer.MAX_VALUE, MaterialNature.effectiveDurability(saturated));
    }

    @Test
    void fastAndArcaneThresholdsAreInclusive() {
        assertTrue(MaterialNature.isArcane(MaterialNature.ARCANE_ENCHANTABILITY_THRESHOLD));
        assertFalse(MaterialNature.isArcane(MaterialNature.ARCANE_ENCHANTABILITY_THRESHOLD - 1));
        assertTrue(MaterialNature.isFast(new ToolProperty().setToolSpeed(MaterialNature.FAST_TOOL_SPEED)));
        assertFalse(MaterialNature.isFast(new ToolProperty().setToolSpeed(MaterialNature.FAST_TOOL_SPEED - 0.01f)));
        assertTrue(MaterialNature.isVeryFast(new ToolProperty().setToolSpeed(MaterialNature.VERY_FAST_TOOL_SPEED)));
        assertFalse(MaterialNature.isVeryFast(new ToolProperty().setToolSpeed(MaterialNature.VERY_FAST_TOOL_SPEED - 0.01f)));
    }

    @Test
    void durabilityThresholdsSeparateBrittleAndExtremelyDurableTools() {
        ToolProperty brittle = new ToolProperty(1f, 1f, MaterialNature.LOW_DURABILITY_THRESHOLD - 1, 2);
        ToolProperty threshold = new ToolProperty(1f, 1f, MaterialNature.LOW_DURABILITY_THRESHOLD, 2);
        ToolProperty extreme = new ToolProperty(1f, 1f, MaterialNature.VERY_HIGH_DURABILITY_THRESHOLD, 2);
        ToolProperty belowExtreme = new ToolProperty(1f, 1f,
                MaterialNature.VERY_HIGH_DURABILITY_THRESHOLD - 1, 2);

        assertTrue(MaterialNature.hasLowDurability(brittle));
        assertFalse(MaterialNature.hasLowDurability(threshold));
        assertTrue(MaterialNature.hasVeryHighDurability(extreme));
        assertFalse(MaterialNature.hasVeryHighDurability(belowExtreme));
    }

    @Test
    void radioactiveAndGlowingMaterialsUseDifferentTraitSources() {
        Material radioactive = mock(Material.class);
        when(radioactive.hasProperty(PropertyKey.RADIOACTIVE)).thenReturn(true);
        assertTrue(MaterialNature.isLuminous(radioactive));
        assertFalse(MaterialNature.isGlowing(radioactive));

        Material glowing = mock(Material.class);
        when(glowing.hasFlag(MaterialFlags.GLOWING)).thenReturn(true);
        assertFalse(MaterialNature.isLuminous(glowing));
        assertTrue(MaterialNature.isGlowing(glowing));
    }

    @Test
    void organicMaterialsAreFlammableOrSticky() {
        Material flammable = mock(Material.class);
        when(flammable.hasFlag(MaterialFlags.FLAMMABLE)).thenReturn(true);
        Material sticky = mock(Material.class);
        when(sticky.hasFlag(MaterialFlags.STICKY)).thenReturn(true);

        assertTrue(MaterialNature.isOrganic(flammable));
        assertTrue(MaterialNature.isOrganic(sticky));
        assertFalse(MaterialNature.isOrganic(mock(Material.class)));
    }

    @Test
    void materialFamilyUsesPrimaryPropertyAndCompositionShape() {
        Material polymer = mock(Material.class);
        when(polymer.hasProperty(PropertyKey.POLYMER)).thenReturn(true);
        when(polymer.hasProperty(PropertyKey.GEM)).thenReturn(true);
        assertEquals(MaterialFamily.POLYMER, MaterialFamily.of(polymer));

        Material gem = mock(Material.class);
        when(gem.hasProperty(PropertyKey.GEM)).thenReturn(true);
        assertEquals(MaterialFamily.GEM, MaterialFamily.of(gem));

        Material alloy = mock(Material.class);
        when(alloy.hasProperty(PropertyKey.INGOT)).thenReturn(true);
        when(alloy.getMaterialComponents()).thenReturn(ImmutableList.of(
                new MaterialStack(mock(Material.class), 1),
                new MaterialStack(mock(Material.class), 1)));
        assertEquals(MaterialFamily.ALLOY, MaterialFamily.of(alloy));

        Material metal = mock(Material.class);
        when(metal.hasProperty(PropertyKey.INGOT)).thenReturn(true);
        when(metal.getMaterialComponents()).thenReturn(ImmutableList.of());
        assertEquals(MaterialFamily.METAL, MaterialFamily.of(metal));
        assertEquals(MaterialFamily.OTHER, MaterialFamily.of(mock(Material.class)));
    }

    @Test
    void radioactivityReadsHazardPropertyAndFallsBackForRadioactiveElements() {
        Material material = mock(Material.class);
        when(material.hasProperty(PropertyKey.RADIOACTIVE)).thenReturn(true);
        when(material.getProperty(PropertyKey.RADIOACTIVE)).thenReturn(new RadioactiveProperty(1.5f));
        assertEquals(1.5f, MaterialNature.getRadioactivity(material), 1e-5f);

        Material elementOnly = mock(Material.class);
        when(elementOnly.isRadioactive()).thenReturn(true);
        assertEquals(1.0f, MaterialNature.getRadioactivity(elementOnly), 1e-5f);
        assertEquals(0f, MaterialNature.getRadioactivity(mock(Material.class)), 1e-5f);
    }

    @Test
    void prospectorPoolUsesDustFormOreByproducts() {
        Material byproduct = mock(Material.class);
        when(byproduct.hasProperty(PropertyKey.DUST)).thenReturn(true);
        Material nonDust = mock(Material.class);
        when(nonDust.hasProperty(PropertyKey.DUST)).thenReturn(false);
        OreProperty ore = new OreProperty();
        ore.setOreByProducts(byproduct, nonDust);

        Material oreMaterial = mock(Material.class);
        when(oreMaterial.hasProperty(PropertyKey.ORE)).thenReturn(true);
        when(oreMaterial.getProperty(PropertyKey.ORE)).thenReturn(ore);

        assertEquals(Collections.singletonList(byproduct), MaterialNature.getProspectorPool(oreMaterial));
        assertTrue(MaterialNature.hasOreByproducts(oreMaterial));
    }

    @Test
    void affinityPoolUsesDustFormComponentsWithoutDuplicates() {
        Material copper = mock(Material.class);
        when(copper.hasProperty(PropertyKey.DUST)).thenReturn(true);
        Material tin = mock(Material.class);
        when(tin.hasProperty(PropertyKey.DUST)).thenReturn(true);
        Material carbon = mock(Material.class);
        when(carbon.hasProperty(PropertyKey.DUST)).thenReturn(false);

        Material alloy = mock(Material.class);
        when(alloy.getMaterialComponents()).thenReturn(ImmutableList.of(
                new MaterialStack(copper, 2),
                new MaterialStack(copper, 1),
                new MaterialStack(tin, 1),
                new MaterialStack(carbon, 1)));

        assertEquals(Arrays.asList(copper, tin), MaterialNature.getAffinityPool(alloy));
        assertTrue(MaterialNature.isAlloy(alloy));
    }

    @Test
    void compositionLookupFindsNestedComponents() {
        Material target = mock(Material.class);
        when(target.getMaterialComponents()).thenReturn(ImmutableList.of());
        Material middle = mock(Material.class);
        when(middle.getMaterialComponents()).thenReturn(ImmutableList.of(new MaterialStack(target, 1)));
        Material top = mock(Material.class);
        when(top.getMaterialComponents()).thenReturn(ImmutableList.of(new MaterialStack(middle, 1)));

        assertTrue(MaterialNature.containsComponent(top, target));
        assertFalse(MaterialNature.containsComponent(target, top));
        assertTrue(MaterialNature.containsComponent(target, target));
    }
}
