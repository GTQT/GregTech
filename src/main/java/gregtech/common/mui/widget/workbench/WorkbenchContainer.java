package gregtech.common.mui.widget.workbench;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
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

import java.util.Objects;

class WorkbenchContainer extends ModularContainer {

    private static final int OFFHAND_INVENTORY_INDEX = 40;
    private final IntList dragSlotIds = new IntArrayList();
    private boolean dragTouchedViewSlot;
    private boolean authoritativeSyncArmed;

    @Override
    protected void resetDrag() {
        super.resetDrag();
        this.dragTouchedViewSlot = false;
        this.dragSlotIds.clear();
    }

    @NotNull
    @Override
    public ItemStack slotClick(int slotId, int dragType, @NotNull ClickType clickTypeIn,
                               @NotNull EntityPlayer player) {
        if (clickTypeIn == ClickType.QUICK_CRAFT) {
            int dragEvent = Container.getDragEvent(dragType);
            if (dragEvent == 0) {
                this.dragTouchedViewSlot = false;
                this.dragSlotIds.clear();
            } else if (dragEvent == 1 && getSlotOrNull(slotId) != null) {
                if (!this.dragSlotIds.contains(slotId)) {
                    this.dragSlotIds.add(slotId);
                }
                if (getInventoryViewSlot(slotId) != null) {
                    this.dragTouchedViewSlot = true;
                }
            }
            boolean syncDrag = dragEvent == 2 && (this.dragTouchedViewSlot || this.authoritativeSyncArmed);
            int[] draggedSlotIds = syncDrag ? this.dragSlotIds.toIntArray() : null;
            ItemStack result = delegateSlotClick(slotId, dragType, clickTypeIn, player);
            if (syncDrag) {
                sendSlotsAndCursor(player, draggedSlotIds);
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
                sendSlotAndCursor(player, slotId, viewSlot);
                return ItemStack.EMPTY;
            }
        }

        boolean isSwap = clickTypeIn == ClickType.SWAP;
        boolean canSyncSwap = isSwap && canSendSyncPackets(player);
        boolean syncSwap = isSwap && (viewSlot != null || this.authoritativeSyncArmed);
        ItemStack[] beforePlayerStacks = syncSwap && canSyncSwap
                ? snapshotPlayerStacks(player)
                : null;
        ItemStack beforeOffhand = canSyncSwap
                ? player.inventory.offHandInventory.get(0).copy()
                : null;
        boolean activeSwapProbe = viewSlot != null && this.acc().getDragEvent() == 0
                && ((clickTypeIn == ClickType.PICKUP && (dragType == 0 || dragType == 1))
                        || (isSwap && dragType >= 0 && dragType < 9));
        ItemStack result;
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
        if (clickTypeIn == ClickType.PICKUP || clickTypeIn == ClickType.THROW) {
            if (viewSlot != null) {
                sendSlotAndCursor(player, slotId, viewSlot);
            } else if (this.authoritativeSyncArmed) {
                Slot slot = getSlotOrNull(slotId);
                if (slot != null) {
                    sendSlotAndCursor(player, slotId, slot);
                } else {
                    sendCursor(player);
                }
            }
        } else if (clickTypeIn == ClickType.CLONE) {
            if (this.authoritativeSyncArmed) {
                sendCursor(player);
            }
        } else if (isSwap) {
            if (beforePlayerStacks != null) {
                sendSwapSync(player, slotId, dragType, beforePlayerStacks, beforeOffhand);
            } else if (canSyncSwap && beforeOffhand != null) {
                sendOffhandIfChanged(player, beforeOffhand);
            }
        } else if ((clickTypeIn == ClickType.QUICK_MOVE || clickTypeIn == ClickType.PICKUP_ALL) && slotId >= 0) {
            sendFullSync(player);
        }
        return result;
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
                ItemStack stackInSlot = toSlot.getStack();
                if (stackInSlot.isEmpty() || !ItemHandlerHelper.canItemStacksStack(stack, stackInSlot)) {
                    continue;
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
            if (!stackInSlot.isEmpty() || !toSlot.isItemValid(stack)) {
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

    private void sendSlotsAndCursor(EntityPlayer player, int[] slotIds) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        this.authoritativeSyncArmed = true;
        for (int id : slotIds) {
            Slot slot = getSlotOrNull(id);
            if (slot != null) {
                sendSlotPacket(player, this.windowId, id, slot.getStack());
            }
        }
        sendSlotPacket(player, -1, -1, player.inventory.getItemStack());
    }

    private void sendSwapSync(EntityPlayer player, int slotId, int dragType, ItemStack[] beforePlayerStacks,
                              @Nullable ItemStack beforeOffhand) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        this.authoritativeSyncArmed = true;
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
        sendSlotPacket(player, -1, -1, player.inventory.getItemStack());
    }

    private void sendOffhandIfChanged(@NotNull EntityPlayer player, @NotNull ItemStack beforeOffhand) {
        ItemStack afterOffhand = player.inventory.offHandInventory.get(0);
        if (!ItemStack.areItemStacksEqual(beforeOffhand, afterOffhand)) {
            sendSlotPacket(player, -2, OFFHAND_INVENTORY_INDEX, afterOffhand);
        }
    }

    private void sendSlotAndCursor(EntityPlayer player, int slotId, Slot slot) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        this.authoritativeSyncArmed = true;
        sendSlotPacket(player, this.windowId, slotId, slot.getStack());
        sendSlotPacket(player, -1, -1, player.inventory.getItemStack());
    }

    private void sendCursor(EntityPlayer player) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        this.authoritativeSyncArmed = true;
        sendSlotPacket(player, -1, -1, player.inventory.getItemStack());
    }

    private void sendFullSync(EntityPlayer player) {
        if (!canSendSyncPackets(player)) {
            return;
        }
        this.authoritativeSyncArmed = true;
        sendAllContentsPacket(player);
    }
}
