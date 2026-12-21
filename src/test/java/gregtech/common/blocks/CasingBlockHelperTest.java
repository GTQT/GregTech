package gregtech.common.blocks;

import gregtech.api.items.toolitem.ToolClasses;

import net.minecraft.util.BlockRenderLayer;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CasingBlockHelperTest {

    @Test
    void batteryNameIsLocaleRootLowercaseAndTooltipDependsOnCapacity() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("empty_tier_i", CasingBlockHelper.formatBatteryName("EMPTY_TIER_I"));
            assertEquals("lapotronic_iv", CasingBlockHelper.formatBatteryName("LAPOTRONIC_IV"));
        } finally {
            Locale.setDefault(previous);
        }

        assertEquals(CasingBlockHelper.BATTERY_EMPTY_TOOLTIP, CasingBlockHelper.getBatteryTooltipKey(0L));
        assertEquals(CasingBlockHelper.BATTERY_CAPACITY_TOOLTIP, CasingBlockHelper.getBatteryTooltipKey(1L));
        assertEquals(CasingBlockHelper.BATTERY_CAPACITY_TOOLTIP, CasingBlockHelper.getBatteryTooltipKey(-1L));
        assertEquals(CasingBlockHelper.BATTERY_CAPACITY_TOOLTIP, CasingBlockHelper.getBatteryTooltipKey(Long.MAX_VALUE));
    }

    @Test
    void cleanroomHarvestAndFilterTooltipsDistinguishPlascreteAndFilters() {
        assertEquals(2, CasingBlockHelper.getCleanroomHarvestLevel(true));
        assertEquals(1, CasingBlockHelper.getCleanroomHarvestLevel(false));
        assertEquals(ToolClasses.PICKAXE, CasingBlockHelper.getCleanroomHarvestTool(true));
        assertEquals(ToolClasses.WRENCH, CasingBlockHelper.getCleanroomHarvestTool(false));

        assertNull(CasingBlockHelper.getCleanroomFilterTooltipKey(BlockCleanroomCasing.CasingType.PLASCRETE));
        assertNull(CasingBlockHelper.getCleanroomFilterTooltipKey(null));
        assertEquals(CasingBlockHelper.CLEANROOM_FILTER_TOOLTIP,
                CasingBlockHelper.getCleanroomFilterTooltipKey(BlockCleanroomCasing.CasingType.FILTER_CASING));
        assertEquals(CasingBlockHelper.CLEANROOM_STERILE_TOOLTIP,
                CasingBlockHelper.getCleanroomFilterTooltipKey(BlockCleanroomCasing.CasingType.FILTER_CASING_STERILE));
    }

    @Test
    void machineCasingNamesAndCreativeTabVisibilityRespectHighTierBoundary() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("insane_voltage", CasingBlockHelper.formatVoltageCasingName("Insane Voltage"));
            assertEquals("ultra_low_voltage", CasingBlockHelper.formatVoltageCasingName("Ultra Low Voltage"));
        } finally {
            Locale.setDefault(previous);
        }

        assertTrue(CasingBlockHelper.shouldShowMachineCasingInTab(0, 9, false));
        assertTrue(CasingBlockHelper.shouldShowMachineCasingInTab(9, 9, false));
        assertFalse(CasingBlockHelper.shouldShowMachineCasingInTab(10, 9, false));
        assertTrue(CasingBlockHelper.shouldShowMachineCasingInTab(10, 9, true));
        assertTrue(CasingBlockHelper.shouldShowMachineCasingInTab(14, 9, true));
    }

    @Test
    void steamCasingTooltipsSplitBronzeSteelAndFallbackByOrdinal() {
        assertNull(CasingBlockHelper.getSteamCasingTooltipKey(-1));
        assertEquals(CasingBlockHelper.STEAM_BRONZE_TOOLTIP, CasingBlockHelper.getSteamCasingTooltipKey(0));
        assertEquals(CasingBlockHelper.STEAM_BRONZE_TOOLTIP, CasingBlockHelper.getSteamCasingTooltipKey(1));
        assertEquals(CasingBlockHelper.STEAM_STEEL_TOOLTIP, CasingBlockHelper.getSteamCasingTooltipKey(2));
        assertEquals(CasingBlockHelper.STEAM_STEEL_TOOLTIP, CasingBlockHelper.getSteamCasingTooltipKey(3));
        assertNull(CasingBlockHelper.getSteamCasingTooltipKey(4));
        assertNull(CasingBlockHelper.getSteamCasingTooltipKey(5));
    }

    @Test
    void uniqueCasingBloomAndRenderLayerRulesAvoidShadersModTautology() {
        BlockUniqueCasing.UniqueCasingType coil = BlockUniqueCasing.UniqueCasingType.MOLYBDENUM_DISILICIDE_COIL;
        BlockUniqueCasing.UniqueCasingType vent = BlockUniqueCasing.UniqueCasingType.HEAT_VENT;
        BlockUniqueCasing.UniqueCasingType wheel = BlockUniqueCasing.UniqueCasingType.CRUSHING_WHEELS;

        assertTrue(CasingBlockHelper.isUniqueCasingBloomEnabled(coil, true));
        assertFalse(CasingBlockHelper.isUniqueCasingBloomEnabled(coil, false));
        assertTrue(CasingBlockHelper.isUniqueCasingBloomEnabled(vent, false));
        assertTrue(CasingBlockHelper.isUniqueCasingBloomEnabled(vent, true));
        assertFalse(CasingBlockHelper.isUniqueCasingBloomEnabled(wheel, true));
        assertFalse(CasingBlockHelper.isUniqueCasingBloomEnabled(null, true));

        assertTrue(CasingBlockHelper.isUniqueCasingBaseLayer(coil, BlockRenderLayer.SOLID));
        assertFalse(CasingBlockHelper.isUniqueCasingBaseLayer(coil, BlockRenderLayer.CUTOUT));
        assertTrue(CasingBlockHelper.isUniqueCasingBaseLayer(vent, BlockRenderLayer.CUTOUT));
        assertFalse(CasingBlockHelper.isUniqueCasingBaseLayer(vent, BlockRenderLayer.SOLID));
    }

    @Test
    void uniqueCasingSecondaryLayerAndStoneVariantSmoothRuleEvaluateExactMatches() {
        assertTrue(CasingBlockHelper.matchesUniqueCasingSecondaryLayer(
                BlockRenderLayer.CUTOUT, true, BlockRenderLayer.CUTOUT));
        assertFalse(CasingBlockHelper.matchesUniqueCasingSecondaryLayer(
                BlockRenderLayer.TRANSLUCENT, true, BlockRenderLayer.CUTOUT));
        assertFalse(CasingBlockHelper.matchesUniqueCasingSecondaryLayer(null, true, null));
        assertTrue(CasingBlockHelper.matchesUniqueCasingSecondaryLayer(
                BlockRenderLayer.CUTOUT, false, BlockRenderLayer.SOLID));
        assertFalse(CasingBlockHelper.matchesUniqueCasingSecondaryLayer(
                BlockRenderLayer.SOLID, false, BlockRenderLayer.SOLID));

        assertTrue(CasingBlockHelper.isSmoothStoneVariant(StoneVariantBlock.StoneVariant.SMOOTH));
        assertFalse(CasingBlockHelper.isSmoothStoneVariant(StoneVariantBlock.StoneVariant.COBBLE));
        assertFalse(CasingBlockHelper.isSmoothStoneVariant(StoneVariantBlock.StoneVariant.BRICKS));
        assertFalse(CasingBlockHelper.isSmoothStoneVariant(null));

        assertTrue(CasingBlockHelper.isConcreteStoneType(StoneVariantBlock.StoneType.CONCRETE_LIGHT));
        assertTrue(CasingBlockHelper.isConcreteStoneType(StoneVariantBlock.StoneType.CONCRETE_DARK));
        assertFalse(CasingBlockHelper.isConcreteStoneType(StoneVariantBlock.StoneType.BLACK_GRANITE));
        assertFalse(CasingBlockHelper.isConcreteStoneType(StoneVariantBlock.StoneType.MARBLE));
        assertFalse(CasingBlockHelper.isConcreteStoneType(null));
    }
}
