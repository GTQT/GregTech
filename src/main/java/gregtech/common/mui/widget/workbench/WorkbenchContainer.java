package gregtech.common.mui.widget.workbench;

import gregtech.api.util.GTUtility;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.SlotItemHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.slot.SlotGroup;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

class WorkbenchContainer extends ModularContainer {

    private static final int OFFHAND_INVENTORY_INDEX = 40;
    private static final int MIN_AUTHORITATIVE_SYNC_TICKS = 4;
    private static final int MAX_PING_MS_FOR_SYNC = 2000;
    private final IntList dragSlotIds = new IntArrayList();
    private boolean dragTouchedViewSlot;
    private int activeDragMode = -1;
    private boolean quickMoveTouchedViewSlot;
    private boolean quickMoveHadUninserted;
    private boolean inSlotClick;
    private ItemStack generatedQuickMove = ItemStack.EMPTY;
    private int authoritativeSyncTicksRemaining;
    private int craftSyncTicksRemaining;
    private @Nullable Set<Item> craftCursorItems;

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (!this.inSlotClick && this.authoritativeSyncTicksRemaining > 0 && !isAnyListenerChangingQuantityOnly()) {
            this.authoritativeSyncTicksRemaining--;
            if (authoritativeSyncTicksRemaining == 0) craftCursorItems = null;
            if (craftSyncTicksRemaining > 0) craftSyncTicksRemaining--;
        }
    }

    @Override
    public boolean canMergeSlot(ItemStack stack, Slot slotIn) {
        if (slotIn instanceof InventoryViewSlot viewSlot
                && (!viewSlot.isEnabled() || viewSlot.isInteractionLocked())) {
            return false;
        }
        return super.canMergeSlot(stack, slotIn);
    }

    @NotNull
    @Override
    public ItemStack slotClick(int slotId, int dragType, @NotNull ClickType clickTypeIn,
                               @NotNull EntityPlayer player) {
        boolean previousInSlotClick = this.inSlotClick;
        ItemStack previousQuickMove = this.generatedQuickMove;
        this.inSlotClick = true;
        this.generatedQuickMove = ItemStack.EMPTY;
        try {
            ItemStack result = handleSlotClick(slotId, dragType, clickTypeIn, player);
            // The server must acknowledge the moved stack just like the client's finite inventory mirror.
            return this.generatedQuickMove.isEmpty() ? result : this.generatedQuickMove;
        } finally {
            // Keep predicted targets across vanilla drag resets when the server cursor is empty.
            if (clickTypeIn != ClickType.QUICK_CRAFT || Container.getDragEvent(dragType) != 1) {
                this.dragTouchedViewSlot = false;
                this.dragSlotIds.clear();
                if (clickTypeIn != ClickType.QUICK_CRAFT || Container.getDragEvent(dragType) != 0) {
                    this.activeDragMode = -1;
                }
            }
            this.generatedQuickMove = previousQuickMove;
            this.inSlotClick = previousInSlotClick;
        }
    }

    @NotNull
    private ItemStack handleSlotClick(int slotId, int dragType, @NotNull ClickType clickTypeIn,
                                      @NotNull EntityPlayer player) {
        InventoryViewSlot lockedTarget = getInventoryViewSlot(slotId);
        if (lockedTarget != null && lockedTarget.isInteractionLocked()) {
            if (clickTypeIn == ClickType.QUICK_CRAFT) {
                if (Container.getDragEvent(dragType) == 1) {
                    if (!this.dragSlotIds.contains(slotId)) {
                        this.dragSlotIds.add(slotId);
                    }
                    this.dragTouchedViewSlot = true;
                }
                return ItemStack.EMPTY;
            }
            if (clickTypeIn == ClickType.QUICK_MOVE || clickTypeIn == ClickType.PICKUP_ALL) {
                sendFullSync(player);
                return ItemStack.EMPTY;
            }
            if (clickTypeIn == ClickType.SWAP) {
                Slot hotbarSlot = dragType >= 0 && dragType < 9 ? this.findPlayerSlot(player, dragType) : null;
                if (hotbarSlot != null) {
                    sendSlotPacket(player, this.windowId, hotbarSlot.slotNumber, hotbarSlot.getStack());
                }
            }
            sendSlotAndCursor(player, slotId, lockedTarget, true);
            return ItemStack.EMPTY;
        }

        if (clickTypeIn == ClickType.QUICK_CRAFT) {
            int dragEvent = Container.getDragEvent(dragType);
            if (dragEvent == 0) {
                this.activeDragMode = Container.extractDragMode(dragType);
            } else if (dragEvent == 1 && getSlotOrNull(slotId) != null) {
                if (!this.dragSlotIds.contains(slotId)) {
                    this.dragSlotIds.add(slotId);
                }
                if (getInventoryViewSlot(slotId) != null) {
                    this.dragTouchedViewSlot = true;
                }
            }
            boolean touchedView = dragEvent == 2 && this.dragTouchedViewSlot;
            boolean syncDrag = dragEvent == 2 && (touchedView || isAuthoritativeSyncActive());
            int[] draggedSlotIds = syncDrag ? this.dragSlotIds.toIntArray() : null;
            ItemStack dragCursorBefore = touchedView && this.activeDragMode != 2
                    ? player.inventory.getItemStack().copy()
                    : ItemStack.EMPTY;
            int[] nonViewCountsBefore = touchedView && !dragCursorBefore.isEmpty()
                    ? snapshotNonViewSlotCounts(draggedSlotIds)
                    : null;
            if (touchedView) {
                beginViewSlotsManualDragCollection(draggedSlotIds);
            }
            ItemStack result;
            int uninsertedTotal = 0;
            int[] acceptedTotal = touchedView ? new int[1] : null;
            boolean completed = false;
            try {
                result = delegateSlotClick(slotId, dragType, clickTypeIn, player);
                completed = true;
            } finally {
                if (touchedView) {
                    uninsertedTotal = endViewSlotsManualDragCollection(draggedSlotIds, acceptedTotal);
                    if (!completed) {
                        if (!dragCursorBefore.isEmpty()) {
                            int settled = acceptedTotal[0] + countNonViewSlotGains(draggedSlotIds, nonViewCountsBefore);
                            if (settled > 0) {
                                int remaining = Math.max(0, dragCursorBefore.getCount() - settled);
                                player.inventory.setItemStack(
                                        remaining > 0 ? GTUtility.copy(remaining, dragCursorBefore) : ItemStack.EMPTY);
                            }
                        }
                        this.resetDrag();
                    }
                } else if (!completed && dragEvent == 2) {
                    this.resetDrag();
                }
            }
            if (uninsertedTotal > 0 && !dragCursorBefore.isEmpty()) {
                ItemStack afterCursor = player.inventory.getItemStack();
                if (afterCursor.isEmpty() || ItemHandlerHelper.canItemStacksStack(afterCursor, dragCursorBefore)) {
                    int restored = Math.min(dragCursorBefore.getCount(),
                            (afterCursor.isEmpty() ? 0 : afterCursor.getCount()) + uninsertedTotal);
                    if (restored > 0) {
                        player.inventory.setItemStack(GTUtility.copy(restored, dragCursorBefore));
                    }
                }
            }
            if (touchedView && !dragCursorBefore.isEmpty() && canSendSyncPackets(player)) {
                armCraftSync(player);
            }
            if (syncDrag) {
                sendSlotsAndCursor(player, draggedSlotIds, touchedView);
            }
            return result;
        }

        InventoryViewSlot viewSlot = getInventoryViewSlot(slotId);
        if (clickTypeIn == ClickType.PICKUP
                && (dragType == 0 || dragType == 1)
                && this.acc().getDragEvent() == 0
                && viewSlot != null) {
            ItemStack cursor = player.inventory.getItemStack();
            if (!cursor.isEmpty()) {
                ItemStack slotStack = viewSlot.getStack();
                boolean canMergeIntoSlot = slotStack.isEmpty()
                        || ItemHandlerHelper.canItemStacksStack(slotStack, cursor);
                if (canMergeIntoSlot) {
                    if (viewSlot.isItemValid(cursor)) {
                        int requested = dragType == 0 ? cursor.getCount() : 1;
                        int limit = Math.max(0, viewSlot.getItemStackLimit(cursor));
                        int space = Math.max(0, limit - slotStack.getCount());
                        int toInsert = Math.min(requested, space);
                        int[] accepted = { 0 };
                        if (toInsert > 0) {
                            ItemStack template = slotStack.isEmpty() ? cursor : slotStack;
                            try {
                                viewSlot.putStackUninserted(
                                        GTUtility.copy(slotStack.getCount() + toInsert, template),
                                        amount -> accepted[0] += amount);
                            } finally {
                                if (accepted[0] > 0) {
                                    int remaining = Math.max(0, cursor.getCount() - accepted[0]);
                                    player.inventory.setItemStack(
                                            remaining > 0 ? GTUtility.copy(remaining, cursor) : ItemStack.EMPTY);
                                }
                            }
                        }
                        if (accepted[0] < requested && canSendSyncPackets(player)) {
                            armCraftSync(player);
                        }
                        viewSlot.onSlotChanged();
                        this.detectAndSendChanges();
                        sendSlotAndCursor(player, slotId, viewSlot, true);
                        return ItemStack.EMPTY;
                    }
                    if (slotStack.isEmpty()) {
                        if (canSendSyncPackets(player)) {
                            armCraftSync(player);
                        }
                        sendSlotAndCursor(player, slotId, viewSlot, true);
                        return ItemStack.EMPTY;
                    }
                }
            }
        }

        boolean authSyncActive = isAuthoritativeSyncActive();
        boolean isSwap = clickTypeIn == ClickType.SWAP;
        boolean canSyncSwap = isSwap && canSendSyncPackets(player);
        boolean syncSwap = isSwap && (viewSlot != null || authSyncActive);
        ItemStack[] beforePlayerStacks = syncSwap && canSyncSwap
                ? snapshotPlayerStacks(player)
                : null;
        ItemStack beforeOffhand = canSyncSwap
                ? player.inventory.offHandInventory.get(0).copy()
                : null;

        boolean isQuickMove = clickTypeIn == ClickType.QUICK_MOVE && slotId >= 0;
        boolean isPickupAll = clickTypeIn == ClickType.PICKUP_ALL && slotId >= 0;
        boolean canSyncBulk = (isQuickMove || isPickupAll) && canSendSyncPackets(player);
        boolean pickupAllViewInvolved = isPickupAll && canSyncBulk
                && (viewSlot != null || hasEnabledMatchingInventoryViewSlot(player.inventory.getItemStack()));
        boolean captureBulkDiff = canSyncBulk && authSyncActive && viewSlot == null && !pickupAllViewInvolved;
        ItemStack[] beforeAllStacks = captureBulkDiff ? snapshotAllStacks() : null;
        ItemStack beforeCursor = captureBulkDiff ? player.inventory.getItemStack().copy() : null;

        boolean activeSwapProbe = viewSlot != null && this.acc().getDragEvent() == 0
                && ((clickTypeIn == ClickType.PICKUP && (dragType == 0 || dragType == 1))
                        || (isSwap && dragType >= 0 && dragType < 9));
        boolean touchedViewInQuickMove;
        boolean hadQuickMoveUninserted;
        this.quickMoveTouchedViewSlot = false;
        this.quickMoveHadUninserted = false;
        ItemStack result;
        try {
            if (isSwap && dragType >= 0 && dragType < 9 && viewSlot != null && this.acc().getDragEvent() == 0
                    && handleViewSlotSwap(viewSlot, dragType, player)) {
                result = ItemStack.EMPTY;
            } else if (activeSwapProbe) {
                boolean previousProbe = viewSlot.allowActiveSwapProbe;
                viewSlot.allowActiveSwapProbe = true;
                try {
                    result = delegateSlotClick(slotId, dragType, clickTypeIn, player);
                } finally {
                    viewSlot.allowActiveSwapProbe = previousProbe;
                }
            } else {
                result = delegateSlotClick(slotId, dragType, clickTypeIn, player);
            }
            touchedViewInQuickMove = this.quickMoveTouchedViewSlot;
            hadQuickMoveUninserted = this.quickMoveHadUninserted;
        } finally {
            this.quickMoveTouchedViewSlot = false;
            this.quickMoveHadUninserted = false;
        }

        if (clickTypeIn == ClickType.PICKUP || clickTypeIn == ClickType.THROW) {
            if (viewSlot != null) {
                sendSlotAndCursor(player, slotId, viewSlot, true);
            } else if (authSyncActive) {
                Slot slot = getSlotOrNull(slotId);
                if (slot != null) {
                    sendSlotAndCursor(player, slotId, slot, false);
                } else {
                    sendCursor(player);
                }
            }
        } else if (clickTypeIn == ClickType.CLONE) {
            if (authSyncActive) {
                sendCursor(player);
            }
        } else if (isSwap) {
            if (beforePlayerStacks != null) {
                sendSwapSync(player, slotId, dragType, beforePlayerStacks, beforeOffhand, viewSlot != null);
            } else if (canSyncSwap && beforeOffhand != null) {
                sendOffhandIfChanged(player, beforeOffhand);
            }
        } else if (canSyncBulk) {
            boolean viewInvolved = viewSlot != null || (isQuickMove && touchedViewInQuickMove) || pickupAllViewInvolved;
            if (viewInvolved) {
                if (isQuickMove && hadQuickMoveUninserted) {
                    armCraftSync(player);
                }
                sendFullSync(player);
            } else if (beforeAllStacks != null && beforeCursor != null) {
                sendBulkDiffSync(player, slotId, beforeAllStacks, beforeCursor, isPickupAll);
            }
        }
        return result;
    }

    @Override
    public @NotNull ItemStack transferStackInSlot(@NotNull EntityPlayer player, int index) {
        InventoryViewSlot view = inSlotClick ? getInventoryViewSlot(index) : null;
        int before = view == null ? 0 : view.rawCount();
        ItemStack moved = super.transferStackInSlot(player, index);
        // ModularUI repeats a quick move while the same item is visible. A generator never drains.
        // Compare the real count so an oversized finite stack can still move in several batches.
        if (view != null && !moved.isEmpty() && view.rawCount() == before) {
            generatedQuickMove = moved;
            return ItemStack.EMPTY;
        }
        return moved;
    }

    @NotNull
    @Override
    protected ItemStack transferItem(@NotNull ModularSlot fromSlot, @NotNull ItemStack stack) {
        SlotGroup fromSlotGroup = fromSlot.getSlotGroup();
        int initialCount = stack.getCount();
        boolean completed = false;
        try {
            if (!fromSlot.isPhantom()) {
                for (ModularSlot toSlot : getShiftClickSlots()) {
                    SlotGroup slotGroup = Objects.requireNonNull(toSlot.getSlotGroup());
                    if (slotGroup == fromSlotGroup || !toSlot.isEnabled() || toSlot.isPhantom()) {
                        continue;
                    }
                    if (isLockedViewSlot(toSlot)) {
                        this.quickMoveTouchedViewSlot = true;
                        continue;
                    }
                    ItemStack stackInSlot = toSlot.getStack();
                    if (stackInSlot.isEmpty() || !ItemHandlerHelper.canItemStacksStack(stack, stackInSlot)) {
                        continue;
                    }
                    if (toSlot instanceof InventoryViewSlot) {
                        this.quickMoveTouchedViewSlot = true;
                    }
                    int maxCount = toSlot.getItemStackLimit(stack);
                    if (stackInSlot.getCount() >= maxCount || !toSlot.isItemValid(stack)) {
                        continue;
                    }
                    int toAdd = Math.min(stack.getCount(), maxCount - stackInSlot.getCount());
                    ItemStack updated = stackInSlot.copy();
                    updated.setCount(stackInSlot.getCount() + toAdd);
                    if (toSlot instanceof InventoryViewSlot viewSlot) {
                        int[] accepted = { 0 };
                        try {
                            viewSlot.putStackUninserted(updated, amount -> accepted[0] += amount);
                        } finally {
                            if (accepted[0] > 0) {
                                stack.shrink(accepted[0]);
                            }
                        }
                        if (accepted[0] < toAdd) {
                            this.quickMoveHadUninserted = true;
                        }
                    } else {
                        int beforeTarget = stackInSlot.getCount();
                        boolean putDone = false;
                        try {
                            toSlot.putStack(updated);
                            putDone = true;
                        } finally {
                            int movedNow = putDone ? toAdd : Math.max(0, toSlot.getStack().getCount() - beforeTarget);
                            if (movedNow > 0) {
                                stack.shrink(Math.min(movedNow, stack.getCount()));
                            }
                        }
                    }
                    if (stack.isEmpty()) {
                        completed = true;
                        return stack;
                    }
                }
            }
            boolean foundPhantom = false;
            for (ModularSlot toSlot : getShiftClickSlots()) {
                SlotGroup slotGroup = Objects.requireNonNull(toSlot.getSlotGroup());
                if (slotGroup == fromSlotGroup || !toSlot.isEnabled()) {
                    continue;
                }
                if (isLockedViewSlot(toSlot)) {
                    this.quickMoveTouchedViewSlot = true;
                    continue;
                }
                ItemStack stackInSlot = toSlot.getStack();
                if (toSlot.isPhantom()) {
                    if (!stackInSlot.isEmpty()) {
                        foundPhantom = true;
                        continue;
                    }
                    if (toSlot.isItemValid(stack)) {
                        toSlot.putStack(stack.copy());
                        completed = true;
                        return stack;
                    }
                    continue;
                }
                if (!stackInSlot.isEmpty()) {
                    continue;
                }
                if (toSlot instanceof InventoryViewSlot) {
                    this.quickMoveTouchedViewSlot = true;
                }
                if (!toSlot.isItemValid(stack)) {
                    continue;
                }
                int maxCount = Math.max(0, toSlot.getItemStackLimit(stack));
                if (maxCount <= 0) {
                    continue;
                }
                int toInsert = Math.min(stack.getCount(), maxCount);
                if (toSlot instanceof InventoryViewSlot viewSlot) {
                    int[] accepted = { 0 };
                    try {
                        viewSlot.putStackUninserted(GTUtility.copy(toInsert, stack), amount -> accepted[0] += amount);
                    } finally {
                        if (accepted[0] > 0) {
                            stack.shrink(accepted[0]);
                        }
                    }
                    if (accepted[0] < toInsert) {
                        this.quickMoveHadUninserted = true;
                    }
                } else {
                    int beforeTarget = stackInSlot.getCount();
                    boolean putDone = false;
                    try {
                        toSlot.putStack(GTUtility.copy(toInsert, stack));
                        putDone = true;
                    } finally {
                        int movedNow = putDone ? toInsert : Math.max(0, toSlot.getStack().getCount() - beforeTarget);
                        if (movedNow > 0) {
                            stack.shrink(Math.min(movedNow, stack.getCount()));
                        }
                    }
                }
                if (stack.getCount() < 1) {
                    break;
                }
            }
            if (foundPhantom) {
                for (ModularSlot toSlot : getShiftClickSlots()) {
                    SlotGroup slotGroup = Objects.requireNonNull(toSlot.getSlotGroup());
                    if (slotGroup != fromSlotGroup && toSlot.isPhantom() && toSlot.isEnabled()
                            && toSlot.isItemValid(stack)) {
                        toSlot.putStack(stack.copy());
                        completed = true;
                        return stack;
                    }
                }
            }
            completed = true;
            return stack;
        } finally {
            if (!completed && !fromSlot.isPhantom()) {
                int moved = initialCount - stack.getCount();
                if (moved > 0) {
                    ItemStack source = fromSlot.getStack();
                    if (!source.isEmpty()) {
                        int remaining = Math.max(0, source.getCount() - moved);
                        fromSlot.putStack(remaining > 0 ? GTUtility.copy(remaining, source) : ItemStack.EMPTY);
                    }
                }
            }
        }
    }

    private boolean handleViewSlotSwap(@NotNull InventoryViewSlot viewSlot, int hotbarIndex,
                                       @NotNull EntityPlayer player) {
        ItemStack hotbarStack = player.inventory.getStackInSlot(hotbarIndex);
        ItemStack targetStack = viewSlot.getStack();
        if (hotbarStack.isEmpty()) {
            if (targetStack.isEmpty() || (viewSlot.isSlotModifiable() && !viewSlot.isOversized())) {
                return false;
            }
            Slot playerSlot = this.findPlayerSlot(player, hotbarIndex);
            if (playerSlot != null && !playerSlot.isItemValid(targetStack)) {
                return true;
            }
            if (!viewSlot.canTakeStack(player)) {
                return true;
            }
            int requested = targetStack.getCount();
            int[] extracted = { 0 };
            try {
                viewSlot.extractForManual(targetStack, requested, amount -> extracted[0] += amount);
            } finally {
                if (extracted[0] > 0) {
                    player.inventory.setInventorySlotContents(hotbarIndex, GTUtility.copy(extracted[0], targetStack));
                }
            }
            if (extracted[0] > 0) {
                viewSlot.onTake(player, GTUtility.copy(extracted[0], targetStack));
            }
            if (extracted[0] < requested && canSendSyncPackets(player)) {
                armCraftSync(player);
            }
            return true;
        }
        if (!targetStack.isEmpty() && viewSlot.isSlotModifiable() && !viewSlot.isOversized()) {
            return false;
        }
        Slot playerSlot = this.findPlayerSlot(player, hotbarIndex);
        if (playerSlot != null) {
            if (!targetStack.isEmpty() && !playerSlot.isItemValid(targetStack)) {
                return true;
            }
            if (!playerSlot.canTakeStack(player)) {
                return true;
            }
        }
        if (targetStack.isEmpty()) {
            if (!viewSlot.isItemValid(hotbarStack)) {
                if (canSendSyncPackets(player)) {
                    armCraftSync(player);
                }
                return true;
            }
            int limit = Math.max(0, viewSlot.getItemStackLimit(hotbarStack));
            int toInsert = Math.min(hotbarStack.getCount(), limit);
            int[] accepted = { 0 };
            if (toInsert > 0) {
                try {
                    viewSlot.putStackUninserted(GTUtility.copy(toInsert, hotbarStack),
                            amount -> accepted[0] += amount);
                } finally {
                    if (accepted[0] > 0) {
                        int remaining = Math.max(0, hotbarStack.getCount() - accepted[0]);
                        player.inventory.setInventorySlotContents(hotbarIndex,
                                remaining > 0 ? GTUtility.copy(remaining, hotbarStack) : ItemStack.EMPTY);
                    }
                }
            }
            if (accepted[0] < hotbarStack.getCount() && canSendSyncPackets(player)) {
                armCraftSync(player);
            }
            return true;
        }
        if (!viewSlot.canTakeStack(player) || !viewSlot.isItemValid(hotbarStack)
                || !ItemHandlerHelper.canItemStacksStack(targetStack, hotbarStack)) {
            return true;
        }
        int limit = Math.max(0, viewSlot.getItemStackLimit(hotbarStack));
        int desiredCount = Math.min(hotbarStack.getCount(), limit);
        int delta = desiredCount - targetStack.getCount();
        if (delta > 0) {
            int[] accepted = { 0 };
            try {
                viewSlot.putStackUninserted(GTUtility.copy(desiredCount, hotbarStack),
                        amount -> accepted[0] += amount);
            } finally {
                if (accepted[0] > 0) {
                    int remaining = Math.max(0, hotbarStack.getCount() - accepted[0]);
                    player.inventory.setInventorySlotContents(hotbarIndex,
                            remaining > 0 ? GTUtility.copy(remaining, hotbarStack) : ItemStack.EMPTY);
                }
            }
            if (accepted[0] > 0) {
                viewSlot.onTake(player, targetStack);
            }
            if (accepted[0] < delta && canSendSyncPackets(player)) {
                armCraftSync(player);
            }
        } else if (delta < 0) {
            int toExtract = Math.min(-delta, Math.max(0, hotbarStack.getMaxStackSize() - hotbarStack.getCount()));
            if (toExtract > 0) {
                int[] extracted = { 0 };
                try {
                    viewSlot.extractForManual(targetStack, toExtract, amount -> extracted[0] += amount);
                } finally {
                    if (extracted[0] > 0) {
                        player.inventory.setInventorySlotContents(hotbarIndex,
                                GTUtility.copy(hotbarStack.getCount() + extracted[0], hotbarStack));
                    }
                }
                if (extracted[0] > 0) {
                    viewSlot.onTake(player, GTUtility.copy(extracted[0], targetStack));
                }
                if (extracted[0] < toExtract && canSendSyncPackets(player)) {
                    armCraftSync(player);
                }
            }
        }
        return true;
    }

    private void beginViewSlotsManualDragCollection(int[] slotIds) {
        for (int id : slotIds) {
            InventoryViewSlot slot = getInventoryViewSlot(id);
            if (slot != null) {
                slot.beginManualDragCollection();
            }
        }
    }

    private int endViewSlotsManualDragCollection(int[] slotIds, int[] acceptedOut) {
        int total = 0;
        for (int id : slotIds) {
            InventoryViewSlot slot = getInventoryViewSlot(id);
            if (slot != null) {
                total += slot.endManualDragCollection(acceptedOut);
            }
        }
        return total;
    }

    private int[] snapshotNonViewSlotCounts(int[] slotIds) {
        int[] counts = new int[slotIds.length];
        for (int i = 0; i < slotIds.length; i++) {
            Slot slot = getSlotOrNull(slotIds[i]);
            if (slot != null && !(slot instanceof InventoryViewSlot)) {
                counts[i] = slot.getStack().getCount();
            }
        }
        return counts;
    }

    private int countNonViewSlotGains(int[] slotIds, @Nullable int[] beforeCounts) {
        if (beforeCounts == null) {
            return 0;
        }
        int gained = 0;
        for (int i = 0; i < slotIds.length && i < beforeCounts.length; i++) {
            Slot slot = getSlotOrNull(slotIds[i]);
            if (slot != null && !(slot instanceof InventoryViewSlot)) {
                int after = slot.getStack().getCount();
                if (after > beforeCounts[i]) {
                    gained += after - beforeCounts[i];
                }
            }
        }
        return gained;
    }

    @Nullable
    private Slot getSlotOrNull(int slotId) {
        if (slotId < 0 || slotId >= this.inventorySlots.size()) {
            return null;
        }
        return this.inventorySlots.get(slotId);
    }

    private static boolean isLockedViewSlot(Slot slot) {
        return slot instanceof InventoryViewSlot viewSlot && viewSlot.isInteractionLocked();
    }

    @Nullable
    private InventoryViewSlot getInventoryViewSlot(int slotId) {
        return getSlotOrNull(slotId) instanceof InventoryViewSlot viewSlot ? viewSlot : null;
    }

    @Nullable
    private static EntityPlayerMP resolvePacketTarget(@Nullable EntityPlayer player) {
        if (player instanceof EntityPlayerMP mp && mp.world != null && !mp.world.isRemote && mp.connection != null) {
            return mp;
        }
        return null;
    }

    boolean canSendSyncPackets(@Nullable EntityPlayer player) {
        return resolvePacketTarget(player) != null;
    }

    void sendSlotPacket(@NotNull EntityPlayer player, int windowId, int slotId, @NotNull ItemStack stack) {
        EntityPlayerMP mp = resolvePacketTarget(player);
        if (mp != null) {
            mp.connection.sendPacket(new SPacketSetSlot(windowId, slotId, stack));
        }
    }

    void sendAllContentsPacket(@NotNull EntityPlayer player) {
        EntityPlayerMP mp = resolvePacketTarget(player);
        if (mp != null) {
            mp.sendAllContents(this, this.getInventory());
        }
    }

    ItemStack delegateSlotClick(int slotId, int dragType, @NotNull ClickType clickTypeIn,
                                @NotNull EntityPlayer player) {
        return super.slotClick(slotId, dragType, clickTypeIn, player);
    }

    private ItemStack[] snapshotPlayerStacks(EntityPlayer player) {
        ItemStack[] snapshots = new ItemStack[this.inventorySlots.size()];
        for (int i = 0; i < snapshots.length; i++) {
            Slot slot = this.inventorySlots.get(i);
            if (isPlayerInventorySlot(slot, player)) {
                snapshots[i] = slot.getStack().copy();
            }
        }
        return snapshots;
    }

    private static boolean isPlayerInventorySlot(@NotNull Slot slot, @NotNull EntityPlayer player) {
        if (slot.inventory == player.inventory) {
            return true;
        }
        return slot instanceof SlotItemHandler handlerSlot && ModularSlot.getPlayerSlotPlayer(handlerSlot) == player;
    }

    private static boolean isHotbarPlayerSlot(@NotNull Slot slot, @NotNull EntityPlayer player, int dragType,
                                              @Nullable Slot hotbarSlot) {
        if (dragType < 0 || dragType >= 9) {
            return false;
        }
        if (slot == hotbarSlot || slot.isHere(player.inventory, dragType)) {
            return true;
        }
        return slot instanceof SlotItemHandler handlerSlot
                && handlerSlot.getItemHandler() instanceof PlayerMainInvWrapper mainInv
                && mainInv.getInventoryPlayer() == player.inventory
                && slot.getSlotIndex() == dragType;
    }

    private boolean isAnyListenerChangingQuantityOnly() {
        for (int i = 0; i < this.listeners.size(); i++) {
            if (this.listeners.get(i) instanceof EntityPlayerMP mp && mp.isChangingQuantityOnly) {
                return true;
            }
        }
        return false;
    }

    private boolean isAuthoritativeSyncActive() {
        return this.authoritativeSyncTicksRemaining > 0;
    }

    void armCraftSync(@NotNull EntityPlayer player) {
        craftSyncTicksRemaining = computeAuthoritativeSyncTicks(player);
        authoritativeSyncTicksRemaining = Math.max(authoritativeSyncTicksRemaining, craftSyncTicksRemaining);
        // Each correction can overtake a later predicted click. Renew only targeted sync until idle.
        if (craftCursorItems == null) craftCursorItems = new HashSet<>();
    }

    void armAuthoritativeSync(@NotNull EntityPlayer player) {
        int ticks = computeAuthoritativeSyncTicks(player);
        if (ticks > this.authoritativeSyncTicksRemaining) {
            this.authoritativeSyncTicksRemaining = ticks;
        }
    }

    private static int computeAuthoritativeSyncTicks(@NotNull EntityPlayer player) {
        EntityPlayerMP mp = resolvePacketTarget(player);
        if (mp == null) {
            return MIN_AUTHORITATIVE_SYNC_TICKS;
        }
        int ping = Math.max(0, Math.min(mp.ping, MAX_PING_MS_FOR_SYNC));
        return Math.max(MIN_AUTHORITATIVE_SYNC_TICKS, (ping + 49) / 50 + 2);
    }

    private boolean hasEnabledMatchingInventoryViewSlot(@NotNull ItemStack cursor) {
        if (cursor.isEmpty()) {
            return false;
        }
        for (int i = 0; i < this.inventorySlots.size(); i++) {
            Slot slot = this.inventorySlots.get(i);
            if (slot instanceof InventoryViewSlot viewSlot && viewSlot.isEnabled()) {
                if (viewSlot.isInteractionLocked()) {
                    return true;
                }
                ItemStack stack = viewSlot.getStack();
                if (!stack.isEmpty() && ItemHandlerHelper.canItemStacksStack(stack, cursor)) {
                    return true;
                }
            }
        }
        return false;
    }

    private ItemStack[] snapshotAllStacks() {
        ItemStack[] snapshots = new ItemStack[this.inventorySlots.size()];
        for (int i = 0; i < snapshots.length; i++) {
            snapshots[i] = this.inventorySlots.get(i).getStack().copy();
        }
        return snapshots;
    }

    private void sendSlotsAndCursor(EntityPlayer player, int[] slotIds, boolean arm) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        if (arm) {
            armAuthoritativeSync(player);
        }
        for (int id : slotIds) {
            Slot slot = getSlotOrNull(id);
            if (slot != null) {
                sendSlotPacket(player, this.windowId, id, slot.getStack());
            }
        }
        sendCursor(player);
    }

    private void sendSwapSync(EntityPlayer player, int slotId, int dragType, ItemStack[] beforePlayerStacks,
                              @Nullable ItemStack beforeOffhand, boolean arm) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        if (arm) {
            armAuthoritativeSync(player);
        }
        Slot hotbarSlot = dragType >= 0 && dragType < 9 ? this.findPlayerSlot(player, dragType) : null;
        for (int i = 0; i < this.inventorySlots.size(); i++) {
            Slot slot = this.inventorySlots.get(i);
            boolean isTarget = i == slotId;
            boolean isHotbar = isHotbarPlayerSlot(slot, player, dragType, hotbarSlot);
            boolean playerChanged = i < beforePlayerStacks.length && beforePlayerStacks[i] != null
                    && !ItemStack.areItemStacksEqual(beforePlayerStacks[i], slot.getStack());
            if (isTarget || isHotbar || playerChanged) {
                sendSlotPacket(player, this.windowId, i, slot.getStack());
            }
        }
        if (beforeOffhand != null) {
            sendOffhandIfChanged(player, beforeOffhand);
        }
        sendCursor(player);
    }

    private void sendOffhandIfChanged(@NotNull EntityPlayer player, @NotNull ItemStack beforeOffhand) {
        ItemStack afterOffhand = player.inventory.offHandInventory.get(0);
        if (!ItemStack.areItemStacksEqual(beforeOffhand, afterOffhand)) {
            sendSlotPacket(player, -2, OFFHAND_INVENTORY_INDEX, afterOffhand);
        }
    }

    private void sendSlotAndCursor(EntityPlayer player, int slotId, Slot slot, boolean arm) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        if (arm) {
            armAuthoritativeSync(player);
        }
        sendSlotPacket(player, this.windowId, slotId, slot.getStack());
        sendCursor(player);
    }

    private void sendCursor(EntityPlayer player) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        ItemStack cursor = player.inventory.getItemStack();
        if (craftCursorItems != null) {
            armAuthoritativeSync(player);
            if (!cursor.isEmpty()) craftCursorItems.add(cursor.getItem());
        }
        sendSlotPacket(player, -1, -1, cursor);
    }

    private void sendBulkDiffSync(@NotNull EntityPlayer player, int slotId, @NotNull ItemStack[] beforeStacks,
                                  @NotNull ItemStack beforeCursor, boolean pickupAll) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        int limit = Math.min(this.inventorySlots.size(), beforeStacks.length);
        // Before the craft reaches the client, a double click can collect a different item, even from full stacks.
        boolean correctCraft = craftSyncTicksRemaining > 0 && slotId < limit;
        if (craftCursorItems != null && slotId < limit) armAuthoritativeSync(player);
        for (int i = 0; i < limit; i++) {
            Slot slot = this.inventorySlots.get(i);
            ItemStack after = slot.getStack();
            boolean predicted = pickupAll && slotId < limit && !after.isEmpty() && after.getMaxStackSize() > 1 &&
                    (correctCraft || craftCursorItems != null && craftCursorItems.contains(after.getItem())) &&
                    slot instanceof ModularSlot modular && modular.isEnabled() && !modular.isPhantom();
            if (i == slotId || predicted || !ItemStack.areItemStacksEqual(beforeStacks[i], after)) {
                sendSlotPacket(player, this.windowId, i, after);
            }
        }
        for (int i = limit; i < this.inventorySlots.size(); i++) {
            sendSlotPacket(player, this.windowId, i, this.inventorySlots.get(i).getStack());
        }
        if (correctCraft && !pickupAll && getSlotOrNull(slotId) instanceof ModularSlot source) {
            correctPredictedDestinations(player, source.getSlotGroup(), beforeStacks);
        }
        ItemStack afterCursor = player.inventory.getItemStack();
        if (pickupAll || !ItemStack.areItemStacksEqual(beforeCursor, afterCursor)) {
            sendCursor(player);
        }
    }

    // A partial client move and an already consumed server source can both return EMPTY. The server
    // no longer knows the predicted item. Check available space without invoking Forge slot validators,
    // which can temporarily clear a slot even for a validity check.
    private void correctPredictedDestinations(EntityPlayer player, SlotGroup sourceGroup, ItemStack[] before) {
        for (ModularSlot slot : getShiftClickSlots()) {
            if (slot.getSlotGroup() == sourceGroup || !slot.isEnabled() || slot.isPhantom()) continue;
            int id = slot.slotNumber;
            if (id < 0 || id >= before.length) continue;
            ItemStack stack = slot.getStack();
            if (!stack.isEmpty() && stack.getCount() >= stack.getMaxStackSize()) continue;
            if (ItemStack.areItemStacksEqual(before[id], stack)) sendSlotPacket(player, windowId, id, stack);
        }
    }

    private void sendFullSync(EntityPlayer player) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        armAuthoritativeSync(player);
        sendAllContentsPacket(player);
    }
}
