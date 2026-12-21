package gregtech.integration.groovy;

import gregtech.api.GTValues;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.store.FluidStorageKeys;
import gregtech.api.unification.Element;
import gregtech.api.unification.Elements;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GroovyScriptHelperTest {

    @Test
    void splitObjectNameAndMaterialResourceHandleDomainsAndEdgeCases() {
        assertArrayEquals(new String[] { GTValues.MODID, "ingotIron" },
                GroovyScriptHelper.splitObjectName("ingotIron"));
        assertArrayEquals(new String[] { GTValues.MODID, "ingotIron" },
                GroovyScriptHelper.splitObjectName(":ingotIron"));
        assertArrayEquals(new String[] { "a", "foo" }, GroovyScriptHelper.splitObjectName("a:foo"));
        assertArrayEquals(new String[] { "mod", "a:b" }, GroovyScriptHelper.splitObjectName("mod:a:b"));
        assertThrows(IllegalArgumentException.class, () -> GroovyScriptHelper.splitObjectName(null));

        assertArrayEquals(new String[] { "pack", "steel" },
                GroovyScriptHelper.splitMaterialResource("steel", "pack"));
        assertArrayEquals(new String[] { "pack", "steel" },
                GroovyScriptHelper.splitMaterialResource(":steel", "pack"));
        assertArrayEquals(new String[] { "custom", "steel" },
                GroovyScriptHelper.splitMaterialResource("custom:steel", "pack"));
        assertArrayEquals(new String[] { GTValues.MODID, "steel" },
                GroovyScriptHelper.splitMaterialResource("steel", null));
        assertThrows(IllegalArgumentException.class, () -> GroovyScriptHelper.splitMaterialResource(null, "pack"));
    }

    @Test
    void propertyNormalizersAndFluidStorageKeyMapAllCases() {
        assertEquals(-1, GroovyScriptHelper.normalizeOverride(0));
        assertEquals(200, GroovyScriptHelper.normalizeOverride(200));
        assertEquals(2, GroovyScriptHelper.normalizeDustHarvestLevel(0));
        assertEquals(4, GroovyScriptHelper.normalizeDustHarvestLevel(4));
        assertEquals(2, GroovyScriptHelper.normalizeToolHarvestLevel(0));
        assertEquals(3, GroovyScriptHelper.normalizeToolHarvestLevel(3));
        assertEquals(10, GroovyScriptHelper.normalizeToolEnchantability(0));
        assertEquals(14, GroovyScriptHelper.normalizeToolEnchantability(14));
        assertEquals(1, GroovyScriptHelper.normalizeOreMultiplier(0));
        assertEquals(3, GroovyScriptHelper.normalizeOreMultiplier(3));
        assertEquals(1, GroovyScriptHelper.normalizeDurabilityMultiplier(0));
        assertEquals(1, GroovyScriptHelper.normalizeDurabilityMultiplier(-2));
        assertEquals(5, GroovyScriptHelper.normalizeDurabilityMultiplier(5));

        assertSame(FluidStorageKeys.LIQUID, GroovyScriptHelper.toFluidStorageKey(FluidState.LIQUID));
        assertSame(FluidStorageKeys.GAS, GroovyScriptHelper.toFluidStorageKey(FluidState.GAS));
        assertSame(FluidStorageKeys.PLASMA, GroovyScriptHelper.toFluidStorageKey(FluidState.PLASMA));
        assertThrows(IllegalArgumentException.class, () -> GroovyScriptHelper.toFluidStorageKey(null));
    }

    @Test
    void findElementByNameOrSymbolMatchesDirectAndShortSymbols() {
        Element iron = Elements.Fe;
        Element hydrogen = Elements.H;
        Element sixChar = new Element(1, 1, -1, null, "SixSym", "ABCDEF", false) {};
        Element sevenChar = new Element(1, 1, -1, null, "SevenSym", "ABCDEFG", false) {};

        assertSame(iron, GroovyScriptHelper.findElementByNameOrSymbol("Iron", iron, Collections.emptyList()));
        assertSame(hydrogen, GroovyScriptHelper.findElementByNameOrSymbol(
                "H", null, Arrays.asList(null, iron, hydrogen)));
        assertSame(sixChar, GroovyScriptHelper.findElementByNameOrSymbol(
                "ABCDEF", null, Arrays.asList(sixChar, sevenChar)));
        assertNull(GroovyScriptHelper.findElementByNameOrSymbol("ABCDEFG", null, Arrays.asList(sixChar, sevenChar)));
        assertNull(GroovyScriptHelper.findElementByNameOrSymbol("Xx", null, Arrays.asList(iron, hydrogen)));
        assertNull(GroovyScriptHelper.findElementByNameOrSymbol(null, null, Arrays.asList(iron, hydrogen)));
    }

    @Test
    void groovyItemAndRemoveLineFormattingHandlesEmptyNbtAndMultipliers() {
        assertEquals("metaitem('plate.iron')",
                GroovyScriptHelper.formatGroovyItemExpression("plate.iron", "item('a')", null, 1));
        assertEquals("item('minecraft:stick').withNbt([k:1]) * 4",
                GroovyScriptHelper.formatGroovyItemExpression(null, "item('minecraft:stick')", "[k:1]", 4));
        assertEquals("", GroovyScriptHelper.formatGroovyItemExpression(null, null, "[k:1]", 4));

        assertEquals("mods.gregtech.alloy_smelter.removeByInput(30, null, null)",
                GroovyScriptHelper.formatRecipeRemoveLine(
                        "alloy_smelter", 30, Collections.emptyList(), Collections.emptyList()));
        assertEquals("mods.gregtech.mixer.removeByInput(120, [item('a'), item('b')], [fluid('water')])",
                GroovyScriptHelper.formatRecipeRemoveLine(
                        "mixer", 120, Arrays.asList("item('a')", "item('b')"),
                        Collections.singletonList("fluid('water')")));
    }
}
