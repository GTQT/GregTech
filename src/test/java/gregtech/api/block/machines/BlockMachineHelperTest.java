package gregtech.api.block.machines;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.items.toolitem.ToolClasses;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockMachineHelperTest {

    @Test
    void harvestDefaultsMetadataAndRecolorRulesMatchBlockMachineContract() {
        assertEquals(ToolClasses.WRENCH, BlockMachineHelper.resolveHarvestTool(null));
        assertEquals(ToolClasses.PICKAXE, BlockMachineHelper.resolveHarvestTool(ToolClasses.PICKAXE));
        assertEquals(1, BlockMachineHelper.resolveHarvestLevel(null));
        assertEquals(3, BlockMachineHelper.resolveHarvestLevel(3));

        assertTrue(BlockMachineHelper.isOpaqueMeta(0));
        assertFalse(BlockMachineHelper.isOpaqueMeta(1));
        assertTrue(BlockMachineHelper.isOpaqueMeta(2));
        assertFalse(BlockMachineHelper.isOpaqueMeta(-1));
        assertTrue(BlockMachineHelper.isOpaqueMeta(-2));
        assertEquals(0, BlockMachineHelper.metaFromOpaque(true));
        assertEquals(1, BlockMachineHelper.metaFromOpaque(false));

        assertFalse(BlockMachineHelper.shouldRecolor(0xFFFFFF, 0xFFFFFF));
        assertTrue(BlockMachineHelper.shouldRecolor(0xFFFFFF, 0x00FF00));
    }

    @Test
    void collectValidRotationsFiltersInEnumFacingOrderAndHandlesNoFrontFacing() {
        assertNull(BlockMachineHelper.collectValidRotations(false, facing -> true));
        assertArrayEquals(EnumFacing.VALUES,
                BlockMachineHelper.collectValidRotations(true, facing -> true));
        assertArrayEquals(new EnumFacing[0],
                BlockMachineHelper.collectValidRotations(true, facing -> false));
        assertArrayEquals(new EnumFacing[] { EnumFacing.NORTH, EnumFacing.SOUTH },
                BlockMachineHelper.collectValidRotations(true,
                        facing -> facing == EnumFacing.NORTH || facing == EnumFacing.SOUTH));
    }

    @Test
    void blockEntityTagExtractionReturnsNullWhenMissingOrEmpty() {
        assertNull(BlockMachineHelper.extractBlockEntityCustomName(null));
        assertNull(BlockMachineHelper.extractSanitizedMteTag(null, k -> true));

        NBTTagCompound emptyTag = new NBTTagCompound();
        assertNull(BlockMachineHelper.extractBlockEntityCustomName(emptyTag));
        assertNull(BlockMachineHelper.extractSanitizedMteTag(emptyTag, k -> true));
        assertSame(emptyTag, BlockMachineHelper.selectInitTag(null, emptyTag));

        NBTTagCompound noBeTag = new NBTTagCompound();
        noBeTag.setInteger("other", 1);
        assertNull(BlockMachineHelper.extractBlockEntityCustomName(noBeTag));
        assertNull(BlockMachineHelper.extractSanitizedMteTag(noBeTag, k -> true));
    }

    @Test
    void blockEntityTagExtractionReadsCustomNameStripsTraitsAndSelectsInitTag() {
        NBTTagCompound mteTag = new NBTTagCompound();
        mteTag.setInteger("EnergyContainer", 100);
        mteTag.setInteger("FrontFacing", 2);
        NBTTagCompound blockTag = new NBTTagCompound();
        blockTag.setString(GregtechDataCodes.CUSTOM_NAME, "");
        blockTag.setTag(GregtechDataCodes.TAG_KEY_MTE, mteTag);
        NBTTagCompound stackTag = new NBTTagCompound();
        stackTag.setTag(GregtechDataCodes.BLOCK_ENTITY_TAG, blockTag);

        assertNull(BlockMachineHelper.extractBlockEntityCustomName(stackTag));
        blockTag.setString(GregtechDataCodes.CUSTOM_NAME, "Boiler #1");
        assertEquals("Boiler #1", BlockMachineHelper.extractBlockEntityCustomName(stackTag));

        NBTTagCompound sanitized = BlockMachineHelper.extractSanitizedMteTag(
                stackTag, "EnergyContainer"::equals);
        assertSame(mteTag, sanitized);
        assertFalse(sanitized.hasKey("EnergyContainer"));
        assertEquals(2, sanitized.getInteger("FrontFacing"));
        assertNull(BlockMachineHelper.selectInitTag(sanitized, stackTag));
    }

    @Test
    void extendedUpwardsFacingCachedTileMatchingAndItemTagRulesWork() {
        assertEquals(EnumFacing.EAST,
                BlockMachineHelper.resolveExtendedUpwardsFacing(EnumFacing.UP, EnumFacing.EAST));
        assertEquals(EnumFacing.WEST,
                BlockMachineHelper.resolveExtendedUpwardsFacing(EnumFacing.DOWN, EnumFacing.EAST));
        assertNull(BlockMachineHelper.resolveExtendedUpwardsFacing(EnumFacing.NORTH, EnumFacing.EAST));
        assertNull(BlockMachineHelper.resolveExtendedUpwardsFacing(EnumFacing.SOUTH, EnumFacing.EAST));

        BlockPos pos = new BlockPos(4, 64, 8);
        Object worldA = new Object();
        Object worldB = new Object();
        assertTrue(BlockMachineHelper.matchesCachedTileEntity(pos, new BlockPos(4, 64, 8), true, worldA, worldA));
        assertFalse(BlockMachineHelper.matchesCachedTileEntity(pos, new BlockPos(4, 64, 8), true, worldA, worldB));
        assertTrue(BlockMachineHelper.matchesCachedTileEntity(pos, new BlockPos(4, 64, 8), false, worldA, worldB));
        assertFalse(BlockMachineHelper.matchesCachedTileEntity(pos, new BlockPos(5, 64, 8), false, worldA, worldA));
        assertFalse(BlockMachineHelper.matchesCachedTileEntity(pos, null, false, worldA, worldA));

        assertFalse(BlockMachineHelper.shouldAttachItemTag(null));
        assertFalse(BlockMachineHelper.shouldAttachItemTag(new NBTTagCompound()));
        NBTTagCompound nonEmpty = new NBTTagCompound();
        nonEmpty.setBoolean("flag", true);
        assertTrue(BlockMachineHelper.shouldAttachItemTag(nonEmpty));
    }

    @Test
    void toolClickActionRedstoneInversionAndWitherProofCoverAllCases() {
        assertEquals(BlockMachineHelper.TOOL_CLICK_HANDLED_NO_DAMAGE,
                BlockMachineHelper.resolveToolClickAction(EnumActionResult.FAIL, false));
        assertEquals(BlockMachineHelper.TOOL_CLICK_HANDLED_NO_DAMAGE,
                BlockMachineHelper.resolveToolClickAction(EnumActionResult.FAIL, true));
        assertEquals(BlockMachineHelper.TOOL_CLICK_HANDLED_DAMAGE,
                BlockMachineHelper.resolveToolClickAction(EnumActionResult.SUCCESS, false));
        assertEquals(BlockMachineHelper.TOOL_CLICK_HANDLED_NO_DAMAGE,
                BlockMachineHelper.resolveToolClickAction(EnumActionResult.SUCCESS, true));
        assertEquals(BlockMachineHelper.TOOL_CLICK_FALLTHROUGH,
                BlockMachineHelper.resolveToolClickAction(EnumActionResult.PASS, false));
        assertEquals(BlockMachineHelper.TOOL_CLICK_FALLTHROUGH,
                BlockMachineHelper.resolveToolClickAction(null, false));

        assertNull(BlockMachineHelper.invertRedstoneSide(null));
        assertEquals(EnumFacing.DOWN, BlockMachineHelper.invertRedstoneSide(EnumFacing.UP));
        assertEquals(EnumFacing.NORTH, BlockMachineHelper.invertRedstoneSide(EnumFacing.SOUTH));

        assertFalse(BlockMachineHelper.canEntityDestroyMachine(true, true));
        assertTrue(BlockMachineHelper.canEntityDestroyMachine(true, false));
        assertTrue(BlockMachineHelper.canEntityDestroyMachine(false, true));
        assertTrue(BlockMachineHelper.canEntityDestroyMachine(false, false));
    }
}
