package gregtech.integration.baubles;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;

import baubles.api.cap.IBaublesItemHandler;
import org.jetbrains.annotations.NotNull;

/** Wrapped player inventory and Baubles inventory. */
public class BaublesWrappedInventory implements IInventory {

    private final IBaublesItemHandler handler;
    private final EntityPlayer player;

    public BaublesWrappedInventory(IBaublesItemHandler handler, EntityPlayer player) {
        this.handler = handler;
        this.player = player;
    }

    // wrap everything to check the baubles first, then the player inventory

    @Override
    public int getSizeInventory() {
        return BaublesInventoryHelper.totalSize(handler.getSlots(), player.inventory.getSizeInventory());
    }

    @Override
    public @NotNull ItemStack getStackInSlot(int index) {
        int baublesSlots = handler.getSlots();
        if (BaublesInventoryHelper.isBaubleSlot(index, baublesSlots)) {
            return handler.getStackInSlot(index);
        }
        int playerSlot = BaublesInventoryHelper.toPlayerSlot(index, baublesSlots, player.inventory.getSizeInventory());
        return playerSlot >= 0 ? player.inventory.getStackInSlot(playerSlot) : ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack decrStackSize(int index, int count) {
        int baublesSlots = handler.getSlots();
        if (BaublesInventoryHelper.isBaubleSlot(index, baublesSlots)) {
            return handler.extractItem(index, count, false);
        }
        int playerSlot = BaublesInventoryHelper.toPlayerSlot(index, baublesSlots, player.inventory.getSizeInventory());
        return playerSlot >= 0 ? player.inventory.decrStackSize(playerSlot, count) : ItemStack.EMPTY;
    }

    @Override
    public @NotNull ItemStack removeStackFromSlot(int index) {
        int baublesSlots = handler.getSlots();
        if (BaublesInventoryHelper.isBaubleSlot(index, baublesSlots)) {
            ItemStack out = handler.getStackInSlot(index);
            handler.setStackInSlot(index, ItemStack.EMPTY);
            return out;
        }
        int playerSlot = BaublesInventoryHelper.toPlayerSlot(index, baublesSlots, player.inventory.getSizeInventory());
        return playerSlot >= 0 ? player.inventory.removeStackFromSlot(playerSlot) : ItemStack.EMPTY;
    }

    @Override
    public void setInventorySlotContents(int index, @NotNull ItemStack stack) {
        int baublesSlots = handler.getSlots();
        if (BaublesInventoryHelper.isBaubleSlot(index, baublesSlots)) {
            handler.setStackInSlot(index, stack);
            return;
        }
        int playerSlot = BaublesInventoryHelper.toPlayerSlot(index, baublesSlots, player.inventory.getSizeInventory());
        if (playerSlot >= 0) {
            player.inventory.setInventorySlotContents(playerSlot, stack);
        }
    }

    @Override
    public boolean isItemValidForSlot(int index, @NotNull ItemStack stack) {
        int baublesSlots = handler.getSlots();
        if (BaublesInventoryHelper.isBaubleSlot(index, baublesSlots)) {
            return handler.isItemValidForSlot(index, stack, player);
        }
        int playerSlot = BaublesInventoryHelper.toPlayerSlot(index, baublesSlots, player.inventory.getSizeInventory());
        return playerSlot >= 0 && player.inventory.isItemValidForSlot(playerSlot, stack);
    }

    // less important overrides

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isEmpty() {
        return BaublesInventoryHelper.isInventoryEmpty(
                handler.getSlots(), handler::getStackInSlot, player.inventory.isEmpty());
    }

    @Override
    public void markDirty() {}

    @Override
    public boolean isUsableByPlayer(@NotNull EntityPlayer player) {
        return true;
    }

    @Override
    public void openInventory(@NotNull EntityPlayer player) {}

    @Override
    public void closeInventory(@NotNull EntityPlayer player) {}

    @Override
    public int getField(int id) {
        return 0;
    }

    @Override
    public void setField(int id, int value) {}

    @Override
    public int getFieldCount() {
        return 0;
    }

    @Override
    public void clear() {}

    @Override
    public @NotNull String getName() {
        return "GTWrappedBaublesInventory";
    }

    @Override
    public boolean hasCustomName() {
        return false;
    }

    @Override
    public @NotNull ITextComponent getDisplayName() {
        return new TextComponentString(getName());
    }
}
