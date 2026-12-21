package gregtech.common.blocks.wood;

import io.netty.buffer.Unpooled;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeTapHelperTest {

    @Test
    void facingMetadataPlacementAndDetachmentCheckAllSixSides() {
        BlockPos origin = new BlockPos(10, 64, -5);
        for (EnumFacing facing : EnumFacing.VALUES) {
            int meta = TreeTapHelper.metaFromAttachedFacing(facing);
            assertEquals(facing, TreeTapHelper.attachedFacingFromMeta(meta));
            assertEquals(facing.getOpposite(), TreeTapHelper.attachedFacingForPlacement(facing));

            BlockPos attached = TreeTapHelper.attachedBlockPos(origin, facing);
            assertEquals(origin.offset(facing), attached);
            assertTrue(TreeTapHelper.shouldCheckDetachment(origin, facing, attached));
            assertFalse(TreeTapHelper.shouldCheckDetachment(origin, facing, origin));
            assertFalse(TreeTapHelper.shouldCheckDetachment(origin, facing, origin.offset(facing.getOpposite())));
        }
    }

    @Test
    void durabilityRestorationAndDropGuardPreventNegativeDamageOrEmptyDrop() {
        assertEquals(64, TreeTapHelper.computeInitialDurability(64, 0));
        assertEquals(20, TreeTapHelper.computeInitialDurability(64, 44));
        assertEquals(0, TreeTapHelper.computeInitialDurability(64, 64));
        assertEquals(0, TreeTapHelper.computeInitialDurability(64, 80));

        assertEquals(0, TreeTapHelper.computeRestoredItemDamage(64, 64));
        assertEquals(44, TreeTapHelper.computeRestoredItemDamage(64, 20));
        assertEquals(0, TreeTapHelper.computeRestoredItemDamage(64, 100));

        assertTrue(TreeTapHelper.shouldDropTapOnBreak(1, true, false));
        assertFalse(TreeTapHelper.shouldDropTapOnBreak(0, true, false));
        assertFalse(TreeTapHelper.shouldDropTapOnBreak(-1, true, false));
        assertFalse(TreeTapHelper.shouldDropTapOnBreak(5, false, false));
        assertFalse(TreeTapHelper.shouldDropTapOnBreak(5, true, true));
    }

    @Test
    void tickCadenceResinYieldAndBreakThresholdMatchTileEntityRules() {
        assertTrue(TreeTapHelper.shouldTick(true, false));
        assertFalse(TreeTapHelper.shouldTick(false, false));
        assertFalse(TreeTapHelper.shouldTick(true, true));

        assertTrue(TreeTapHelper.shouldAttemptAutoHarvest(0L));
        assertFalse(TreeTapHelper.shouldAttemptAutoHarvest(1L));
        assertFalse(TreeTapHelper.shouldAttemptAutoHarvest(99L));
        assertTrue(TreeTapHelper.shouldAttemptAutoHarvest(100L));
        assertTrue(TreeTapHelper.shouldAttemptAutoHarvest(500L));

        assertEquals(1, TreeTapHelper.computeResinDropCount(0));
        assertEquals(2, TreeTapHelper.computeResinDropCount(1));
        assertEquals(9, TreeTapHelper.decrementDurability(10));
        assertFalse(TreeTapHelper.shouldBreakAfterHarvest(1));
        assertTrue(TreeTapHelper.shouldBreakAfterHarvest(0));
        assertTrue(TreeTapHelper.shouldBreakAfterHarvest(-1));
    }

    @Test
    void syncBufferAndNbtHelpersPreserveDurabilityAndValidateItemStackTagType() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        TreeTapHelper.writeSyncDurability(buf, 37);
        assertEquals(37, TreeTapHelper.readSyncDurability(buf));

        NBTTagCompound tag = new NBTTagCompound();
        assertEquals(0, TreeTapHelper.readDurabilityFromNbt(tag));
        assertFalse(TreeTapHelper.hasItemStackTag(tag));

        TreeTapHelper.writeDurabilityToNbt(tag, 42);
        assertEquals(42, tag.getInteger(TreeTapHelper.NBT_DURABILITY));
        assertEquals(42, TreeTapHelper.readDurabilityFromNbt(tag));

        tag.setString(TreeTapHelper.NBT_ITEM_STACK, "corrupt_non_compound");
        assertFalse(TreeTapHelper.hasItemStackTag(tag));
        tag.setTag(TreeTapHelper.NBT_ITEM_STACK, new NBTTagCompound());
        assertTrue(TreeTapHelper.hasItemStackTag(tag));
    }

    @Property(tries = 120)
    void durabilityDamageClampingAndSyncCodecPreserveInvariants(
            @ForAll @IntRange(min = 0, max = 10_000) int maxDamage,
            @ForAll @IntRange(min = 0, max = 10_000) int usedDamage) {
        int remaining = TreeTapHelper.computeInitialDurability(maxDamage, usedDamage);
        int restored = TreeTapHelper.computeRestoredItemDamage(maxDamage, remaining);
        assertTrue(remaining >= 0);
        assertTrue(restored >= 0);
        if (usedDamage <= maxDamage) {
            assertEquals(usedDamage, restored);
        }
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        TreeTapHelper.writeSyncDurability(buf, remaining);
        assertEquals(remaining, TreeTapHelper.readSyncDurability(buf));
    }
}
