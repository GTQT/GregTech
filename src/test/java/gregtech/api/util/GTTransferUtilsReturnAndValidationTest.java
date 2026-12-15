package gregtech.api.util;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.common.covers.ItemFilterMode;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.ItemTransferTestDoubles;
import gregtech.testutil.ItemTransferTestDoubles.PartialAcceptTarget;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsReturnAndValidationTest {

    private static Capability<IItemHandler> previousItemCap;

    @BeforeAll
    static void setUp() {
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
    }

    @AfterAll
    static void tearDown() {
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
    }

    @Test
    void itemHandlerListContainingProxyReturnsRemainderToProxyOutputOnly() {
        ItemStackHandler importItems = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(1);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemHandlerProxy proxy = new ItemHandlerProxy(importItems, exportItems);
        ItemHandlerList list = new ItemHandlerList(proxy, new ItemStackHandler(1));
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

        GTTransferUtils.moveInventoryItems(list, target);

        assertEquals(4, target.getStackInSlot(0).getCount());
        assertEquals(4, exportItems.getStackInSlot(0).getCount());
        assertTrue(importItems.getStackInSlot(0).isEmpty());
    }

    @Test
    void coverItemFilterWrappingProxyReturnsRemainderToOutputWithoutInputContamination() {
        ItemStackHandler importItems = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(1);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemHandlerProxy proxy = new ItemHandlerProxy(importItems, exportItems);
        IItemHandler filtered = ItemHandlerTestSupport.wrapWithFilterCover(
                proxy, ItemFilterMode.FILTER_EXTRACT, Items.STICK);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

        GTTransferUtils.moveInventoryItems(filtered, target);

        assertEquals(4, target.getStackInSlot(0).getCount());
        assertEquals(4, exportItems.getStackInSlot(0).getCount());
        assertTrue(importItems.getStackInSlot(0).isEmpty());
    }

    @Test
    void insertItemStopsOnInflatedSlotRemainderWithoutCrossSlotDuplication() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        ItemStackHandler buggyTarget = new ItemStackHandler(2) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (simulate) return ItemStack.EMPTY;
                if (slot == 0) {
                    ItemStack part = ItemHandlerHelper.copyStackWithSize(stack, Math.min(2, stack.getCount()));
                    super.insertItem(0, part, false);
                    return ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - part.getCount());
                }
                return new ItemStack(Items.STICK, 12);
            }
        };

        GTTransferUtils.moveInventoryItems(source, buggyTarget);

        assertEquals(2, buggyTarget.getStackInSlot(0).getCount());
        assertTrue(buggyTarget.getStackInSlot(1).isEmpty());
        assertEquals(2, source.getStackInSlot(0).getCount());
    }

    @Test
    void insertItemStopsOnForeignRemainderWithoutCorruptingSourceOrLaterSlots() {
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        ItemStackHandler buggyTarget = new ItemStackHandler(3) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (simulate) return ItemStack.EMPTY;
                if (slot == 0) {
                    super.insertItem(0, ItemHandlerHelper.copyStackWithSize(stack, 2), false);
                    return ItemHandlerHelper.copyStackWithSize(stack, 2);
                }
                if (slot == 1) {
                    return new ItemStack(Items.DIAMOND, 2);
                }
                return super.insertItem(slot, stack, false);
            }
        };

        GTTransferUtils.moveInventoryItems(source, buggyTarget);

        assertEquals(2, buggyTarget.getStackInSlot(0).getCount());
        assertTrue(buggyTarget.getStackInSlot(2).isEmpty());
        assertTrue(source.getStackInSlot(0).isEmpty());
        assertTrue(source.getStackInSlot(1).isEmpty());
    }

    @Test
    void preferredSlotReturnRejectsInflatedRemainderWithoutCrossSlotDuplication() {
        ItemStackHandler buggySource = new ItemStackHandler(2) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (slot == 0 && !simulate) return new ItemStack(Items.STICK, 12);
                return super.insertItem(slot, stack, simulate);
            }
        };
        buggySource.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        buggySource.setStackInSlot(1, new ItemStack(Items.STICK, 1));
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 2, Items.STICK);

        GTTransferUtils.moveInventoryItems(buggySource, target);

        assertEquals(2, target.getStackInSlot(0).getCount());
        assertEquals(1, buggySource.getStackInSlot(1).getCount());
        assertTrue(buggySource.getStackInSlot(0).getCount() + buggySource.getStackInSlot(1).getCount() +
                target.getStackInSlot(0).getCount() <= 5);
    }

    @Test
    void coverItemFilterBlocksCrossSlotFallbackIntoIngredientSlot() {
        ItemStackHandler benchLike = new ItemStackHandler(2) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (slot == 1) return stack;
                return super.insertItem(slot, stack, simulate);
            }
        };
        benchLike.setStackInSlot(1, new ItemStack(Items.STICK, 4));
        IItemHandler filtered = ItemHandlerTestSupport.wrapWithFilterCover(
                benchLike, ItemFilterMode.FILTER_EXTRACT, Items.STICK);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 2, Items.STICK);

        GTTransferUtils.moveInventoryItems(filtered, target);

        assertEquals(2, target.getStackInSlot(0).getCount());
        assertTrue(benchLike.getStackInSlot(0).isEmpty());
        assertTrue(benchLike.getStackInSlot(1).isEmpty());
    }

    @Test
    void insertItemChecksForeignIdentityBeforeInflatedCountWithoutDuplication() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        ItemStackHandler target = new ItemStackHandler(1) {
            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (simulate) return ItemStack.EMPTY;
                super.insertItem(0, ItemHandlerHelper.copyStackWithSize(stack, 2), false);
                return new ItemStack(Items.DIAMOND, 12);
            }
        };

        GTTransferUtils.ItemInsertResult direct = GTTransferUtils.insertItemDetailed(
                target, new ItemStack(Items.STICK, 4), false);
        assertEquals(0, direct.confirmedInserted);
        assertTrue(direct.remainder.isEmpty());
        assertTrue(direct.contractViolated);

        target.setStackInSlot(0, ItemStack.EMPTY);
        GTTransferUtils.moveInventoryItems(source, target);
        assertEquals(2, target.getStackInSlot(0).getCount());
        assertTrue(source.getStackInSlot(0).isEmpty());
    }
}
