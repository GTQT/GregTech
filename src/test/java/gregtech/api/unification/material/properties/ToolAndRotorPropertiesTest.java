package gregtech.api.unification.material.properties;

import net.minecraft.enchantment.Enchantment;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolAndRotorPropertiesTest {

    @Test
    void toolPropertyCopyIsolatesEnchantmentMapAndSupportsAllSetters() {
        Enchantment ench1 = Mockito.mock(Enchantment.class);
        Enchantment ench2 = Mockito.mock(Enchantment.class);
        ToolProperty orig = new ToolProperty();
        orig.setToolSpeed(5f).setToolAttackDamage(4f).setToolAttackSpeed(1.5f)
                .setToolDurability(500).setToolHarvestLevel(3).setToolEnchantability(14)
                .setShouldIgnoreCraftingTools(true).setUnbreakable(true).setMagnetic(true)
                .setDurabilityMultiplier(2);
        orig.addEnchantmentForTools(ench1, 2);
        ToolProperty copy = new ToolProperty(orig);
        copy.addEnchantmentForTools(ench2, 1.5, 0.5);
        assertEquals(1, orig.getEnchantments().size());
        assertEquals(2, copy.getEnchantments().size());
        assertEquals(5f, copy.getToolSpeed());
        assertEquals(4f, copy.getToolAttackDamage());
        assertEquals(1.5f, copy.getToolAttackSpeed());
        assertEquals(500, copy.getToolDurability());
        assertEquals(3, copy.getToolHarvestLevel());
        assertEquals(14, copy.getToolEnchantability());
        assertTrue(copy.getShouldIgnoreCraftingTools());
        assertTrue(copy.getUnbreakable());
        assertTrue(copy.isMagnetic());
        assertEquals(2, copy.getDurabilityMultiplier());
    }

    @Test
    void materialToolPropertyBuilderAndVerificationRespectGemVsIngot() {
        Enchantment ench = Mockito.mock(Enchantment.class);
        MaterialToolProperty prop = MaterialToolProperty.Builder.of(6f, 3f, 800, 3)
                .enchantability(18).attackSpeed(0.8f).ignoreCraftingTools()
                .unbreakable().enchantment(ench, 3).magnetic().durabilityMultiplier(4).build();
        assertEquals(18, prop.getToolEnchantability());
        assertEquals(0.8f, prop.getToolAttackSpeed());
        assertTrue(prop.getShouldIgnoreCraftingTools() && prop.getUnbreakable() && prop.isMagnetic());
        assertEquals(4, prop.getDurabilityMultiplier());
        MaterialProperties gem = new MaterialProperties();
        gem.setProperty(PropertyKey.GEM, new GemProperty());
        prop.verifyProperty(gem);
        assertFalse(gem.hasProperty(PropertyKey.INGOT));
        MaterialProperties plain = new MaterialProperties();
        prop.verifyProperty(plain);
        assertTrue(plain.hasProperty(PropertyKey.INGOT));
    }

    @Test
    void extraToolPropertyOverridesSelectivelyAndRejectsUnsupportedFlags() {
        ExtraToolProperty.OverrideToolProperty empty = new ExtraToolProperty.OverrideToolProperty();
        assertThrows(UnsupportedOperationException.class, () -> empty.setShouldIgnoreCraftingTools(true));
        assertThrows(UnsupportedOperationException.class, () -> empty.setUnbreakable(true));
        assertThrows(UnsupportedOperationException.class, empty::isMagnetic);
        Enchantment ench = Mockito.mock(Enchantment.class);
        ExtraToolProperty.OverrideToolProperty sword = ExtraToolProperty.Builder
                .of(8f, 5f, 1200, 4).attackSpeed(1.2f).enchantment(ench, 2)
                .durabilityMultiplier(3).build();
        ExtraToolProperty extra = new ExtraToolProperty();
        extra.setOverrideProperty("sword", sword);
        assertTrue(extra.hasOverrideProperty("sword"));
        assertSame(sword, extra.getOverrideProperty("sword"));
        assertNull(extra.getOverrideProperty("axe"));
        ToolProperty overridden = extra.getOverriddenResult("sword", null);
        assertEquals(8f, overridden.getToolSpeed());
        assertEquals(5f, overridden.getToolAttackDamage());
        assertEquals(1.2f, overridden.getToolAttackSpeed());
        assertEquals(1200, overridden.getToolDurability());
        assertEquals(4, overridden.getToolHarvestLevel());
        assertEquals(10, overridden.getToolEnchantability());
        assertEquals(3, overridden.getDurabilityMultiplier());
        assertEquals(1, overridden.getEnchantments().size());
        ToolProperty unchanged = extra.getOverriddenResult("axe", new MaterialToolProperty());
        assertEquals(100, unchanged.getToolDurability());
        extra.verifyProperty(new MaterialProperties());
    }

    @Test
    void rotorPropertyRejectsNonPositiveNaNAndInfinityAndRequiresIngot() {
        RotorProperty rotor = new RotorProperty(2.0f, 3.0f, 400);
        rotor.setSpeed(4.0f).setDamage(5.0f).setDurability(800);
        assertEquals(4.0f, rotor.getSpeed());
        assertEquals(5.0f, rotor.getDamage());
        assertEquals(800, rotor.getDurability());
        assertThrows(IllegalArgumentException.class, () -> rotor.setSpeed(0f));
        assertThrows(IllegalArgumentException.class, () -> rotor.setSpeed(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> rotor.setSpeed(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> rotor.setDamage(-1f));
        assertThrows(IllegalArgumentException.class, () -> rotor.setDamage(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> rotor.setDamage(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> rotor.setDurability(0));
        MaterialProperties mp = new MaterialProperties();
        rotor.verifyProperty(mp);
        assertTrue(mp.hasProperty(PropertyKey.INGOT));
    }
}
