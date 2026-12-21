package gregtech.integration.chisel;

import gregtech.common.blocks.StoneVariantBlock.StoneVariant;

import net.minecraft.item.EnumDyeColor;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChiselVariationHelperTest {

    @Test
    void lampImcGroupNameLowercasesWithRootLocale() {
        Locale prev = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            assertEquals("gt_lamp_white", ChiselVariationHelper.lampImcGroupName(EnumDyeColor.WHITE));
            assertEquals("gt_lamp_silver", ChiselVariationHelper.lampImcGroupName(EnumDyeColor.SILVER));
            assertEquals("gt_lamp_light_blue", ChiselVariationHelper.lampImcGroupName(EnumDyeColor.LIGHT_BLUE));
        } finally {
            Locale.setDefault(prev);
        }
    }

    @Test
    void stoneVariantFilterRespectsCobbleFlagAndRejectsNull() {
        assertFalse(ChiselVariationHelper.shouldIncludeStoneVariant(null, true));
        assertFalse(ChiselVariationHelper.shouldIncludeStoneVariant(StoneVariant.COBBLE, false));
        assertFalse(ChiselVariationHelper.shouldIncludeStoneVariant(StoneVariant.COBBLE_MOSSY, false));
        assertTrue(ChiselVariationHelper.shouldIncludeStoneVariant(StoneVariant.COBBLE, true));
        assertTrue(ChiselVariationHelper.shouldIncludeStoneVariant(StoneVariant.COBBLE_MOSSY, true));
        assertTrue(ChiselVariationHelper.shouldIncludeStoneVariant(StoneVariant.SMOOTH, false));
        assertTrue(ChiselVariationHelper.shouldIncludeStoneVariant(StoneVariant.BRICKS, false));
    }

    @Test
    void buildVariationTagAndModUtilityIdFormatCorrectly() {
        ResourceLocation blockId = ModUtility.id("stone_smooth");
        assertEquals("gregtech:stone_smooth", blockId.toString());

        NBTTagCompound tag = ChiselVariationHelper.buildVariationTag("marble", blockId, 3);
        assertEquals("marble", tag.getString("group"));
        assertEquals("gregtech:stone_smooth", tag.getString("block"));
        assertEquals(3, tag.getInteger("meta"));

        assertThrows(IllegalArgumentException.class,
                () -> ChiselVariationHelper.buildVariationTag("", blockId, 0));
    }
}
