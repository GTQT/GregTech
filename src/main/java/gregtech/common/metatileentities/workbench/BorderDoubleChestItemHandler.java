package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

final class BorderDoubleChestItemHandler implements IItemHandlerModifiable, ISlotModifiableHandler {

    private static final int CHEST_SLOTS = 27;
    private static final int TOTAL_SLOTS = CHEST_SLOTS * 2;

    private final World world;
    private final BlockPos upperPos;
    private final WeakReference<TileEntityChest> upperRef;
    private final BlockPos lowerPos;
    private final WeakReference<TileEntityChest> lowerRef;

    BorderDoubleChestItemHandler(@NotNull World world, @NotNull BlockPos upperPos, @NotNull TileEntityChest upper,
                                 @NotNull BlockPos lowerPos, @NotNull TileEntityChest lower) {
        this.world = world;
        this.upperPos = upperPos.toImmutable();
        this.upperRef = new WeakReference<>(upper);
        this.lowerPos = lowerPos.toImmutable();
        this.lowerRef = new WeakReference<>(lower);
    }

    @Nullable
    private TileEntityChest getLiveChest(boolean accessingUpper) {
        TileEntityChest chest = (accessingUpper ? upperRef : lowerRef).get();
        if (chest == null || chest.isInvalid()) {
            return null;
        }
        BlockPos pos = accessingUpper ? upperPos : lowerPos;
        if (world == null || pos == null || !world.isBlockLoaded(pos, false) || world.getTileEntity(pos) != chest) {
            return null;
        }
        return chest;
    }

    @Nullable
    private IItemHandler getLiveSingleHandler(boolean accessingUpper) {
        TileEntityChest chest = getLiveChest(accessingUpper);
        return chest != null ? chest.getSingleChestHandler() : null;
    }

    private void notifyPartner(boolean accessedUpper) {
        TileEntityChest partner = getLiveChest(!accessedUpper);
        if (partner != null) {
            partner.markDirty();
        }
    }

    @Override
    public int getSlots() {
        return TOTAL_SLOTS;
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        if (slot < 0 || slot >= TOTAL_SLOTS) {
            return false;
        }
        boolean accessingUpper = slot < CHEST_SLOTS;
        int localSlot = accessingUpper ? slot : slot - CHEST_SLOTS;
        IItemHandler handler = getLiveSingleHandler(accessingUpper);
        return ItemHandlerList.isSlotModifiable(handler, localSlot);
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= TOTAL_SLOTS) {
            return ItemStack.EMPTY;
        }
        boolean accessingUpper = slot < CHEST_SLOTS;
        int localSlot = accessingUpper ? slot : slot - CHEST_SLOTS;
        IItemHandler handler = getLiveSingleHandler(accessingUpper);
        if (handler == null || localSlot >= handler.getSlots()) {
            return ItemStack.EMPTY;
        }
        return handler.getStackInSlot(localSlot);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (slot < 0 || slot >= TOTAL_SLOTS) {
            return;
        }
        boolean accessingUpper = slot < CHEST_SLOTS;
        int localSlot = accessingUpper ? slot : slot - CHEST_SLOTS;
        IItemHandler handler = getLiveSingleHandler(accessingUpper);
        if (!(handler instanceof IItemHandlerModifiable modifiable) || localSlot >= handler.getSlots()) {
            return;
        }
        modifiable.setStackInSlot(localSlot, stack);
        notifyPartner(accessingUpper);
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (slot < 0 || slot >= TOTAL_SLOTS) {
            return stack;
        }
        boolean accessingUpper = slot < CHEST_SLOTS;
        int localSlot = accessingUpper ? slot : slot - CHEST_SLOTS;
        IItemHandler handler = getLiveSingleHandler(accessingUpper);
        if (handler == null || localSlot >= handler.getSlots()) {
            return stack;
        }
        int starting = stack.getCount();
        ItemStack remaining = handler.insertItem(localSlot, stack, simulate);
        if (!simulate && remaining.getCount() != starting) {
            notifyPartner(accessingUpper);
        }
        return remaining;
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0 || slot < 0 || slot >= TOTAL_SLOTS) {
            return ItemStack.EMPTY;
        }
        boolean accessingUpper = slot < CHEST_SLOTS;
        int localSlot = accessingUpper ? slot : slot - CHEST_SLOTS;
        IItemHandler handler = getLiveSingleHandler(accessingUpper);
        if (handler == null || localSlot >= handler.getSlots()) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted = handler.extractItem(localSlot, amount, simulate);
        if (!simulate && !extracted.isEmpty()) {
            notifyPartner(accessingUpper);
        }
        return extracted;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot < 0 || slot >= TOTAL_SLOTS) {
            return 0;
        }
        boolean accessingUpper = slot < CHEST_SLOTS;
        int localSlot = accessingUpper ? slot : slot - CHEST_SLOTS;
        IItemHandler handler = getLiveSingleHandler(accessingUpper);
        if (handler == null || localSlot >= handler.getSlots()) {
            return 0;
        }
        return handler.getSlotLimit(localSlot);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        if (slot < 0 || slot >= TOTAL_SLOTS) {
            return false;
        }
        boolean accessingUpper = slot < CHEST_SLOTS;
        int localSlot = accessingUpper ? slot : slot - CHEST_SLOTS;
        IItemHandler handler = getLiveSingleHandler(accessingUpper);
        return handler != null && localSlot < handler.getSlots() && handler.isItemValid(localSlot, stack);
    }
}
