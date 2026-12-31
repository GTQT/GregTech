package gregtech.api.util;

import gregtech.api.util.tooltips.AbstractTooltipComponent;
import gregtech.api.util.tooltips.ConditionalComponent;
import gregtech.api.util.tooltips.ITooltipComponent;
import gregtech.api.util.tooltips.TooltipBuilder;
import gregtech.common.ConfigHolder;

import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fluids.FluidStack;

import com.cleanroommc.modularui.api.drawable.IKey;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TooltipAndKeyUtilTest {

    @Test
    void trailingModNamesKeepTheEventLineAndAdvancedTooltipDetails() {
        String title = "ME Output Bus";
        String yellow = "§eGregTech§r";
        String blue = "§9§oGregTech§r";
        String registry = "§8gregtech:machine";
        List<String> lines = new ArrayList<>(Arrays.asList(title, yellow, blue));
        TooltipFormattingHelper.deduplicateTrailingModName(lines, "GregTech");
        assertEquals(Arrays.asList(title, yellow), lines);

        lines.addAll(Arrays.asList(registry, blue, " §9§OGregTech§R "));
        TooltipFormattingHelper.deduplicateTrailingModName(lines, " §EGregTech§r ");
        assertEquals(Arrays.asList(title, yellow, registry), lines);
        lines.addAll(Arrays.asList(blue, "§xGregTech"));
        TooltipFormattingHelper.deduplicateTrailingModName(lines, "GregTech");
        assertEquals(Arrays.asList(title, yellow, registry, blue, "§xGregTech"), lines);
    }

    @Test
    void soleModNamesTitlesAndEmptyTargetsArePreserved() {
        String mod = "§9§oGregTech§r";
        TooltipFormattingHelper.deduplicateTrailingModName(null, "GregTech");
        for (List<String> expected : Arrays.asList(Arrays.asList("Bus", mod),
                Arrays.asList("Bus", "Details", mod), Arrays.asList("GregTech", "Details", mod))) {
            List<String> lines = new ArrayList<>(expected);
            TooltipFormattingHelper.deduplicateTrailingModName(lines, "GregTech");
            assertEquals(expected, lines);
        }

        List<String> lines = new ArrayList<>(Arrays.asList("Bus", "§e", "§9§o§r"));
        TooltipFormattingHelper.deduplicateTrailingModName(lines, null);
        TooltipFormattingHelper.deduplicateTrailingModName(lines, "");
        TooltipFormattingHelper.deduplicateTrailingModName(lines, " §K§r ");
        assertEquals(Arrays.asList("Bus", "§e", "§9§o§r"), lines);
    }

    @Test
    void tooltipFormattingHelperCoversFluidAndPollutionHelpers() {
        assertFalse(TooltipFormattingHelper.hasCustomFluidTooltip(null));
        assertFalse(TooltipFormattingHelper.hasCustomFluidTooltip(""));
        assertFalse(TooltipFormattingHelper.hasCustomFluidTooltip("null"));
        assertTrue(TooltipFormattingHelper.hasCustomFluidTooltip("gt.fluid.tip"));
        assertEquals(" 288 L = 2 * 144 L", TooltipFormattingHelper.formatIngotMolBreakdown(288, 144));
        assertEquals(" 300 L = 2 * 144 L + 12 L", TooltipFormattingHelper.formatIngotMolBreakdown(300, 144));
        assertThrows(IllegalArgumentException.class, () -> TooltipFormattingHelper.formatIngotMolBreakdown(100, 0));
        assertEquals("gregtech", TooltipFormattingHelper.extractModIdFromFluidName("gregtech:oxygen"));
        assertThrows(IllegalStateException.class, () -> TooltipFormattingHelper.extractModIdFromFluidName(null));
        assertThrows(IllegalStateException.class, () -> TooltipFormattingHelper.extractModIdFromFluidName("nocolon"));
        assertThrows(IllegalStateException.class, () -> TooltipFormattingHelper.extractModIdFromFluidName(":bad"));
        assertEquals(2.5, TooltipFormattingHelper.computePollutionFluxPerSecond(1000.0));
        assertEquals("10", TooltipFormattingHelper.formatPollutionValue(10.0));
        assertEquals("2.50", TooltipFormattingHelper.formatPollutionValue(2.5));
    }

    @Test
    void ingotBreakdownRequiresShiftAndMoreThanOneIngot() {
        assertNull(TooltipFormattingHelper.ingotMolTooltip(145, false, Locale.ROOT));
        assertNull(TooltipFormattingHelper.ingotMolTooltip(143, true, Locale.ROOT));
        assertNull(TooltipFormattingHelper.ingotMolTooltip(144, true, Locale.ROOT));
        assertEquals(" 145 L = 1 * 144 L + 1 L", TooltipFormattingHelper.ingotMolTooltip(145, true, Locale.ROOT));
        assertEquals(" 288 L = 2 * 144 L", TooltipFormattingHelper.ingotMolTooltip(288, true, Locale.ROOT));
        assertEquals(" 300 L = 2 * 144 L + 12 L", TooltipFormattingHelper.ingotMolTooltip(300, true, Locale.ROOT));
        assertEquals(" 1,440 L = 10 * 144 L", TooltipFormattingHelper.ingotMolTooltip(1440, true, Locale.ROOT));
        assertEquals(" 1.440 L = 10 * 144 L", TooltipFormattingHelper.ingotMolTooltip(1440, true, Locale.GERMANY));
    }

    @Test
    void conditionalComponentHonorsConditionFlag() {
        List<String> out = new ArrayList<>();
        ITooltipComponent custom = (mte, tip) -> tip.add("hello");
        ConditionalComponent disabled = new ConditionalComponent(false, custom);
        ConditionalComponent enabled = new ConditionalComponent(true, custom);

        disabled.addInformation(null, out);
        assertTrue(out.isEmpty());
        enabled.addInformation(null, out);
        assertEquals(Arrays.asList("hello"), out);
    }

    @Test
    void tooltipBuilderRespectsConditionsAndPollutionConfig() {
        List<String> out = new ArrayList<>();
        ITooltipComponent custom = (mte, tip) -> tip.add("hello");
        AbstractTooltipComponent defaultOn = new AbstractTooltipComponent() {
            @Override
            public void addInformation(gregtech.api.metatileentity.MetaTileEntity mte, List<String> tip) {
                if (condition) tip.add("on");
            }
        };
        boolean prev = ConfigHolder.machines.enablePollution;
        try {
            ConfigHolder.machines.enablePollution = false;
            TooltipBuilder builder = TooltipBuilder.createDefault().add(defaultOn).addIf(false, custom)
                    .addIf(true, custom).addPollution(0.0).addPollution(10.0)
                    .addTooltips("k").addStructure().addRecipe().addRecipe(null).addParallel(2)
                    .addSteamMachine(2).addHeatMachine(2).structureFrom("p").addBatch().addLaser()
                    .addBlast().addCoilLogic().addSpecialLogic().addPerfectOC().addParallelLogicType(null);
            assertSame(builder, builder.addIf(false, custom));
            ConfigHolder.machines.enablePollution = true;
            assertSame(builder, builder.addPollution(0.0).addPollution(10.0));
            TooltipBuilder.create().add(defaultOn).addIf(false, custom).addIf(true, custom).build(null, out);
            assertEquals(Arrays.asList("on", "hello"), out);
        } finally {
            ConfigHolder.machines.enablePollution = prev;
        }
    }

    @Test
    void keyUtilCreatesTextNumberLangAndNullSafeFluidKeys() {
        assertEquals("abc", KeyUtil.string("abc").getFormatted());
        assertTrue(KeyUtil.string(() -> "dyn").getFormatted().endsWith("dyn"));
        assertSame(IKey.EMPTY, KeyUtil.string(TextFormatting.RED, (String) null));
        assertSame(IKey.EMPTY, KeyUtil.string(TextFormatting.RED, (String) null, "a"));
        assertTrue(KeyUtil.string(TextFormatting.RED, "x").getFormatted().endsWith(TextFormatting.RED + "x"));
        assertEquals("10", KeyUtil.number(10L).getFormatted());
        assertTrue(KeyUtil.number(TextFormatting.GREEN, () -> 5L, "L").getFormatted()
                .endsWith(TextFormatting.GREEN + "5L"));
        assertSame(IKey.EMPTY, KeyUtil.fluid((FluidStack) null));
        assertSame(IKey.EMPTY, KeyUtil.fluid(TextFormatting.AQUA, (FluidStack) null));
        assertSame(IKey.EMPTY, KeyUtil.fluid((net.minecraftforge.fluids.Fluid) null));
        IKey body = KeyUtil.string("body");
        assertSame(body, KeyUtil.setHover(body));
    }
}
