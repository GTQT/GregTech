package gregtech.integration.jei.utils;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CollapsibleItemGroupsNameTest {

    @Test
    void prefersExplicitLangKeyWhenPresentAndFallsBackCleanlyForAddonPrefixes() {
        Map<String, String> lang = new HashMap<>();
        lang.put("gregtech.jei.group.oreprefix.plate", "GT Plates");
        lang.put("item.material.oreprefix.seedCrystal", "%s Seed Crystal");
        lang.put("item.material.oreprefix.boule", "%s单晶棒");
        lang.put("item.material.oreprefix.block", "Block of %s");

        assertEquals("gregtech.jei.group.oreprefix.plate",
                CollapsibleItemGroups.resolvePrefixDisplayName("plate", lang::containsKey, fmt(lang)));
        assertEquals("Seed Crystal",
                CollapsibleItemGroups.resolvePrefixDisplayName("seedCrystal", lang::containsKey, fmt(lang)));
        assertEquals("单晶棒",
                CollapsibleItemGroups.resolvePrefixDisplayName("boule", lang::containsKey, fmt(lang)));
        assertEquals("Block",
                CollapsibleItemGroups.resolvePrefixDisplayName("block", lang::containsKey, fmt(lang)));
        assertEquals("Plate Super Dense",
                CollapsibleItemGroups.resolvePrefixDisplayName("plateSuperDense", lang::containsKey, fmt(lang)));
    }

    @Test
    void resolvesToolGroupNamesFromExplicitKeyTranslationOrHumanizedId() {
        Map<String, String> lang = new HashMap<>();
        lang.put("gregtech.jei.group.tool.mallet", "GT Soft Mallets");
        lang.put("item.gt.tool.butchery_knife.hv.name", "%s Butchery Knife (HV)");

        assertEquals("gregtech.jei.group.tool.mallet",
                CollapsibleItemGroups.resolveToolDisplayName("mallet", "item.gt.tool.mallet.name",
                        lang::containsKey, fmt(lang)));
        assertEquals("Butchery Knife (HV)",
                CollapsibleItemGroups.resolveToolDisplayName("butchery_knife.hv", "item.gt.tool.butchery_knife.hv",
                        lang::containsKey, fmt(lang)));
        assertEquals("Custom Cutter IV",
                CollapsibleItemGroups.resolveToolDisplayName("custom_cutter.iv", "item.gt.tool.custom_cutter.iv.name",
                        lang::containsKey, fmt(lang)));
    }

    @Test
    void resolvesAddonMachineGroupNamesInEnglishAndChineseWithoutLeakingRawKeys() {
        Map<String, String> lang = new HashMap<>();
        lang.put("gtqtcore.machine.naquadah_reactor.ev.name", "Naquadah Reactor Mk I");
        lang.put("gtqtcore.machine.naquadah_reactor.iv.name", "Naquadah Reactor Mk II");
        lang.put("pollution.machine.magic_absorber.lv.name", "Weak Magic Energy Absorber");
        lang.put("pollution.machine.magic_absorber.mv.name", "Apprentice Magic Energy Absorber");
        lang.put("pollution.machine.magic_absorber_zh.lv.name", "虚弱魔法能源吸收器");
        lang.put("pollution.machine.magic_absorber_zh.mv.name", "学徒魔法能源吸收器");
        lang.put("gtqtcore.machine.huge_bus.lv.name", "§7LV§r巨型输入总线(单槽)");
        lang.put("gtqtcore.machine.huge_bus.mv.name", "§bMV§r巨型输入总线(4槽)");

        assertEquals("Naquadah Reactor", CollapsibleItemGroups.resolveMachineDisplayName(
                "gtqtcore.machine.naquadah_reactor",
                Arrays.asList("gtqtcore.machine.naquadah_reactor.ev.name",
                        "gtqtcore.machine.naquadah_reactor.iv.name"),
                lang::containsKey, fmt(lang)));
        assertEquals("Magic Energy Absorber", CollapsibleItemGroups.resolveMachineDisplayName(
                "pollution.machine.magic_absorber",
                Arrays.asList("pollution.machine.magic_absorber.lv.name",
                        "pollution.machine.magic_absorber.mv.name"),
                lang::containsKey, fmt(lang)));
        assertEquals("魔法能源吸收器", CollapsibleItemGroups.resolveMachineDisplayName(
                "pollution.machine.magic_absorber_zh",
                Arrays.asList("pollution.machine.magic_absorber_zh.lv.name",
                        "pollution.machine.magic_absorber_zh.mv.name"),
                lang::containsKey, fmt(lang)));
        assertEquals("巨型输入总线", CollapsibleItemGroups.resolveMachineDisplayName(
                "gtqtcore.machine.huge_bus",
                Arrays.asList("gtqtcore.machine.huge_bus.lv.name", "gtqtcore.machine.huge_bus.mv.name"),
                lang::containsKey, fmt(lang)));

        String untranslated = CollapsibleItemGroups.resolveMachineDisplayName(
                "addon.machine.crystal_grower", Collections.singletonList("addon.machine.crystal_grower.lv.name"),
                lang::containsKey, fmt(lang));
        assertEquals("Crystal Grower", untranslated);
        assertFalse(untranslated.startsWith("gregtech.jei.group."));
    }

    @Test
    void groupCategoriesUseSubtleBackgroundAndDistinctBorderAlpha() {
        for (CollapsibleItemGroups.GroupCategory category : CollapsibleItemGroups.GroupCategory.values()) {
            int bgAlpha = (category.backgroundColor >>> 24) & 0xFF;
            int borderAlpha = (category.borderColor >>> 24) & 0xFF;
            assertEquals(0x33, bgAlpha);
            assertEquals(0xCC, borderAlpha);
            assertTrue((category.backgroundColor & 0x00FFFFFF) != 0);
            assertTrue((category.borderColor & 0x00FFFFFF) != 0);
        }
    }

    private static BiFunction<String, Object[], String> fmt(Map<String, String> lang) {
        return (key, args) -> {
            String value = lang.getOrDefault(key, key);
            return args.length == 0 ? value : String.format(Locale.ROOT, value, args);
        };
    }
}
