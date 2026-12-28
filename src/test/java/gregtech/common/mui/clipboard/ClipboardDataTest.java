package gregtech.common.mui.clipboard;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClipboardDataTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void freshDocumentHasIndependentPagesAndLegacyFieldTypes() {
        ItemStack stack = new ItemStack(Items.PAPER);
        assertTrue(ClipboardData.initialize(stack));
        assertFalse(ClipboardData.initialize(stack));
        NBTTagCompound root = stack.getTagCompound();
        assertTrue(root.hasKey("PageIndex", Constants.NBT.TAG_SHORT));
        assertTrue(root.hasKey("TotalPages", Constants.NBT.TAG_SHORT));
        assertEquals(27, root.getKeySet().size());
        for (int i = 0; i < 25; i++) {
            NBTTagCompound page = root.getCompoundTag("Page" + i);
            assertTrue(page.hasKey("ButStat", Constants.NBT.TAG_SHORT));
            assertTrue(page.hasKey("Title", Constants.NBT.TAG_STRING));
            for (int row = 0; row < 8; row++) assertTrue(page.hasKey("Task" + row, Constants.NBT.TAG_STRING));
        }
        assertTrue(ClipboardData.setTitle(stack, 0, "first"));
        assertEquals("", root.getCompoundTag("Page24").getString("Title"));
    }

    @Test
    void sparseDocumentUsesIntegerPageIndexAndPreservesUnrelatedData() {
        ItemStack stack = new ItemStack(Items.PAPER);
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("PageIndex", 65537);
        root.setShort("TotalPages", (short) 7);
        root.setString("other", "preserved");
        stack.setTagCompound(root);
        assertFalse(ClipboardData.initialize(stack));
        assertEquals(24, ClipboardData.page(stack).index());
        assertFalse(root.hasKey("Page24"));
        assertTrue(ClipboardData.setTask(stack, 24, 7, "last"));
        assertEquals("last", root.getCompoundTag("Page24").getString("Task7"));
        assertFalse(root.hasKey("Page0"));
        assertFalse(root.hasKey("Page1"));
        assertEquals(7, root.getShort("TotalPages"));
        assertEquals("preserved", root.getString("other"));
    }

    @Test
    void invalidEditsAndDuplicateCommitsLeaveTheDocumentAlone() {
        ItemStack stack = new ItemStack(Items.PAPER);
        String title = "abcdefghijklmnopqrstuvwxy";
        String task = "abcdefghijklmnopqrstuvw";
        assertFalse(ClipboardData.setTitle(stack, 0, title + "z"));
        assertFalse(ClipboardData.setTask(stack, 0, 0, task + "x"));
        assertFalse(ClipboardData.setTask(stack, 0, 8, task));
        assertFalse(ClipboardData.setButton(stack, 0, -1, 3));
        assertFalse(ClipboardData.setButton(stack, 0, 0, 4));
        assertFalse(stack.hasTagCompound());
        assertTrue(ClipboardData.setTitle(stack, 0, title));
        assertTrue(ClipboardData.setTask(stack, 0, 0, task));
        assertFalse(ClipboardData.setTitle(stack, 0, title));
        assertFalse(ClipboardData.setTask(stack, 0, 0, task));
        assertEquals(title, ClipboardData.page(stack).title());
        assertEquals(task, ClipboardData.page(stack).task(0));
    }

    @Test
    void pageTurnsRejectDelayedEditsAndClampAtBothEnds() {
        ItemStack stack = new ItemStack(Items.PAPER);
        assertTrue(ClipboardData.setTask(stack, 0, 3, "before turn"));
        assertTrue(ClipboardData.changePage(stack, 0, 10));
        assertFalse(ClipboardData.setTask(stack, 0, 3, "late"));
        assertFalse(ClipboardData.setTitle(stack, 0, "late"));
        assertFalse(ClipboardData.setButton(stack, 0, 3, 1));
        assertFalse(ClipboardData.changePage(stack, 0, 1));
        assertFalse(ClipboardData.changePage(stack, 10, 2));
        assertEquals("", ClipboardData.page(stack).task(3));
        assertTrue(ClipboardData.changePage(stack, 10, -10));
        assertFalse(ClipboardData.changePage(stack, 0, -1));
        assertEquals("before turn", ClipboardData.page(stack).task(3));
        assertTrue(ClipboardData.changePage(stack, 0, 10));
        assertTrue(ClipboardData.changePage(stack, 10, 10));
        assertTrue(ClipboardData.changePage(stack, 20, 10));
        assertEquals(24, stack.getTagCompound().getInteger("PageIndex"));
        assertFalse(ClipboardData.changePage(stack, 24, 1));
    }

    @Test
    void packedButtonsAndTextRemainStableInAnOldSnapshot() {
        ItemStack stack = new ItemStack(Items.PAPER);
        for (int row = 0; row < 8; row++) {
            ClipboardData.setButton(stack, 0, row, row % 4);
        }
        ClipboardData.Page before = ClipboardData.page(stack);
        assertEquals((short) 0xE4E4, before.buttons());
        assertEquals(before, ClipboardData.page(stack));
        assertTrue(ClipboardData.setButton(stack, 0, 7, 0));
        assertTrue(ClipboardData.setTask(stack, 0, 0, "changed"));
        assertEquals(3, before.button(7));
        assertEquals("", before.task(0));
        assertEquals(0, ClipboardData.page(stack).button(7));
        assertEquals(2, ClipboardData.page(stack).button(6));
    }

    @Test
    void placedStorageUsesTheZeroSentinelAndCopiesBothWays() {
        ItemStack stack = new ItemStack(Items.PAPER);
        NBTTagCompound tile = new NBTTagCompound();
        ClipboardData.writeClipboardNBT(tile, stack);
        assertTrue(tile.hasKey("clipboardNBT", Constants.NBT.TAG_INT));
        assertEquals(0, tile.getInteger("clipboardNBT"));
        assertNull(ClipboardData.readClipboardNBT(tile));
        ClipboardData.setTitle(stack, 0, "saved");
        ClipboardData.writeClipboardNBT(tile, stack);
        assertTrue(tile.hasKey("clipboardNBT", Constants.NBT.TAG_COMPOUND));
        NBTTagCompound restored = ClipboardData.readClipboardNBT(tile);
        assertEquals(stack.getTagCompound(), restored);
        assertNotSame(restored, tile.getTag("clipboardNBT"));
        ClipboardData.setTitle(stack, 0, "changed");
        assertEquals("saved", tile.getCompoundTag("clipboardNBT").getCompoundTag("Page0").getString("Title"));
    }
}
