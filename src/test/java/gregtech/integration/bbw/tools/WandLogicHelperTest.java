package gregtech.integration.bbw.tools;

import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;
import portablejim.bbw.basics.EnumFluidLock;
import portablejim.bbw.basics.EnumLock;
import portablejim.bbw.basics.Point3d;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WandLogicHelperTest {

    @Test
    void blockPlaceLimitAndMaxBlocksRespectUnbreakableAndClamps() {
        assertEquals(512, WandLogicHelper.calcBlockPlaceLimit(true, 10));
        assertEquals(64, WandLogicHelper.calcBlockPlaceLimit(false, 0));
        assertEquals(64, WandLogicHelper.calcBlockPlaceLimit(false, -10));
        assertEquals(1, WandLogicHelper.calcBlockPlaceLimit(false, 1));
        assertEquals(17, WandLogicHelper.calcBlockPlaceLimit(false, 256));

        assertEquals(512, WandLogicHelper.calcMaxBlocks(true, 3, 512));
        assertEquals(0, WandLogicHelper.calcMaxBlocks(true, 10, -5));
        assertEquals(5, WandLogicHelper.calcMaxBlocks(false, 5, 20));
        assertEquals(12, WandLogicHelper.calcMaxBlocks(false, 50, 12));
        assertEquals(0, WandLogicHelper.calcMaxBlocks(false, -3, 12));
    }

    @Test
    void toolDamageBreaksOnLastUseAndHandlesNonPositiveInputs() {
        assertEquals(0, WandLogicHelper.calcToolDamage(10, 0));
        assertEquals(0, WandLogicHelper.calcToolDamage(10, -2));
        assertEquals(4, WandLogicHelper.calcToolDamage(10, 4));
        assertEquals(11, WandLogicHelper.calcToolDamage(10, 10));
        assertEquals(6, WandLogicHelper.calcToolDamage(5, 8));
        assertEquals(1, WandLogicHelper.calcToolDamage(-5, 2));
    }

    @Test
    void encodePlacedBlocksAndBuildUndoTagPersistCoordinatesAndDefaults() {
        int[] encoded = WandLogicHelper.encodePlacedBlocks(
                Arrays.asList(new Point3d(1, 2, 3), new Point3d(-4, 5, -6)));
        assertArrayEquals(new int[] { 1, 2, 3, -4, 5, -6 }, encoded);
        assertArrayEquals(new int[0], WandLogicHelper.encodePlacedBlocks(Collections.emptyList()));

        NBTTagCompound fresh = WandLogicHelper.buildUndoTag(
                null, encoded, "minecraft:stone", "minecraft:stone", 2, 1);
        assertEquals((short) EnumLock.HORIZONTAL.mask, fresh.getShort("mask"));
        assertEquals((short) EnumFluidLock.STOPAT.mask, fresh.getShort("fluidmask"));
        assertArrayEquals(encoded, fresh.getIntArray("lastPlaced"));
        assertEquals("minecraft:stone", fresh.getString("lastBlock"));
        assertEquals("minecraft:stone", fresh.getString("lastItemBlock"));
        assertEquals(2, fresh.getInteger("lastBlockMeta"));
        assertEquals(1, fresh.getInteger("lastPerBlock"));
    }

    @Test
    void buildUndoTagPreservesExistingMasks() {
        NBTTagCompound existingRoot = new NBTTagCompound();
        NBTTagCompound existingBbw = new NBTTagCompound();
        existingBbw.setShort("mask", (short) EnumLock.VERTICAL.mask);
        existingBbw.setShort("fluidmask", (short) EnumFluidLock.IGNORE.mask);
        existingRoot.setTag("bbw", existingBbw);

        NBTTagCompound updated = WandLogicHelper.buildUndoTag(
                existingRoot, new int[] { 7, 8, 9 }, "minecraft:dirt", "minecraft:dirt", 0, 2);
        assertEquals((short) EnumLock.VERTICAL.mask, updated.getShort("mask"));
        assertEquals((short) EnumFluidLock.IGNORE.mask, updated.getShort("fluidmask"));
        assertArrayEquals(new int[] { 7, 8, 9 }, updated.getIntArray("lastPlaced"));
    }

    @Test
    void tooltipKeysCoverAllEnumLockAndFluidLockValuesAndNull() {
        assertNull(WandLogicHelper.getModeTooltipKey(null));
        assertEquals("bbw.hover.mode.northsouth", WandLogicHelper.getModeTooltipKey(EnumLock.NORTHSOUTH));
        assertEquals("bbw.hover.mode.vertical", WandLogicHelper.getModeTooltipKey(EnumLock.VERTICAL));
        assertEquals("bbw.hover.mode.verticaleastwest", WandLogicHelper.getModeTooltipKey(EnumLock.VERTICALEASTWEST));
        assertEquals("bbw.hover.mode.eastwest", WandLogicHelper.getModeTooltipKey(EnumLock.EASTWEST));
        assertEquals("bbw.hover.mode.horizontal", WandLogicHelper.getModeTooltipKey(EnumLock.HORIZONTAL));
        assertEquals("bbw.hover.mode.verticalnorthsouth",
                WandLogicHelper.getModeTooltipKey(EnumLock.VERTICALNORTHSOUTH));
        assertEquals("bbw.hover.mode.nolock", WandLogicHelper.getModeTooltipKey(EnumLock.NOLOCK));

        assertNull(WandLogicHelper.getFluidModeTooltipKey(null));
        assertEquals("bbw.hover.fluidmode.stopat", WandLogicHelper.getFluidModeTooltipKey(EnumFluidLock.STOPAT));
        assertEquals("bbw.hover.fluidmode.ignore", WandLogicHelper.getFluidModeTooltipKey(EnumFluidLock.IGNORE));
    }

    @Property
    void maxBlocksIsAlwaysNonNegativeAndNeverExceedsLimit(@ForAll boolean unbreakable,
                                                          @ForAll @IntRange(min = -50, max = 2000) int remaining,
                                                          @ForAll @IntRange(min = 0, max = 1000) int limit) {
        int result = WandLogicHelper.calcMaxBlocks(unbreakable, remaining, limit);
        assertTrue(result >= 0 && result <= limit);
    }
}
