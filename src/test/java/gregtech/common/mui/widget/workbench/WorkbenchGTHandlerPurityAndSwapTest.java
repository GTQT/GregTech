package gregtech.common.mui.widget.workbench;

import gregtech.api.GregTechAPI;
import gregtech.api.capability.impl.FilteredItemHandler;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.LargeSlotItemStackHandler;
import gregtech.api.items.itemhandlers.LockableItemStackHandler;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.util.LargeStackSizeItemStackHandler;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkbenchGTHandlerPurityAndSwapTest {

    private static Capability<IItemHandler> prevCap;
    private static MTEManager prevMteManager;

    @BeforeAll static void bootstrap() {
        prevCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevMteManager = GregTechAPI.mteManager;
        if (GregTechAPI.mteManager == null) GregTechAPI.mteManager = MTEManager.getInstance();
    }

    @AfterAll static void tearDown() {
        GregTechAPI.mteManager = prevMteManager;
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevCap);
    }

    @Test
    void largeSlotFullStackHasZeroQueryMutationsAndAllowsPickupSwap() {
        TrackingMte tracker = new TrackingMte();
        LargeSlotItemStackHandler huge = new LargeSlotItemStackHandler(tracker, 1, tracker, false);
        huge.setStackInSlot(0, new ItemStack(Items.PAPER, 64));
        tracker.reset();
        EntityPlayer player = WorkbenchTestHarness.createPlayer(false);
        WorkbenchContainer c = WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(huge));
        assertTrue(ItemHandlerList.hasReadOnlyItemValidity(huge, 0));
        assertEquals(1, ItemHandlerList.checkEmptiedSlotValidity(huge, 0, new ItemStack(Items.APPLE)));

        cancelDragHover(c, player, new ItemStack(Items.PAPER, 9));
        assertTrue(c.getSlot(0).isItemValid(new ItemStack(Items.APPLE)));
        assertEquals(64, c.getSlot(0).getItemStackLimit(new ItemStack(Items.APPLE)));
        assertEquals(0, tracker.dirtyCount);
        assertTrue(tracker.getNotifiedItemInputList().isEmpty());

        player.inventory.setItemStack(new ItemStack(Items.APPLE, 3));
        c.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(Items.APPLE, huge.getStackInSlot(0).getItem());
        assertEquals(3, huge.getStackInSlot(0).getCount());
        assertEquals(64, player.inventory.getItemStack().getCount());
    }

    @Test
    void lockableHandlerEnforcesLockZeroDirtyAndAllowsUnlockedSwap() {
        TrackingMte tracker = new TrackingMte();
        LockableItemStackHandler lockable = new LockableItemStackHandler(tracker, false);
        lockable.setStackInSlot(0, new ItemStack(Items.PAPER, 64));
        lockable.setLock(true);
        tracker.reset();
        EntityPlayer player = WorkbenchTestHarness.createPlayer(false);
        WorkbenchContainer c = WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(lockable));

        assertFalse(c.getSlot(0).isItemValid(new ItemStack(Items.APPLE)));
        assertEquals(0, c.getSlot(0).getItemStackLimit(new ItemStack(Items.APPLE)));
        assertEquals(0, ItemHandlerList.checkEmptiedSlotValidity(lockable, 0, new ItemStack(Items.APPLE)));
        cancelDragHover(c, player, new ItemStack(Items.PAPER, 9));
        player.inventory.setItemStack(new ItemStack(Items.APPLE, 2));
        c.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(0, tracker.dirtyCount);
        assertEquals(Items.PAPER, lockable.getStackInSlot(0).getItem());
        lockable.setLock(false);
        assertEquals(64, c.getSlot(0).getItemStackLimit(new ItemStack(Items.APPLE)));
        assertEquals(0, tracker.dirtyCount);
        c.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(Items.APPLE, lockable.getStackInSlot(0).getItem());
        assertEquals(64, player.inventory.getItemStack().getCount());
    }

    @Test
    void filteredAndLargeStackHandlersPreservePurityAndEnforceFilters() {
        TrackingMte tracker = new TrackingMte();
        FilteredItemHandler filtered = new FilteredItemHandler(tracker, 1,
                st -> st.getItem() == Items.PAPER || st.getItem() == Items.BOOK);
        filtered.setStackInSlot(0, new ItemStack(Items.PAPER, 64));
        tracker.reset();
        EntityPlayer player = WorkbenchTestHarness.createPlayer(false);
        WorkbenchContainer c = WorkbenchTestHarness.createContainer(player, WorkbenchTestHarness.viewSlot(filtered));
        assertFalse(c.getSlot(0).isItemValid(new ItemStack(Items.APPLE)));
        assertEquals(0, c.getSlot(0).getItemStackLimit(new ItemStack(Items.APPLE)));
        assertEquals(0, ItemHandlerList.checkEmptiedSlotValidity(filtered, 0, new ItemStack(Items.APPLE)));
        cancelDragHover(c, player, new ItemStack(Items.PAPER, 9));
        assertEquals(0, tracker.dirtyCount);
        player.inventory.setItemStack(new ItemStack(Items.BOOK, 2));
        c.slotClick(0, 0, ClickType.PICKUP, player);
        assertEquals(Items.BOOK, filtered.getStackInSlot(0).getItem());
        assertEquals(64, player.inventory.getItemStack().getCount());
        LargeStackSizeItemStackHandler largeStack = new LargeStackSizeItemStackHandler(1);
        largeStack.setStackInSlot(0, new ItemStack(Items.PAPER, 64));
        assertTrue(ItemHandlerList.hasReadOnlyItemValidity(largeStack, 0));
        assertEquals(64, WorkbenchTestHarness.viewSlot(largeStack).getItemStackLimit(new ItemStack(Items.APPLE)));
    }

    @Test
    void unknownCustomSubclassEmitsZeroQueryMutationsAndEnforcesEmptyInsert() {
        AtomicInteger changes = new AtomicInteger();
        ItemStackHandler noGold = new ItemStackHandler(1) {
            @Override public @NotNull ItemStack insertItem(int s, @NotNull ItemStack st, boolean sim) {
                return st.getItem() == Items.GOLD_INGOT ? st : super.insertItem(s, st, sim);
            }
            @Override protected void onContentsChanged(int slot) { changes.incrementAndGet(); }
        };
        noGold.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 64));
        changes.set(0);
        EntityPlayer p = WorkbenchTestHarness.createPlayer(false);
        WorkbenchContainer c = WorkbenchTestHarness.createContainer(p, WorkbenchTestHarness.viewSlot(noGold));
        cancelDragHover(c, p, new ItemStack(Items.IRON_INGOT, 9));
        assertFalse(c.getSlot(0).isItemValid(new ItemStack(Items.DIAMOND)));
        assertEquals(0, c.getSlot(0).getItemStackLimit(new ItemStack(Items.DIAMOND)));
        assertEquals(0, changes.get());
        p.inventory.setItemStack(new ItemStack(Items.GOLD_INGOT, 2));
        c.slotClick(0, 0, ClickType.PICKUP, p);
        assertEquals(Items.IRON_INGOT, noGold.getStackInSlot(0).getItem());
        p.inventory.setItemStack(new ItemStack(Items.DIAMOND, 2));
        c.slotClick(0, 0, ClickType.PICKUP, p);
        assertEquals(Items.DIAMOND, noGold.getStackInSlot(0).getItem());
        assertEquals(2, noGold.getStackInSlot(0).getCount());
        assertEquals(Items.IRON_INGOT, p.inventory.getItemStack().getItem());
        p.inventory.setItemStack(ItemStack.EMPTY);
        c.slotClick(0, 0, ClickType.PICKUP, p);
        p.inventory.setItemStack(new ItemStack(Items.GOLD_INGOT, 2));
        c.slotClick(0, 0, ClickType.PICKUP, p);
        assertTrue(noGold.getStackInSlot(0).isEmpty());
        p.inventory.setItemStack(new ItemStack(Items.DIAMOND, 2));
        c.slotClick(0, 0, ClickType.PICKUP, p);
        assertEquals(2, noGold.getStackInSlot(0).getCount());
    }

    @Test
    void lockedHandlerBlocksCrossItemShiftTransferWithoutBypass() {
        LockableItemStackHandler lockable = new LockableItemStackHandler(null, false);
        lockable.setStackInSlot(0, new ItemStack(Items.PAPER, 1));
        lockable.setLock(true);
        lockable.setStackInSlot(0, ItemStack.EMPTY);

        assertFalse(lockable.isItemValid(0, new ItemStack(Items.APPLE)));
        assertTrue(lockable.isItemValid(0, new ItemStack(Items.PAPER)));
        assertFalse(CraftingRecipeLogic.transferToShiftSlots(
                ShiftTransferSlot.fromHandler(lockable), new ItemStack(Items.APPLE, 4)));
        assertTrue(lockable.getStackInSlot(0).isEmpty());
        assertTrue(CraftingRecipeLogic.transferToShiftSlots(
                ShiftTransferSlot.fromHandler(lockable), new ItemStack(Items.PAPER, 4)));
        assertEquals(4, lockable.getStackInSlot(0).getCount());
    }

    private static void cancelDragHover(WorkbenchContainer c, EntityPlayer player, ItemStack cursor) {
        player.inventory.setItemStack(cursor);
        c.slotClick(-999, 0, ClickType.QUICK_CRAFT, player);
        c.slotClick(0, 1, ClickType.QUICK_CRAFT, player);
        c.slotClick(-999, 0, ClickType.PICKUP, player);
    }

    private static final class TrackingMte extends MetaTileEntity {
        int dirtyCount;
        TrackingMte() { super(new ResourceLocation("gregtech", "test_tracker")); }
        @Override public MetaTileEntity createMetaTileEntity(IGregTechTileEntity te) { return this; }
        @Override public ModularPanel buildUI(PosGuiData d, PanelSyncManager m, UISettings s) { return null; }
        @Override public void markDirty() { dirtyCount++; }
        @Override public boolean isValid() { return true; }
        void reset() { dirtyCount = 0; notifiedItemInputList.clear(); notifiedItemOutputList.clear(); }
    }
}
