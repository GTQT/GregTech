package gregtech.common.blocks;

import gregtech.api.GTValues;
import gregtech.api.block.IStateHarvestLevel;
import gregtech.api.items.toolitem.ToolClasses;
import gregtech.api.metatileentity.multiblock.CleanroomType;

import net.minecraft.util.IStringSerializable;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockVariantEnumsTest {

    @Test
    void batteryPartTypesHaveOrderedTiersAndLocaleSafeNames() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals("empty_tier_i", BlockBatteryPart.BatteryPartType.EMPTY_TIER_I.getName());
            assertEquals("lapotronic_iv", BlockBatteryPart.BatteryPartType.LAPOTRONIC_IV.getBatteryName());
        } finally {
            Locale.setDefault(previous);
        }

        long previousCapacity = 0L;
        for (BlockBatteryPart.BatteryPartType type : BlockBatteryPart.BatteryPartType.values()) {
            if (type.name().startsWith("EMPTY_")) {
                assertEquals(-1, type.getTier());
                assertEquals(0L, type.getCapacity());
            } else {
                assertTrue(type.getTier() >= GTValues.EV);
                assertTrue(type.getCapacity() > previousCapacity);
                previousCapacity = type.getCapacity();
            }
        }
        assertEquals(Long.MAX_VALUE, BlockBatteryPart.BatteryPartType.ULTIMATE_MAX.getCapacity());
    }

    @Test
    void cleanroomAndGlassCasingTypesExposeExpectedTiersAndCleanroomTypes() {
        assertNull(BlockCleanroomCasing.CasingType.PLASCRETE.getCleanroomType());
        assertEquals(-1, BlockCleanroomCasing.CasingType.PLASCRETE.getTier());
        assertEquals("plascrete", BlockCleanroomCasing.CasingType.PLASCRETE.toString());
        assertEquals(CleanroomType.CLEANROOM, BlockCleanroomCasing.CasingType.FILTER_CASING.getCleanroomType());
        assertEquals(0, BlockCleanroomCasing.CasingType.FILTER_CASING.getTier());
        assertEquals(CleanroomType.STERILE_CLEANROOM,
                BlockCleanroomCasing.CasingType.FILTER_CASING_STERILE.getCleanroomType());
        assertEquals(1, BlockCleanroomCasing.CasingType.FILTER_CASING_STERILE.getTier());

        assertUniqueNames(BlockGlassCasing.CasingType.values());
        assertEquals(GTValues.MV, BlockGlassCasing.CasingType.TEMPERED_GLASS.getGlassTier());
        assertEquals(GTValues.HV, BlockGlassCasing.CasingType.CLEANROOM_GLASS.getGlassTier());
        assertEquals(GTValues.IV, BlockGlassCasing.CasingType.LAMINATED_GLASS.getGlassTier());
        assertEquals(GTValues.UV, BlockGlassCasing.CasingType.FUSION_GLASS.getGlassTier());
    }

    @Test
    void stoneVariantsAndStoneTypesPreserveIdsKeysHardnessAndColors() {
        assertEquals(14, StoneVariantBlock.StoneVariant.values().length);
        assertEquals(2.0f, StoneVariantBlock.StoneVariant.COBBLE.hardness);
        assertEquals(2.0f, StoneVariantBlock.StoneVariant.COBBLE_MOSSY.hardness);
        assertEquals(1.5f, StoneVariantBlock.StoneVariant.SMOOTH.hardness);
        assertEquals(10.0f, StoneVariantBlock.StoneVariant.SMOOTH.resistance);
        assertEquals("stone_windmill_a", StoneVariantBlock.StoneVariant.WINDMILL_A.id);
        assertEquals("stone_bricks_windmill_a", StoneVariantBlock.StoneVariant.WINDMILL_A.translationKey);
        assertEquals("stone_bricks_windmill_b", StoneVariantBlock.StoneVariant.WINDMILL_B.translationKey);

        assertUniqueNames(StoneVariantBlock.StoneType.values());
        for (StoneVariantBlock.StoneType type : StoneVariantBlock.StoneType.values()) {
            assertNotNull(type.mapColor);
        }
    }

    @Test
    void machineCasingAndNamedVariantEnumsHaveUniqueNonEmptyNames() {
        assertEquals(15, BlockMachineCasing.MachineCasingType.values().length);
        assertEquals("ultra_low_voltage", BlockMachineCasing.MachineCasingType.ULV.getName());
        assertEquals("maximum_voltage", BlockMachineCasing.MachineCasingType.MAX.getName());
        assertUniqueNames(BlockMachineCasing.MachineCasingType.values());
        assertUniqueNames(BlockComputerCasing.CasingType.values());
        assertEquals("computer_casing", BlockComputerCasing.CasingType.COMPUTER_CASING.toString());
        assertUniqueNames(BlockHermeticCasing.HermeticCasingsType.values());
        assertUniqueNames(BlockLargeMultiblockCasing.CasingType.values());
        assertUniqueNames(BlockMultiblockCasing.MultiblockCasingType.values());
        assertUniqueNames(BlockPanelling.PanellingType.values());
        assertUniqueNames(BlockUniqueCasing.UniqueCasingType.values());
        assertUniqueNames(BlockWarningSign.SignType.values());
        assertUniqueNames(BlockWarningSign1.SignType.values());
    }

    @Test
    void harvestLevelCasingEnumsProvideValidToolsAndNonNegativeLevels() {
        assertHarvestEnum(BlockAsphalt.BlockType.values(), ToolClasses.PICKAXE);
        assertHarvestEnum(BlockBoilerCasing.BoilerCasingType.values(), ToolClasses.WRENCH);
        assertHarvestEnum(BlockFireboxCasing.FireboxCasingType.values(), ToolClasses.WRENCH);
        assertHarvestEnum(BlockFissionCasing.FissionCasingType.values(), ToolClasses.WRENCH);
        assertHarvestEnum(BlockFusionCasing.CasingType.values(), ToolClasses.WRENCH);
        assertHarvestEnum(BlockGasCentrifugeCasing.GasCentrifugeCasingType.values(), ToolClasses.PICKAXE);
        assertHarvestEnum(BlockNuclearCasing.NuclearCasingType.values(), ToolClasses.PICKAXE);
        assertHarvestEnum(BlockNuclearReactorCasing.NuclearReactorType.values(), ToolClasses.WRENCH);
        assertHarvestEnum(BlockTurbineCasing.TurbineCasingType.values(), ToolClasses.WRENCH);
    }

    private static void assertUniqueNames(IStringSerializable[] values) {
        Set<String> seen = new HashSet<>();
        for (IStringSerializable value : values) {
            String name = value.getName();
            assertNotNull(name);
            assertFalse(name.isEmpty());
            assertTrue(seen.add(name), "Duplicate variant name: " + name);
        }
    }

    private static <E extends IStringSerializable & IStateHarvestLevel> void assertHarvestEnum(E[] values,
                                                                                             String expectedTool) {
        assertUniqueNames(values);
        for (E value : values) {
            assertTrue(value.getHarvestLevel(null) >= 0);
            assertEquals(expectedTool, value.getHarvestTool(null));
        }
    }
}
