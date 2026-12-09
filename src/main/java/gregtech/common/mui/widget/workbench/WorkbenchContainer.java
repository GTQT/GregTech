package gregtech.common.mui.widget.workbench;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketSetSlot;
import net.minecraftforge.items.ItemHandlerHelper;

import com.cleanroommc.modularui.screen.ModularContainer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

class WorkbenchContainer extends ModularContainer {

    private boolean dragTouchedViewSlot;
    private boolean authoritativeSyncArmed;

    @Override
    protected void resetDrag() {
        super.resetDrag();
        this.dragTouchedViewSlot = false;
    }

    @NotNull
    @Override
    public ItemStack slotClick(int slotId, int dragType, @NotNull ClickType clickTypeIn,
                               @NotNull EntityPlayer player) {
        if (clickTypeIn == ClickType.QUICK_CRAFT) {
            int dragEvent = Container.getDragEvent(dragType);
            if (dragEvent == 0) {
                this.dragTouchedViewSlot = false;
            } else if (dragEvent == 1 && getInventoryViewSlot(slotId) != null) {
                this.dragTouchedViewSlot = true;
            }
            boolean syncDrag = dragEvent == 2 && (this.dragTouchedViewSlot || this.authoritativeSyncArmed);
            ItemStack result = super.slotClick(slotId, dragType, clickTypeIn, player);
            if (syncDrag) {
                sendFullSync(player);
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

        ItemStack result = super.slotClick(slotId, dragType, clickTypeIn, player);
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
        } else if (clickTypeIn == ClickType.SWAP) {
            if (viewSlot != null || this.authoritativeSyncArmed) {
                sendFullSync(player);
            }
        } else if ((clickTypeIn == ClickType.QUICK_MOVE || clickTypeIn == ClickType.PICKUP_ALL) && slotId >= 0) {
            sendFullSync(player);
        }
        return result;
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
        if (player instanceof EntityPlayerMP mp && (mp.world == null || !mp.world.isRemote) && mp.connection != null) {
            return mp;
        }
        return null;
    }

    private void sendSlotAndCursor(EntityPlayer player, int slotId, Slot slot) {
        EntityPlayerMP mp = resolvePacketTarget(player);
        if (mp == null) {
            return;
        }
        this.authoritativeSyncArmed = true;
        mp.connection.sendPacket(new SPacketSetSlot(this.windowId, slotId, slot.getStack()));
        mp.connection.sendPacket(new SPacketSetSlot(-1, -1, mp.inventory.getItemStack()));
    }

    private void sendCursor(EntityPlayer player) {
        EntityPlayerMP mp = resolvePacketTarget(player);
        if (mp == null) {
            return;
        }
        this.authoritativeSyncArmed = true;
        mp.connection.sendPacket(new SPacketSetSlot(-1, -1, mp.inventory.getItemStack()));
    }

    private void sendFullSync(EntityPlayer player) {
        EntityPlayerMP mp = resolvePacketTarget(player);
        if (mp == null) {
            return;
        }
        this.authoritativeSyncArmed = true;
        mp.sendAllContents(this, this.getInventory());
    }
}
