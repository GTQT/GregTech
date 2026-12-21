package gregtech.integration.theoneprobe.provider;

import net.minecraft.util.text.TextFormatting;

import mcjty.theoneprobe.api.TextStyleClass;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CoverDisplayHelperTest {

    @Test
    void formatsTransferRateAndTransferModeLines() {
        assertEquals("{*key.a*}", CoverDisplayHelper.lang("key.a"));

        String importRate = CoverDisplayHelper.formatTransferRate(true, " items/", 64, 20);
        assertEquals(TextStyleClass.OK + "{*gregtech.top.mode.import*} " +
                TextStyleClass.LABEL + "64 items/20tick", importRate);

        String exportRate = CoverDisplayHelper.formatTransferRate(false, " L/", 1280, 1);
        assertEquals(TextStyleClass.OK + "{*gregtech.top.mode.export*} " +
                TextStyleClass.LABEL + "1,280 L/1tick", exportRate);

        assertEquals(TextStyleClass.OK + "{*mode.exact*}" + TextStyleClass.LABEL + " 16 items 20tick",
                CoverDisplayHelper.formatTransferMode("mode.exact", false, "items ", 16, 20, false));
        assertEquals(TextStyleClass.OK + "{*mode.any*}",
                CoverDisplayHelper.formatTransferMode("mode.any", true, "items ", 16, 20, false));
        assertEquals(TextStyleClass.OK + "{*mode.exact*}",
                CoverDisplayHelper.formatTransferMode("mode.exact", false, "items ", 16, 20, true));
    }

    @Test
    void formatsVoidingFilterAndLinkColorLines() {
        assertEquals(TextFormatting.RED + "{*void.overflow*} 500 L",
                CoverDisplayHelper.formatVoiding("void.overflow", false, "L", 500, false));
        assertEquals(TextFormatting.RED + "{*void.any*}",
                CoverDisplayHelper.formatVoiding("void.any", true, "L", 500, false));
        assertEquals(TextFormatting.RED + "{*void.overflow*}",
                CoverDisplayHelper.formatVoiding("void.overflow", false, "L", 500, true));

        assertEquals(TextStyleClass.WARNING + "{*filter.mode*}",
                CoverDisplayHelper.formatFilterMode("filter.mode"));

        assertNull(CoverDisplayHelper.formatOreDictFilterLine(null));
        assertNull(CoverDisplayHelper.formatOreDictFilterLine(""));
        assertEquals(TextStyleClass.INFO + "{*gregtech.top.filter.label*}ingot*",
                CoverDisplayHelper.formatOreDictFilterLine("ingot*"));

        assertEquals(TextStyleClass.INFO + "{*gregtech.top.filter.label*}{*smart.mode*}",
                CoverDisplayHelper.formatSmartFilterLine("smart.mode"));

        assertNull(CoverDisplayHelper.formatLinkColorLine(null));
        assertNull(CoverDisplayHelper.formatLinkColorLine(""));
        assertEquals(TextStyleClass.INFO + "{*gregtech.top.link_cover.color*} #FF00AA",
                CoverDisplayHelper.formatLinkColorLine("#FF00AA"));
    }

    @Test
    void selectsBucketUnitsScalesFluidAndEvaluatesModePredicates() {
        assertEquals(5, CoverDisplayHelper.scaleFluidAmount(5_400, true));
        assertEquals(5_400, CoverDisplayHelper.scaleFluidAmount(5_400, false));
        assertEquals("cover.bucket.mode.bucket_rate", CoverDisplayHelper.pumpRateUnitKey(true));
        assertEquals("cover.bucket.mode.milli_bucket_rate", CoverDisplayHelper.pumpRateUnitKey(false));
        assertEquals("gregtech.top.unit.fluid_buckets", CoverDisplayHelper.fluidUnitKey(true));
        assertEquals("gregtech.top.unit.fluid_milibuckets", CoverDisplayHelper.fluidUnitKey(false));

        assertEquals(128, CoverDisplayHelper.effectiveLinkRate(true, true, 128));
        assertEquals(0, CoverDisplayHelper.effectiveLinkRate(true, false, 128));
        assertEquals(0, CoverDisplayHelper.effectiveLinkRate(false, true, 128));

        assertTrue(CoverDisplayHelper.shouldShowRegularRate(false, false));
        assertTrue(CoverDisplayHelper.shouldShowRegularRate(true, true));
        assertFalse(CoverDisplayHelper.shouldShowRegularRate(true, false));

        assertTrue(CoverDisplayHelper.isWhitelistFilterActive(true, false));
        assertFalse(CoverDisplayHelper.isWhitelistFilterActive(true, true));
        assertFalse(CoverDisplayHelper.isWhitelistFilterActive(false, false));
    }
}
