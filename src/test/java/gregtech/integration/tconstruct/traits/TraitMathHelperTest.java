package gregtech.integration.tconstruct.traits;

import gregtech.integration.tconstruct.handler.ToolCapabilityHandler;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import org.junit.jupiter.api.Test;
import slimeknights.tconstruct.library.modifiers.Modifier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class TraitMathHelperTest {

    @Test
    void enchantmentIdAndColorValidateInputsAndFormatLevels() {
        assertEquals("gregtech_ench_sharpness", TraitMathHelper.enchantmentTraitId("sharpness", 1));
        assertEquals("gregtech_ench_looting_3", TraitMathHelper.enchantmentTraitId("looting", 3));
        assertThrows(IllegalArgumentException.class, () -> TraitMathHelper.enchantmentTraitId("", 1));
        assertThrows(IllegalArgumentException.class, () -> TraitMathHelper.enchantmentTraitId("sharpness", 0));

        assertEquals(0xFFD700, TraitMathHelper.enchantmentTraitColor(-1));
        assertEquals(0x4488BB, TraitMathHelper.enchantmentTraitColor(0));
        assertEquals(0x112233 * 2 + 0x4488BB, TraitMathHelper.enchantmentTraitColor(2));
    }

    @Test
    void applyEnchantmentToNbtAppendsUpgradesAndKeepsHigherLevels() {
        NBTTagCompound root = new NBTTagCompound();
        assertFalse(TraitMathHelper.applyEnchantmentToNbt(root, -1, 1));
        assertFalse(TraitMathHelper.applyEnchantmentToNbt(root, 16, 0));

        assertTrue(TraitMathHelper.applyEnchantmentToNbt(root, 16, 2));
        assertTrue(TraitMathHelper.applyEnchantmentToNbt(root, 21, 1));
        assertTrue(TraitMathHelper.applyEnchantmentToNbt(root, 0, 1));
        assertFalse(TraitMathHelper.applyEnchantmentToNbt(root, 16, 2));
        assertFalse(TraitMathHelper.applyEnchantmentToNbt(root, 16, 1));
        assertTrue(TraitMathHelper.applyEnchantmentToNbt(root, 16, 4));

        NBTTagList list = root.getTagList("ench", 10);
        assertEquals(3, list.tagCount());
        assertEquals((short) 16, list.getCompoundTagAt(0).getShort("id"));
        assertEquals((short) 4, list.getCompoundTagAt(0).getShort("lvl"));
        assertEquals((short) 21, list.getCompoundTagAt(1).getShort("id"));
        assertEquals((short) 1, list.getCompoundTagAt(1).getShort("lvl"));
        assertEquals((short) 0, list.getCompoundTagAt(2).getShort("id"));
        assertEquals((short) 1, list.getCompoundTagAt(2).getShort("lvl"));
    }

    @Test
    void traitCombatAndMiningFormulasMatchExactMultipliers() {
        assertTrue(TraitMathHelper.shouldNegateCorrosionDamage(0.0f));
        assertTrue(TraitMathHelper.shouldNegateCorrosionDamage(0.1499f));
        assertFalse(TraitMathHelper.shouldNegateCorrosionDamage(0.15f));

        assertEquals(13.0f, TraitMathHelper.calcHeatResistantSpeed(10.0f, -1), 1e-5f);
        assertEquals(10.0f, TraitMathHelper.calcHeatResistantSpeed(10.0f, 0), 1e-5f);

        assertEquals(3.5f, TraitMathHelper.calcHeavyBlowKnockback(2.0f, 2.5f), 1e-5f);

        assertEquals(10.0f, TraitMathHelper.calcMoonlitSpeed(10.0f, true), 1e-5f);
        assertEquals(15.0f, TraitMathHelper.calcMoonlitSpeed(10.0f, false), 1e-5f);
        assertEquals(7.0f, TraitMathHelper.calcMoonlitDamage(7.0f, true), 1e-5f);
        assertEquals(10.0f, TraitMathHelper.calcMoonlitDamage(7.0f, false), 1e-5f);

        assertEquals(8.0f, TraitMathHelper.calcPiercerDamage(6.0f, 8.0f, 0), 1e-5f);
        assertEquals(11.0f, TraitMathHelper.calcPiercerDamage(6.0f, 8.0f, 1), 1e-5f);
    }

    @Test
    void rollChanceUsesHalfOpenIntervalAndValidatesBounds() {
        assertTrue(TraitMathHelper.rollChance(0.0f, 0.1f));
        assertTrue(TraitMathHelper.rollChance(0.0999f, 0.1f));
        assertFalse(TraitMathHelper.rollChance(0.1f, 0.1f));
        assertFalse(TraitMathHelper.rollChance(-0.1f, 0.1f));
        assertFalse(TraitMathHelper.rollChance(0.5f, 0.1f));
        assertThrows(IllegalArgumentException.class, () -> TraitMathHelper.rollChance(0.5f, 0.0f));
        assertThrows(IllegalArgumentException.class, () -> TraitMathHelper.rollChance(0.5f, 1.1f));
    }

    @Test
    void miningTraitScalingUsesExpectedBounds() {
        assertEquals(0.20f, TraitMathHelper.calcEarthEmissaryChance(5), 1e-5f);
        assertEquals(0.5f, TraitMathHelper.calcEarthEmissaryChance(100), 1e-5f);
        assertEquals(12, TraitMathHelper.calcEarthEmissaryRestore(5));
        assertEquals(32, TraitMathHelper.calcEarthEmissaryRestore(100));

        assertEquals(3, TraitMathHelper.calcHasteFrenzyExtraSeconds(5));
        assertEquals(6, TraitMathHelper.calcHasteFrenzyExtraSeconds(100));
        assertEquals(1, TraitMathHelper.calcHasteFrenzyAmplifier(5));
        assertEquals(2, TraitMathHelper.calcHasteFrenzyAmplifier(100));

        assertEquals(6, TraitMathHelper.calcOreInsightRadius(5));
        assertEquals(10, TraitMathHelper.calcOreInsightRadius(100));
        assertEquals(0.10f, TraitMathHelper.calcSerendipityChance(5), 1e-5f);
        assertEquals(0.25f, TraitMathHelper.calcSerendipityChance(100), 1e-5f);
    }

    @Test
    void toolCapabilityHandlerRejectsNullModifierOrFactory() {
        Modifier mod = mock(Modifier.class);
        assertThrows(IllegalArgumentException.class,
                () -> ToolCapabilityHandler.addModifierCap(null, stack -> null));
        assertThrows(IllegalArgumentException.class,
                () -> ToolCapabilityHandler.addModifierCap(mod, null));
    }
}
