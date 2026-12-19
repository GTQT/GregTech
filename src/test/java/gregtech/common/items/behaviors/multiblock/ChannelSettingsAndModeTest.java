package gregtech.common.items.behaviors.multiblock;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChannelSettingsAndModeTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void channelSettings_loadsStoresAndRemovesZeroValues() {
        ItemStack stack = new ItemStack(Items.STICK);
        ChannelSettings settings = ChannelSettings.load(stack);
        assertNull(settings.asRequestChannels());
        assertEquals(0, settings.get("casing"));

        settings.put("casing", 3);
        settings.put("zero", 0);
        settings.store();

        ChannelSettings reloaded = ChannelSettings.load(stack);
        assertEquals(3, reloaded.get("casing"));
        assertFalse(reloaded.values().containsKey("zero"));
        assertEquals(3, reloaded.asRequestChannels().get("casing"));

        reloaded.put("casing", 0);
        reloaded.store();
        assertNull(ChannelSettings.load(stack).asRequestChannels());
    }

    @Test
    void channelSettings_clearDropsValuesButKeepsSupportedRanges() {
        ItemStack stack = new ItemStack(Items.STICK);
        ChannelSettings settings = ChannelSettings.load(stack);
        settings.put("tier", 2);
        Map<String, int[]> ranges = new HashMap<>();
        ranges.put("tier", new int[] { 1, 5 });
        settings.setSupportedRanges(ranges);
        settings.store();

        ChannelSettings loaded = ChannelSettings.load(stack);
        loaded.clear();

        ChannelSettings after = ChannelSettings.load(stack);
        assertTrue(after.values().isEmpty());
        assertArrayEquals(new int[] { 1, 5 }, after.supportedRanges().get("tier"));
    }

    @Test
    void channelSettings_handlesNoHatchAndCompareModeFlags() {
        ItemStack stack = new ItemStack(Items.STICK);
        ChannelSettings settings = ChannelSettings.load(stack);
        assertFalse(settings.isNoHatch());
        assertTrue(settings.isCompareMode());

        settings.setNoHatch(true);
        settings.setCompareMode(false);
        settings.store();

        ChannelSettings reloaded = ChannelSettings.load(stack);
        assertTrue(reloaded.isNoHatch());
        assertFalse(reloaded.isCompareMode());
        reloaded.setNoHatch(false);
        reloaded.store();
        assertFalse(ChannelSettings.load(stack).isNoHatch());
    }

    @Test
    void channelSettings_ignoresMalformedRangesAndEmptyStoreNoOps() {
        ItemStack stack = new ItemStack(Items.STICK);
        ChannelSettings.load(stack).store();
        assertNull(stack.getTagCompound());

        NBTTagCompound ranges = new NBTTagCompound();
        ranges.setIntArray("bad", new int[] { 1, 2, 3 });
        ranges.setIntArray("good", new int[] { 2, 4 });
        NBTTagCompound root = new NBTTagCompound();
        root.setTag(MultiblockToolNbt.CHANNEL_RANGES, ranges);
        stack.setTagCompound(root);

        ChannelSettings loaded = ChannelSettings.load(stack);
        assertEquals(Collections.singleton("good"), loaded.supportedRanges().keySet());
    }

    @Test
    void multiblockToolMode_roundTripsAndFallsBackForUnknownId() {
        ItemStack stack = new ItemStack(Items.STICK, 1, 1005);
        assertEquals(MultiblockToolMode.REMOVE, MultiblockToolMode.get(stack));

        MultiblockToolMode.set(stack, MultiblockToolMode.MOVE);
        assertEquals(MultiblockToolMode.MOVE, MultiblockToolMode.get(stack));
        assertEquals(2, MultiblockToolMode.MOVE.getId());
        assertEquals("gregtech.multiblock_tool.mode.move", MultiblockToolMode.MOVE.getTranslationKey());

        stack.getOrCreateSubCompound(MultiblockToolNbt.ROOT).setInteger(MultiblockToolNbt.MODE, 99);
        assertEquals(MultiblockToolMode.REMOVE, MultiblockToolMode.get(stack));
    }

    @Test
    void multiblockToolMode_handlesMissingRootMissingModeAndCyclesNext() {
        ItemStack noRootKey = new ItemStack(Items.STICK);
        noRootKey.getOrCreateSubCompound("Other").setInteger("k", 1);
        assertEquals(MultiblockToolMode.PROJECT, MultiblockToolMode.get(noRootKey));

        ItemStack emptyToolTag = new ItemStack(Items.STICK);
        emptyToolTag.getOrCreateSubCompound(MultiblockToolNbt.ROOT).setString("note", "x");
        assertEquals(MultiblockToolMode.PROJECT, MultiblockToolMode.get(emptyToolTag));

        ItemStack wrongModeType = new ItemStack(Items.STICK, 1, 1005);
        wrongModeType.getOrCreateSubCompound(MultiblockToolNbt.ROOT).setString(MultiblockToolNbt.MODE, "move");
        assertEquals(MultiblockToolMode.REMOVE, MultiblockToolMode.get(wrongModeType));

        assertEquals(MultiblockToolMode.REMOVE, MultiblockToolMode.PROJECT.next());
        assertEquals(MultiblockToolMode.MOVE, MultiblockToolMode.REMOVE.next());
        assertEquals(MultiblockToolMode.PROJECT, MultiblockToolMode.MOVE.next());
    }
}
