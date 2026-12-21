package gregtech.common.blocks;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockLampHelperPropertyTest {

    @Property
    void encodedMetaMatchesLowFourBitsOfAnyDecodedMeta(@ForAll int rawMeta) {
        boolean bloom = BlockLampHelper.isBloomEnabled(rawMeta);
        boolean light = BlockLampHelper.isLightEnabled(rawMeta);
        boolean inverted = BlockLampHelper.isInverted(rawMeta);
        boolean powered = BlockLampHelper.isPowered(rawMeta);

        int encoded = BlockLampHelper.encodeMeta(bloom, light, inverted, powered);
        assertEquals(rawMeta & 0xF, encoded);
        assertTrue(encoded >= 0 && encoded < 16);
    }

    @Property
    void damageDroppedAlwaysClearsPoweredAndStaysWithinItemRange(@ForAll int rawMeta) {
        int dropped = BlockLampHelper.damageDropped(rawMeta);

        assertTrue(dropped >= 0 && dropped < BlockLampHelper.ITEM_METADATA_STATES);
        assertFalse(BlockLampHelper.isPowered(dropped));
        assertEquals(BlockLampHelper.isBloomEnabled(rawMeta), BlockLampHelper.isBloomEnabled(dropped));
        assertEquals(BlockLampHelper.isLightEnabled(rawMeta), BlockLampHelper.isLightEnabled(dropped));
        assertEquals(BlockLampHelper.isInverted(rawMeta), BlockLampHelper.isInverted(dropped));
    }

    @Property
    void lightValueAndBloomMatchLightActivityTruthTable(@ForAll boolean bloom, @ForAll boolean light,
                                                       @ForAll boolean inverted, @ForAll boolean powered) {
        boolean active = inverted == powered;
        int expectedLight = light && active ? BlockLampHelper.LIGHT_LEVEL_ACTIVE : BlockLampHelper.LIGHT_LEVEL_INACTIVE;

        assertEquals(active, BlockLampHelper.isLightActive(inverted, powered));
        assertEquals(expectedLight, BlockLampHelper.getLightValue(light, inverted, powered));
        assertEquals(bloom && active, BlockLampHelper.isBloomRenderActive(bloom, inverted, powered));
    }
}
