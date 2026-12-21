package gregtech.common.blocks.wood;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockSlab;
import net.minecraft.util.EnumFacing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WoodBlockHelperTest {

    @Test
    void plankBlockTypeAndSlabMetadataRoundTripAllVariantsAndHalves() {
        assertEquals(2, BlockGregPlanks.BlockType.values().length);
        assertEquals("rubber", BlockGregPlanks.BlockType.RUBBER_PLANK.getName());
        assertEquals("treated", BlockGregPlanks.BlockType.TREATED_PLANK.getName());
        assertEquals(0, WoodBlockHelper.encodeDoubleSlabMeta(BlockGregPlanks.BlockType.RUBBER_PLANK));
        assertEquals(1, WoodBlockHelper.encodeDoubleSlabMeta(BlockGregPlanks.BlockType.TREATED_PLANK));

        for (BlockGregPlanks.BlockType type : BlockGregPlanks.BlockType.values()) {
            for (BlockSlab.EnumBlockHalf half : BlockSlab.EnumBlockHalf.values()) {
                int meta = WoodBlockHelper.encodeHalfSlabMeta(type, half);
                assertEquals(type, WoodBlockHelper.slabBlockTypeFromMeta(meta));
                assertEquals(half, WoodBlockHelper.slabHalfFromMeta(meta));
            }
        }
        assertEquals("tile.wood_slab.rubber", WoodBlockHelper.slabTranslationKey("tile.wood_slab", 0));
        assertEquals("tile.wood_slab.treated", WoodBlockHelper.slabTranslationKey("tile.wood_slab", 9));
    }

    @Test
    void leavesMetadataEncodesInvertedDecayableBitAndCheckDecayBit() {
        assertEquals(0, WoodBlockHelper.encodeLeavesMeta(true, false));
        assertEquals(1, WoodBlockHelper.encodeLeavesMeta(false, false));
        assertEquals(2, WoodBlockHelper.encodeLeavesMeta(true, true));
        assertEquals(3, WoodBlockHelper.encodeLeavesMeta(false, true));

        for (int meta = 0; meta < 4; meta++) {
            boolean decayable = WoodBlockHelper.isLeavesDecayable(meta);
            boolean checkDecay = WoodBlockHelper.isLeavesCheckDecay(meta);
            assertEquals(meta, WoodBlockHelper.encodeLeavesMeta(decayable, checkDecay));
        }
        assertTrue(WoodBlockHelper.isLeavesDecayable(12));
        assertFalse(WoodBlockHelper.isLeavesDecayable(13));
        assertTrue(WoodBlockHelper.isLeavesCheckDecay(14));
        assertFalse(WoodBlockHelper.isLeavesCheckDecay(12));
    }

    @Test
    void saplingMetadataAndGrowthThresholdsEnforceStageLightAndRoll() {
        assertEquals(0, WoodBlockHelper.encodeSaplingMeta(0));
        assertEquals(8, WoodBlockHelper.encodeSaplingMeta(1));
        assertEquals(0, WoodBlockHelper.saplingStageFromMeta(0));
        assertEquals(0, WoodBlockHelper.saplingStageFromMeta(7));
        assertEquals(1, WoodBlockHelper.saplingStageFromMeta(8));
        assertEquals(1, WoodBlockHelper.saplingStageFromMeta(15));

        assertFalse(WoodBlockHelper.hasEnoughLightForSaplingGrowth(8));
        assertTrue(WoodBlockHelper.hasEnoughLightForSaplingGrowth(9));
        assertTrue(WoodBlockHelper.hasEnoughLightForSaplingGrowth(15));
        assertTrue(WoodBlockHelper.passesSaplingGrowthRoll(0));
        assertFalse(WoodBlockHelper.passesSaplingGrowthRoll(1));
        assertTrue(WoodBlockHelper.shouldAdvanceSaplingStageOnly(0));
        assertFalse(WoodBlockHelper.shouldAdvanceSaplingStageOnly(1));
    }

    @Test
    void doorBoundingBoxFacingResolvesClosedOpenHingesAndFallbacks() {
        assertEquals(EnumFacing.SOUTH, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.SOUTH, false, false));
        assertEquals(EnumFacing.WEST, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.SOUTH, true, false));
        assertEquals(EnumFacing.EAST, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.SOUTH, true, true));

        assertEquals(EnumFacing.WEST, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.WEST, false, true));
        assertEquals(EnumFacing.NORTH, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.WEST, true, false));
        assertEquals(EnumFacing.SOUTH, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.WEST, true, true));

        assertEquals(EnumFacing.NORTH, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.NORTH, false, false));
        assertEquals(EnumFacing.EAST, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.NORTH, true, false));
        assertEquals(EnumFacing.WEST, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.NORTH, true, true));

        assertEquals(EnumFacing.EAST, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.EAST, false, true));
        assertEquals(EnumFacing.SOUTH, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.EAST, true, false));
        assertEquals(EnumFacing.NORTH, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.EAST, true, true));
        assertEquals(EnumFacing.EAST, WoodBlockHelper.resolveDoorBoundingBoxFacing(EnumFacing.UP, false, false));
        assertEquals(EnumFacing.NORTH, WoodBlockHelper.resolveDoorBoundingBoxFacing(null, true, true));
    }

    @Test
    void doorDropRuleDropsItemOnlyForLowerHalf() {
        assertTrue(WoodBlockHelper.shouldDropDoorItem(BlockDoor.EnumDoorHalf.LOWER));
        assertFalse(WoodBlockHelper.shouldDropDoorItem(BlockDoor.EnumDoorHalf.UPPER));
        assertFalse(WoodBlockHelper.shouldDropDoorItem(null));

        assertEquals(1, WoodBlockHelper.SLAB_VARIANT_MASK);
        assertEquals(8, WoodBlockHelper.SLAB_TOP_HALF_BIT);
        assertEquals(1, WoodBlockHelper.LEAVES_NON_DECAYABLE_BIT);
        assertEquals(2, WoodBlockHelper.LEAVES_CHECK_DECAY_BIT);
        assertEquals(8, WoodBlockHelper.SAPLING_STAGE_BIT);
        assertEquals(9, WoodBlockHelper.SAPLING_MIN_GROWTH_LIGHT);
        assertEquals(30, WoodBlockHelper.SAPLING_GROWTH_CHANCE_BOUND);
    }

    @Property(tries = 120)
    void packedWoodMetadataMasksPreserveCanonicalBits(@ForAll int rawMeta) {
        int canonicalSlab = WoodBlockHelper.encodeHalfSlabMeta(
                WoodBlockHelper.slabBlockTypeFromMeta(rawMeta),
                WoodBlockHelper.slabHalfFromMeta(rawMeta));
        assertEquals(rawMeta & 9, canonicalSlab);

        int canonicalLeaves = WoodBlockHelper.encodeLeavesMeta(
                WoodBlockHelper.isLeavesDecayable(rawMeta),
                WoodBlockHelper.isLeavesCheckDecay(rawMeta));
        assertEquals(rawMeta & 3, canonicalLeaves);

        int canonicalSapling = WoodBlockHelper.encodeSaplingMeta(
                WoodBlockHelper.saplingStageFromMeta(rawMeta));
        assertEquals(rawMeta & 8, canonicalSapling);
    }
}
