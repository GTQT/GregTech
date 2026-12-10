package gregtech.common.mui.widget.workbench;

import gregtech.api.capability.impl.FilteredItemHandler;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchCustomLargeSlotAndFilterLimitTest {

    private static Capability<IItemHandler> prevCap;
    private static boolean[] prevNea;

    @BeforeAll static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevNea = WorkbenchTestHarness.disableNeaModCheck();
    }

    @AfterAll static void tearDown() {
        WorkbenchTestHarness.restoreNeaModCheck(prevNea);
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test
    void customLargeSlotHandlerAcceptsSameItemMergeAtExactMaxStackSize() {
        AtomicInteger changes = new AtomicInteger();
        ItemStackHandler barrel = new ItemStackHandler(1) {
            @Override public int getSlotLimit(int s) { return 2000; }
            @Override protected int getStackLimit(int s, @NotNull ItemStack st) { return 2000; }
            @Override protected void onContentsChanged(int s) { changes.incrementAndGet(); }
        };
        barrel.setStackInSlot(0, new ItemStack(Items.PAPER, 64));
        changes.set(0);
        EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        WorkbenchContainer c = WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(barrel));
        assertTrue(c.getSlot(0).isItemValid(new ItemStack(Items.PAPER, 10)));
        assertEquals(128, c.getSlot(0).getItemStackLimit(new ItemStack(Items.PAPER, 10)));
        assertEquals(0, changes.get());

        player.inventory.setItemStack(new ItemStack(Items.PAPER, 10));
        c.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(74, barrel.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getItemStack().isEmpty());

        barrel.setStackInSlot(0, new ItemStack(Items.PAPER, 64));
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.PAPER, 10));
        c.slotClick(1, 0, ClickType.QUICK_MOVE, player);
        assertEquals(74, barrel.getStackInSlot(0).getCount());
        assertTrue(player.inventory.getStackInSlot(0).isEmpty());
    }

    @Test
    void customLargeUnstackableStacksAndOutputOnlySlotStillRejectsAt64() {
        ItemStackHandler barrel = new ItemStackHandler(1) {
            @Override public int getSlotLimit(int s) { return 2000; }
            @Override protected int getStackLimit(int s, @NotNull ItemStack st) { return 2000; }
        };
        barrel.setStackInSlot(0, new ItemStack(Items.DIAMOND_SWORD, 1));
        EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        WorkbenchContainer c = WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(barrel));
        assertTrue(c.getSlot(0).isItemValid(new ItemStack(Items.DIAMOND_SWORD, 1)));
        player.inventory.setItemStack(new ItemStack(Items.DIAMOND_SWORD, 1));
        c.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(2, barrel.getStackInSlot(0).getCount());

        ItemStackHandler outputOnly = new ItemStackHandler(1) {
            @Override public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) { return st; }
        };
        outputOnly.setStackInSlot(0, new ItemStack(Items.PAPER, 5));
        InventoryViewSlot outSlot = WorkbenchTestHarness.viewSlot(outputOnly);
        assertFalse(outSlot.isItemValid(new ItemStack(Items.PAPER, 1)));
        outputOnly.setStackInSlot(0, new ItemStack(Items.PAPER, 64));
        assertFalse(outSlot.isItemValid(new ItemStack(Items.PAPER, 1)));
    }

    @Test
    void filteredHandlerRejectsOccupiedSameItemInGetItemStackLimitAndQuickMove() {
        FilteredItemHandler filtered = new FilteredItemHandler(null, 1,
                st -> st.getItem() == Items.DIAMOND);
        filtered.setStackInSlot(0, new ItemStack(Items.PAPER, 4));
        EntityPlayer player = WorkbenchTestHarness.createServerPlayer(null, false);
        WorkbenchContainer c = WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(filtered));

        assertFalse(c.getSlot(0).isItemValid(new ItemStack(Items.PAPER, 1)));
        assertEquals(0, c.getSlot(0).getItemStackLimit(new ItemStack(Items.PAPER, 1)));
        assertEquals(0, c.getSlot(0).getItemStackLimit(new ItemStack(Items.GOLD_INGOT, 1)));
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.PAPER, 4));
        c.slotClick(1, 0, ClickType.QUICK_MOVE, player);
        assertEquals(4, filtered.getStackInSlot(0).getCount());
        assertEquals(4, player.inventory.getStackInSlot(0).getCount());

        filtered.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(0, c.getSlot(0).getItemStackLimit(new ItemStack(Items.PAPER, 1)));
        assertEquals(64, c.getSlot(0).getItemStackLimit(new ItemStack(Items.DIAMOND, 1)));
    }
}
