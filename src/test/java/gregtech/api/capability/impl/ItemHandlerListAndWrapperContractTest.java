package gregtech.api.capability.impl;

import gregtech.api.capability.DualHandler;
import gregtech.api.items.itemhandlers.FilteredExportItemHandler;
import gregtech.api.util.ItemContainerSwitchShim;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.ManualImportExportMode;
import gregtech.common.covers.filter.ItemFilterContainer;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic.ShiftTransferSlot;
import gregtech.common.mui.widget.workbench.InventoryViewHandler;
import gregtech.testutil.ItemHandlerTestSupport;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemHandlerListAndWrapperContractTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll static void bootstrap() { previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability(); }
    @AfterAll static void tearDown() { ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap); }

    @Test
    void setStackInSlotThrowsOnNonModifiableChildWithoutMutatingBacking() {
        ItemStackHandler modifiable = new ItemStackHandler(1);
        ItemStackHandler backing = new ItemStackHandler(1);
        backing.setStackInSlot(0, new ItemStack(Items.DIAMOND, 10));
        AtomicInteger mutations = new AtomicInteger();
        ItemHandlerDelegate nonModifiable = new ItemHandlerDelegate(backing) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (!simulate) mutations.incrementAndGet();
                return super.insertItem(slot, stack, simulate);
            }
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (!simulate) mutations.incrementAndGet();
                return super.extractItem(slot, amount, simulate);
            }
        };

        ItemHandlerList list = new ItemHandlerList(modifiable, nonModifiable);
        list.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 3));
        assertEquals(3, modifiable.getStackInSlot(0).getCount());
        assertThrows(UnsupportedOperationException.class,
                () -> list.setStackInSlot(1, new ItemStack(Items.DIAMOND, 20)));
        assertEquals(0, mutations.get());
        assertEquals(10, backing.getStackInSlot(0).getCount());
    }

    @Test
    void isSlotModifiableDelegatesThroughISlotModifiableHandlerWrappers() {
        ItemHandlerList inner = new ItemHandlerList(
                new ItemStackHandler(1), new ItemHandlerDelegate(new ItemStackHandler(1)));
        DualHandler dual = new DualHandler(inner, new FluidTankList(false), false);
        FilteredExportItemHandler filtered = new FilteredExportItemHandler(inner, null);
        ItemContainerSwitchShim shim = new ItemContainerSwitchShim(inner);
        InventoryViewHandler view = new InventoryViewHandler(() -> inner, 2, 2);
        ItemHandlerList outer = new ItemHandlerList(
                dual, new ItemHandlerProxy(new ItemStackHandler(1), new ItemStackHandler(1)),
                filtered, shim, view, ItemHandlerTestSupport.wrapGuardedModifiable(inner, false));

        assertTrue(ItemHandlerList.isSlotModifiable(outer, 0));
        assertFalse(ItemHandlerList.isSlotModifiable(outer, 1));
        assertFalse(ItemHandlerList.isSlotModifiable(outer, 2));
        assertFalse(ItemHandlerList.isSlotModifiable(outer, 3));
        assertTrue(ItemHandlerList.isSlotModifiable(outer, 4));
        assertFalse(ItemHandlerList.isSlotModifiable(outer, 5));
        assertTrue(ItemHandlerList.isSlotModifiable(outer, 6));
        assertFalse(ItemHandlerList.isSlotModifiable(outer, 7));
        assertTrue(ItemHandlerList.isSlotModifiable(outer, 8));
        assertFalse(ItemHandlerList.isSlotModifiable(outer, 9));
        assertFalse(ItemHandlerList.isSlotModifiable(outer, 10));
        assertFalse(ItemHandlerList.isSlotModifiable(outer, -1));
        assertFalse(ItemHandlerList.isSlotModifiable(null, 0));
    }

    @Test
    void dynamicShrinkAndGrowRespectSnapshotCountsAndLiveBounds() {
        ResizableHandler dynamic = new ResizableHandler(3);
        dynamic.setStackInSlot(0, new ItemStack(Items.COAL, 5));
        dynamic.setStackInSlot(2, new ItemStack(Items.IRON_INGOT, 7));
        ItemStackHandler trailing = new ItemStackHandler(1);
        trailing.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 2));

        ItemHandlerList list = new ItemHandlerList(dynamic, trailing);
        assertEquals(3, list.getSlotCount(dynamic));
        assertEquals(1, list.getSlotCount(trailing));
        assertEquals(0, list.getSlotCount(new ItemStackHandler(1)));

        dynamic.liveSlots = 1;
        assertEquals(5, list.getStackInSlot(0).getCount());
        assertTrue(list.getStackInSlot(2).isEmpty());
        assertEquals(0, list.getSlotLimit(2));
        assertFalse(list.isItemValid(2, new ItemStack(Items.COAL)));
        assertFalse(list.isSlotModifiable(2));
        assertEquals(3, list.insertItem(2, new ItemStack(Items.COAL, 3), false).getCount());
        assertTrue(list.extractItem(2, 1, false).isEmpty());
        list.setStackInSlot(2, new ItemStack(Items.COAL, 1));
        assertEquals(2, list.getStackInSlot(3).getCount());

        dynamic.liveSlots = 5;
        assertEquals(4, list.getSlots());
        assertEquals(3, list.getSlotCount(dynamic));
        assertEquals(2, list.getStackInSlot(3).getCount());
    }

    @Test
    void delegatesIsItemValidAcrossDelegateProxyAndList() {
        ItemStackHandler onlyIron = new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return stack.getItem() == Items.IRON_INGOT;
            }
        };
        ItemHandlerProxy proxy = new ItemHandlerProxy(onlyIron, new ItemStackHandler(1));
        ItemHandlerList list = new ItemHandlerList(new ItemHandlerDelegate(proxy));
        assertTrue(list.isItemValid(0, new ItemStack(Items.IRON_INGOT)));
        assertFalse(list.isItemValid(0, new ItemStack(Items.GOLD_INGOT)));
        assertFalse(list.isItemValid(1, new ItemStack(Items.IRON_INGOT)));
    }

    @Test
    void delegatesIsItemValidAcrossItemFilterAndConveyorCovers() {
        IItemHandler filterInsert = ItemHandlerTestSupport.wrapWithFilterCover(
                new ItemStackHandler(1), ItemFilterMode.FILTER_INSERT, Items.DIAMOND);
        assertTrue(filterInsert.isItemValid(0, new ItemStack(Items.DIAMOND)));
        assertFalse(filterInsert.isItemValid(0, new ItemStack(Items.COAL)));

        IItemHandler filterExtract = ItemHandlerTestSupport.wrapWithFilterCover(
                new ItemStackHandler(1), ItemFilterMode.FILTER_EXTRACT, Items.DIAMOND);
        assertFalse(filterExtract.isItemValid(0, new ItemStack(Items.DIAMOND)));

        IItemHandler exportDisabled = ItemHandlerTestSupport.wrapWithConveyorCover(
                new ItemStackHandler(1), CoverConveyor.ConveyorMode.EXPORT,
                ManualImportExportMode.DISABLED, Items.DIAMOND);
        assertFalse(exportDisabled.isItemValid(0, new ItemStack(Items.DIAMOND)));

        IItemHandler importFiltered = ItemHandlerTestSupport.wrapWithConveyorCover(
                new ItemStackHandler(1), CoverConveyor.ConveyorMode.IMPORT,
                ManualImportExportMode.FILTERED, Items.DIAMOND);
        assertTrue(importFiltered.isItemValid(0, new ItemStack(Items.DIAMOND)));
        assertFalse(importFiltered.isItemValid(0, new ItemStack(Items.COAL)));
    }

    @Test void wrapperIsItemValidDelegatesAndBlocksShiftTransferFilterBypass() {
        ItemStackHandler backing = new ItemStackHandler(1);
        ItemFilterContainer filter = new ItemFilterContainer(() -> {});
        SimpleItemFilter itemFilter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        itemFilter.getFilterReader().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        filter.setFilter(itemFilter);
        FilteredExportItemHandler filtered = new FilteredExportItemHandler(backing, filter);
        DualHandler dual = new DualHandler(filtered, new FluidTankList(false), false);
        ItemContainerSwitchShim shim = new ItemContainerSwitchShim(dual);
        ItemStack dirt = new ItemStack(Blocks.DIRT, 4), iron = new ItemStack(Items.IRON_INGOT, 4);

        assertFalse(filtered.isItemValid(0, dirt) || dual.isItemValid(0, dirt) || shim.isItemValid(0, dirt));
        assertTrue(filtered.isItemValid(0, iron) && dual.isItemValid(0, iron) && shim.isItemValid(0, iron));
        CraftingRecipeLogic.transferToShiftSlots(ShiftTransferSlot.fromHandler(filtered), dirt.copy());
        assertTrue(backing.getStackInSlot(0).isEmpty());
        CraftingRecipeLogic.transferToShiftSlots(ShiftTransferSlot.fromHandler(filtered), iron.copy());
        assertEquals(4, backing.getStackInSlot(0).getCount());
    }

    private static final class ResizableHandler extends ItemStackHandler {
        int liveSlots;
        ResizableHandler(int initialSlots) { super(Math.max(initialSlots, 5)); this.liveSlots = initialSlots; }
        @Override public int getSlots() { return liveSlots; }
    }
}
