package gregtech.api.util;

import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.testutil.ItemTransferTestDoubles;
import gregtech.testutil.ItemTransferTestDoubles.PartialAcceptTarget;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GTTransferUtilsItemConservationTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void moveInventoryItemsReturnsRemainderToSimpleMachineOutputProxy() {
        ItemStackHandler exportItems = new ItemStackHandler(1);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemHandlerProxy outputProxy = new ItemHandlerProxy(new ItemStackHandler(0), exportItems);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

        GTTransferUtils.moveInventoryItems(outputProxy, target);

        assertEquals(4, target.getStackInSlot(0).getCount());
        assertEquals(4, exportItems.getStackInSlot(0).getCount());
    }

    @Test
    void moveInventoryItemsReturnsRemainderToSplitProxyWithoutContaminatingInput() {
        ItemStackHandler importItems = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(2);
        exportItems.setStackInSlot(1, new ItemStack(Items.STICK, 8));
        ItemHandlerProxy splitProxy = new ItemHandlerProxy(importItems, exportItems);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 3, Items.STICK);

        GTTransferUtils.moveInventoryItems(splitProxy, target);

        assertEquals(3, target.getStackInSlot(0).getCount());
        assertEquals(5, exportItems.getStackInSlot(1).getCount());
        assertTrue(exportItems.getStackInSlot(0).isEmpty());
        assertTrue(importItems.getStackInSlot(0).isEmpty());
    }

    @Test
    void moveInventoryItemsUnwrapsNestedProxyWithoutContaminatingInputs() {
        ItemStackHandler outerIn = new ItemStackHandler(1);
        ItemStackHandler innerIn = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(1);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemHandlerProxy nested = new ItemHandlerProxy(outerIn, new ItemHandlerProxy(innerIn, exportItems));
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

        GTTransferUtils.moveInventoryItems(nested, target);

        assertEquals(4, target.getStackInSlot(0).getCount());
        assertEquals(4, exportItems.getStackInSlot(0).getCount());
        assertTrue(outerIn.getStackInSlot(0).isEmpty());
        assertTrue(innerIn.getStackInSlot(0).isEmpty());
    }

    @Test
    void moveInventoryItemsReturnsThroughTransparentDelegateAndRejectsOpaqueDelegate() {
        ItemStackHandler importItems = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(1);
        exportItems.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        IItemHandler transparent = new ItemHandlerDelegate(new ItemHandlerProxy(importItems, exportItems));
        PartialAcceptTarget targetA = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

        GTTransferUtils.moveInventoryItems(transparent, targetA);

        assertEquals(4, targetA.getStackInSlot(0).getCount());
        assertEquals(4, exportItems.getStackInSlot(0).getCount());
        assertTrue(importItems.getStackInSlot(0).isEmpty());

        ItemStackHandler opaqueIn = new ItemStackHandler(1);
        ItemStackHandler opaqueOut = new ItemStackHandler(1);
        opaqueOut.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        IItemHandler opaque = new ItemHandlerDelegate(new ItemHandlerProxy(opaqueIn, opaqueOut)) {};
        PartialAcceptTarget targetB = ItemTransferTestDoubles.partialAcceptTarget(1, 4, Items.STICK);

        GTTransferUtils.moveInventoryItems(opaque, targetB);

        assertEquals(4, targetB.getStackInSlot(0).getCount());
        assertTrue(opaqueIn.getStackInSlot(0).isEmpty());
    }

    @Test
    void moveInventoryItemsAppliesPredicateAndConservesRegularInventoryRemainder() {
        ItemStackHandler source = new ItemStackHandler(2);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        source.setStackInSlot(1, new ItemStack(Items.COAL, 8));
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(2, 4, Items.STICK);

        GTTransferUtils.moveInventoryItems(source, target, stack -> stack.getItem() == Items.STICK);

        assertEquals(4, target.getStackInSlot(0).getCount());
        assertTrue(target.getStackInSlot(1).isEmpty());
        assertEquals(4, source.getStackInSlot(0).getCount());
        assertEquals(8, source.getStackInSlot(1).getCount());
    }

    @Test
    void moveInventoryItemsHandlesOpaqueOutputOnlySourceWithoutDrainingTarget() {
        IItemHandler opaqueSource = ItemTransferTestDoubles.opaqueOutputOnlySource(Items.STICK, 8);
        PartialAcceptTarget target = ItemTransferTestDoubles.partialAcceptTarget(1, 3, Items.STICK);
        target.setStackInSlot(0, new ItemStack(Items.STICK, 10));

        GTTransferUtils.moveInventoryItems(opaqueSource, target);

        assertEquals(13, target.getStackInSlot(0).getCount());
        assertTrue(opaqueSource.getStackInSlot(0).isEmpty());
    }

    @Test
    void returnExtractedItemRejectsInsertSlotsSubclassesAndDeepNesting() {
        ItemStackHandler insertItems = new ItemStackHandler(1);
        ItemStackHandler exportItems = new ItemStackHandler(1);
        ItemHandlerProxy proxy = new ItemHandlerProxy(insertItems, exportItems);
        ItemStack probe = new ItemStack(Items.STICK, 4);

        assertEquals(4, proxy.returnExtractedItem(-1, probe).getCount());
        assertEquals(4, proxy.returnExtractedItem(0, probe).getCount());
        assertTrue(insertItems.getStackInSlot(0).isEmpty());
        assertTrue(proxy.returnExtractedItem(1, probe).isEmpty());
        assertEquals(4, exportItems.getStackInSlot(0).getCount());

        ItemHandlerProxy subclass = new ItemHandlerProxy(new ItemStackHandler(0), new ItemStackHandler(1)) {};
        assertEquals(4, subclass.returnExtractedItem(0, probe).getCount());

        IItemHandler deep = new ItemStackHandler(1);
        for (int i = 0; i < 9; i++) {
            deep = new ItemHandlerProxy(new ItemStackHandler(0), deep);
        }
        assertEquals(4, ((ItemHandlerProxy) deep).returnExtractedItem(0, probe).getCount());
    }

    @Test
    void moveInventoryItemsClampsOversizedTargetRemainderWithoutDuplicating() {
        ItemStackHandler source = new ItemStackHandler(1);
        source.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        IItemHandler buggyTarget = new ItemStackHandler(1) {
            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (simulate) return ItemStack.EMPTY;
                return new ItemStack(Items.STICK, stack.getCount() + 10);
            }
        };

        GTTransferUtils.moveInventoryItems(source, buggyTarget);

        assertEquals(4, source.getStackInSlot(0).getCount());
    }
}
