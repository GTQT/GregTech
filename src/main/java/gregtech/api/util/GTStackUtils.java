package gregtech.api.util;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidTankList;
import gregtech.api.capability.impl.LargeSlotItemStackHandler;
import gregtech.api.unification.stack.ItemAndMetadata;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Range;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure stack, NBT, handler-view, and list-collapse helpers extracted from {@link GTUtility}.
 */
public final class GTStackUtils {

    public static final String NBT_EXACT_ITEM_COUNT = "ExactCount";

    private GTStackUtils() {}

    @NotNull
    public static NBTTagCompound writeItemStackWithIntCount(@NotNull ItemStack stack) {
        return writeItemStackWithIntCount(stack, new NBTTagCompound());
    }

    @NotNull
    public static NBTTagCompound writeItemStackWithIntCount(@NotNull ItemStack stack,
                                                            @NotNull NBTTagCompound tag) {
        stack.writeToNBT(tag);
        if (stack.isEmpty()) {
            tag.setByte("Count", (byte) 0);
            tag.removeTag(NBT_EXACT_ITEM_COUNT);
            return tag;
        }
        int count = stack.getCount();
        tag.setInteger(NBT_EXACT_ITEM_COUNT, count);
        if (count > Byte.MAX_VALUE) {
            tag.setByte("Count", (byte) 1);
        }
        return tag;
    }

    @NotNull
    public static ItemStack readItemStackWithIntCount(@NotNull NBTTagCompound tag) {
        ItemStack stack = new ItemStack(tag);
        if (tag.hasKey(NBT_EXACT_ITEM_COUNT, Constants.NBT.TAG_INT)) {
            int exactCount = tag.getInteger(NBT_EXACT_ITEM_COUNT);
            if (exactCount <= 0) {
                return ItemStack.EMPTY;
            }
            stack.setCount(exactCount);
        }
        return stack.isEmpty() ? ItemStack.EMPTY : stack;
    }

    public static void writeItems(IItemHandler handler, String tagName, NBTTagCompound tag) {
        NBTTagList tagList = new NBTTagList();
        for (int i = 0; i < handler.getSlots(); i++) {
            if (!handler.getStackInSlot(i).isEmpty()) {
                NBTTagCompound stackTag = new NBTTagCompound();
                stackTag.setInteger("Slot", i);
                handler.getStackInSlot(i).writeToNBT(stackTag);
                tagList.appendTag(stackTag);
            }
        }
        tag.setTag(tagName, tagList);
    }

    public static void readItems(IItemHandlerModifiable handler, String tagName, NBTTagCompound tag) {
        if (tag.hasKey(tagName)) {
            NBTTagList tagList = tag.getTagList(tagName, Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < tagList.tagCount(); i++) {
                int slot = tagList.getCompoundTagAt(i).getInteger("Slot");
                if (slot >= 0 && slot < handler.getSlots()) {
                    handler.setStackInSlot(slot, new ItemStack(tagList.getCompoundTagAt(i)));
                }
            }
        }
    }

    public static List<ItemStack> itemHandlerToList(IItemHandlerModifiable inputs) {
        return new AbstractList<ItemStack>() {

            @Override
            public ItemStack set(int index, ItemStack element) {
                ItemStack oldStack = inputs.getStackInSlot(index);
                inputs.setStackInSlot(index, element == null ? ItemStack.EMPTY : element);
                return oldStack;
            }

            @Override
            public ItemStack get(int index) {
                return inputs.getStackInSlot(index);
            }

            @Override
            public int size() {
                return inputs.getSlots();
            }
        };
    }

    public static List<FluidStack> fluidHandlerToList(IMultipleTankHandler fluidInputs) {
        List<IMultipleTankHandler.ITankEntry> backedList = fluidInputs.getFluidTanks();
        return new AbstractList<FluidStack>() {

            @Override
            public FluidStack set(int index, FluidStack element) {
                IFluidTank fluidTank = backedList.get(index).getDelegate();
                FluidStack oldStack = fluidTank.getFluid();
                if (fluidTank instanceof FluidTank) {
                    ((FluidTank) fluidTank).setFluid(element);
                }
                return oldStack;
            }

            @Override
            public FluidStack get(int index) {
                return backedList.get(index).getFluid();
            }

            @Override
            public int size() {
                return backedList.size();
            }
        };
    }

    public static @NotNull NBTTagCompound getOrCreateNbtCompound(@NotNull ItemStack stack) {
        NBTTagCompound compound = stack.getTagCompound();
        if (compound == null) {
            compound = new NBTTagCompound();
            stack.setTagCompound(compound);
        }
        return compound;
    }

    public static @NotNull List<@NotNull ItemStack> copyStackList(@NotNull List<@NotNull ItemStack> itemStacks) {
        List<ItemStack> list = new ArrayList<>(itemStacks.size());
        for (ItemStack itemStack : itemStacks) {
            list.add(copy(itemStack));
        }
        return list;
    }

    public static @NotNull List<@NotNull FluidStack> copyFluidList(@NotNull List<@NotNull FluidStack> fluidStacks) {
        List<FluidStack> list = new ArrayList<>(fluidStacks.size());
        for (FluidStack stack : fluidStacks) {
            list.add(stack.copy());
        }
        return list;
    }

    public static @NotNull ItemStack copy(@NotNull ItemStack stack) {
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    @NotNull
    public static ItemStack copy(int newCount, @NotNull ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack copy = stack.copy();
        copy.setCount(newCount);
        return copy;
    }

    @NotNull
    public static ItemStack copyFirst(@NotNull ItemStack... stacks) {
        if (stacks.length == 0) {
            throw new IllegalArgumentException("Empty ItemStack candidates");
        }
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                return stack.copy();
            }
        }
        return ItemStack.EMPTY;
    }

    @NotNull
    public static ItemStack copyFirst(int newCount, @NotNull ItemStack... stacks) {
        if (stacks.length == 0) {
            throw new IllegalArgumentException("Empty ItemStack candidates");
        }
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                ItemStack copy = stack.copy();
                copy.setCount(newCount);
                return copy;
            }
        }
        return ItemStack.EMPTY;
    }

    public static void collapseFluidTankContents(FluidTankList fluidInventory) {
        List<FluidStack> fluidContents = new ArrayList<>();
        for (IFluidTank tank : fluidInventory.getFluidTanks()) {
            FluidStack drained = tank.drain(tank.getCapacity(), true);
            if (!isEmpty(drained)) {
                fluidContents.add(drained);
            }
        }
        for (FluidStack fluidStack : fluidContents) {
            int remainingAmount = fluidStack.amount;
            for (IFluidTank tank : fluidInventory.getFluidTanks()) {
                if (remainingAmount <= 0) break;
                FluidStack tankFluid = tank.getFluid();
                if (tankFluid != null && tankFluid.isFluidEqual(fluidStack)) {
                    int fillableAmount = Math.min(remainingAmount, tank.getCapacity() - tankFluid.amount);
                    if (fillableAmount > 0) {
                        int filled = tank.fill(new FluidStack(fluidStack, fillableAmount), true);
                        remainingAmount -= Math.max(0, filled);
                    }
                }
            }
            for (IFluidTank tank : fluidInventory.getFluidTanks()) {
                if (remainingAmount <= 0) break;
                if (tank.getFluid() == null) {
                    int fillableAmount = Math.min(remainingAmount, tank.getCapacity());
                    if (fillableAmount > 0) {
                        int filled = tank.fill(new FluidStack(fluidStack, fillableAmount), true);
                        remainingAmount -= Math.max(0, filled);
                    }
                }
            }
            if (remainingAmount > 0) {
                GTLog.logger.error("Failed to re-insert {} mB of {} while collapsing FluidTankList",
                        remainingAmount, fluidStack.getFluid().getName());
            }
        }
    }

    public static <T> @Nullable T getOrWildcardMeta(@NotNull Map<ItemAndMetadata, T> map,
                                                    @NotNull ItemAndMetadata key) {
        T t = map.get(key);
        if (t != null) {
            return t;
        }
        if (key.isWildcard()) {
            return null;
        }
        return map.get(key.toWildcard());
    }

    public static void collapseItemList(@NotNull List<ItemStack> stacks,
                                        @Range(from = 1, to = Integer.MAX_VALUE) int maxStackSize,
                                        boolean removeEmpty) {
        stacks.removeIf(Objects::isNull);
        Hash.Strategy<ItemStack> stackStrategy = ItemStackHashStrategy.comparingAllButCount();
        for (int checkingSlot = 0; checkingSlot < stacks.size(); checkingSlot++) {
            ItemStack stackToCheck = stacks.get(checkingSlot);
            if (stackToCheck.isEmpty() || stackToCheck.getCount() >= maxStackSize) continue;
            for (int collapsingSlot = stacks.size() - 1; collapsingSlot > checkingSlot; collapsingSlot--) {
                ItemStack collapsingStack = stacks.get(collapsingSlot);
                if (collapsingStack.isEmpty()) continue;
                if (stackStrategy.equals(stackToCheck, collapsingStack)) {
                    int toTransfer = Math.min(maxStackSize - stackToCheck.getCount(), collapsingStack.getCount());
                    stackToCheck.grow(toTransfer);
                    collapsingStack.shrink(toTransfer);
                }
            }
        }
        if (removeEmpty) {
            stacks.removeIf(ItemStack::isEmpty);
        }
    }

    public static void collapseItemList(List<ItemStack> stacks) {
        collapseItemList(stacks, Integer.MAX_VALUE, true);
    }

    public static void collapseFluidList(@NotNull List<FluidStack> stacks,
                                         @Range(from = 1, to = Integer.MAX_VALUE) int maxStackSize,
                                         boolean removeEmpty) {
        stacks.removeIf(Objects::isNull);
        for (int checkingSlot = 0; checkingSlot < stacks.size(); checkingSlot++) {
            FluidStack stackToCheck = stacks.get(checkingSlot);
            if (stackToCheck.amount < 1 || stackToCheck.amount >= maxStackSize) continue;
            for (int collapsingSlot = stacks.size() - 1; collapsingSlot > checkingSlot; collapsingSlot--) {
                FluidStack collapsingStack = stacks.get(collapsingSlot);
                if (collapsingStack.amount < 1) continue;
                if (FluidStackHashStrategy.comparingAllButAmount().equals(stackToCheck, collapsingStack)) {
                    int toTransfer = Math.min(maxStackSize - stackToCheck.amount, collapsingStack.amount);
                    stackToCheck.amount += toTransfer;
                    collapsingStack.amount -= toTransfer;
                }
            }
        }
        if (removeEmpty) {
            stacks.removeIf(stack -> stack.amount < 1);
        }
    }

    public static void collapseFluidList(List<FluidStack> stacks) {
        collapseFluidList(stacks, Integer.MAX_VALUE, true);
    }

    public static boolean areFluidStacksEqual(@Nullable FluidStack a, @Nullable FluidStack b) {
        if (a == b) return true;
        if (a == null) return false;
        return a.isFluidEqual(b);
    }

    @Nullable
    public static FluidStack copy(int newCount, @Nullable FluidStack stack) {
        if (isEmpty(stack)) return null;
        FluidStack copy = stack.copy();
        copy.amount = newCount;
        return copy;
    }

    @Nullable
    public static FluidStack copy(@Nullable FluidStack stack) {
        if (isEmpty(stack)) return null;
        return stack.copy();
    }

    public static boolean isEmpty(FluidStack stack) {
        return stack == null || stack.amount <= 0;
    }

    public static void collapseInventorySlotContents(IItemHandlerModifiable inventory) {
        Object2IntMap<ItemStack> inventoryContents = GTHashMaps.fromItemHandler(inventory, true);
        List<ItemStack> inventoryItemContents = new ArrayList<>();
        for (Object2IntMap.Entry<ItemStack> e : inventoryContents.object2IntEntrySet()) {
            ItemStack stack = e.getKey();
            int count = e.getIntValue();
            int maxStackSize = inventory instanceof LargeSlotItemStackHandler ?
                    Integer.MAX_VALUE : Math.max(1, stack.getMaxStackSize());
            while (count >= maxStackSize) {
                ItemStack copy = stack.copy();
                copy.setCount(maxStackSize);
                inventoryItemContents.add(copy);
                count -= maxStackSize;
            }
            if (count > 0) {
                ItemStack copy = stack.copy();
                copy.setCount(count);
                inventoryItemContents.add(copy);
            }
        }
        for (int i = 0; i < inventory.getSlots(); i++) {
            inventory.setStackInSlot(i, i >= inventoryItemContents.size() ? ItemStack.EMPTY : inventoryItemContents.get(i));
        }
    }

    public static boolean hasMatchingItem(ItemStack targetItem, IItemHandlerModifiable importItems) {
        for (int slot = 0; slot < importItems.getSlots(); slot++) {
            ItemStack slotStack = importItems.getStackInSlot(slot);
            if (!slotStack.isEmpty() && slotStack.isItemEqual(targetItem)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasMatchingFluid(FluidStack targetFluid, FluidTankList fluidTankList) {
        for (IFluidTank tank : fluidTankList) {
            FluidStack tankFluid = tank.getFluid();
            if (tankFluid != null && tankFluid.isFluidEqual(targetFluid)) {
                return true;
            }
        }
        return false;
    }

    public static <T> @NotNull List<T> unmodifiableOrEmpty(@Nullable List<T> sourceList) {
        return sourceList == null ? Collections.emptyList() : Collections.unmodifiableList(sourceList);
    }
}
