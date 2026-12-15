package gregtech.common.mui.widget.workbench;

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
    private boolean quickMoveTouchedViewSlot;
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
            if (dragEvent == 1 && getSlotOrNull(slotId) != null) {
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
            ItemStack result = delegateSlotClick(slotId, dragType, clickTypeIn, player);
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
            ItemStack slotStack = viewSlot.getStack();
            ItemStack cursor = player.inventory.getItemStack();
            if (!slotStack.isEmpty()
                    && !viewSlot.canTakeStack(player)
                    && !cursor.isEmpty()
                    && viewSlot.isItemValid(cursor)
                    && ItemHandlerHelper.canItemStacksStack(slotStack, cursor)) {
                int requested = dragType == 0 ? cursor.getCount() : 1;
                int limit = viewSlot.getItemStackLimit(cursor);
                int space = Math.max(0, limit - slotStack.getCount());
                int toInsert = Math.min(requested, space);
                if (toInsert > 0) {
                    cursor.shrink(toInsert);
                    if (cursor.isEmpty()) {
                        player.inventory.setItemStack(ItemStack.EMPTY);
                    }
                    slotStack.grow(toInsert);
                    viewSlot.putStack(slotStack);
                }
                viewSlot.onSlotChanged();
                this.detectAndSendChanges();
                sendSlotAndCursor(player, slotId, viewSlot, true);
                return ItemStack.EMPTY;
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
        this.quickMoveTouchedViewSlot = false;
        ItemStack result;
        try {
            if (activeSwapProbe) {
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
        } finally {
            this.quickMoveTouchedViewSlot = false;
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
                int sum = stackInSlot.getCount() + stack.getCount();
                ItemStack updated = stackInSlot.copy();
                if (sum <= maxCount) {
                    stack.setCount(0);
                    updated.setCount(sum);
                    toSlot.putStack(updated);
                } else {
                    stack.shrink(maxCount - stackInSlot.getCount());
                    updated.setCount(maxCount);
                    toSlot.putStack(updated);
                }
                if (stack.isEmpty()) {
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
            toSlot.putStack(stack.splitStack(Math.min(stack.getCount(), maxCount)));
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
                    return stack;
                }
            }
        }
        return stack;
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
