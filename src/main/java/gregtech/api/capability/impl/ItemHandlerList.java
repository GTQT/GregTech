package gregtech.api.capability.impl;

import gregtech.api.capability.IMultipleNotifiableHandler;
import gregtech.api.capability.INotifiableHandler;
import gregtech.api.capability.ISlotModifiableHandler;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.VanillaHopperItemHandler;

import com.google.common.collect.ImmutableList;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntArrayMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Efficiently delegates calls into multiple item handlers.
 * 使用惰性构建策略：构造时仅记录 handler 列表和偏移量，
 * handlerBySlotIndex 延迟到首次按 slot 访问时才填充。
 */
public class ItemHandlerList implements IItemHandlerModifiable, IMultipleNotifiableHandler, ISlotModifiableHandler {

    private Int2ObjectMap<IItemHandler> handlerBySlotIndex;
    private final IItemHandler[] handlers;
    private final int[] baseOffsets;
    private final int[] slotCounts;
    private final Object2IntMap<IItemHandler> baseIndexOffset;
    private final @Nullable Reference2IntOpenHashMap<IItemHandler> handlerIndices;
    private final Collection<IItemHandler> backingHandlersView;
    private final List<INotifiableHandler> backingNotifiers;
    /** 缓存的总槽位数，在构造函数中计算 */
    private final int totalSlots;

    public ItemHandlerList(@NotNull IItemHandler @NotNull... handlers) {
        this(Arrays.asList(handlers));
    }

    public ItemHandlerList(@NotNull List<? extends @NotNull IItemHandler> itemHandlerList) {
        int size = itemHandlerList.size();
        this.handlers = new IItemHandler[size];
        this.baseOffsets = new int[size];
        this.slotCounts = new int[size];
        // Index repeated lookups by reference so large lists avoid linear scans.
        this.handlerIndices = size > 16 ? new Reference2IntOpenHashMap<>(size) : null;
        if (handlerIndices != null) handlerIndices.defaultReturnValue(-1);
        // Validate distinct wrappers by equality at construction only; populate backing arrays
        // directly for large lists to avoid quadratic scans during construction.
        ObjectOpenHashSet<IItemHandler> distinct = handlerIndices == null ? null : new ObjectOpenHashSet<>(size);
        this.baseIndexOffset = new Object2IntArrayMap<>(this.handlers, this.baseOffsets, distinct == null ? 0 : size);
        this.baseIndexOffset.defaultReturnValue(-1);

        int currentSlotIndex = 0;
        int index = 0;
        ImmutableList.Builder<INotifiableHandler> notifiers = ImmutableList.builder();
        for (IItemHandler itemHandler : itemHandlerList) {
            Objects.requireNonNull(itemHandler, "Handler passed to ItemHandlerList was null.");
            if (distinct == null ? baseIndexOffset.containsKey(itemHandler) : !distinct.add(itemHandler)) {
                throw new IllegalArgumentException("Attempted to add item handler " + itemHandler + " twice");
            }
            int slots = Math.max(0, itemHandler.getSlots());
            if (handlerIndices == null) {
                baseIndexOffset.put(itemHandler, currentSlotIndex);
            } else {
                handlers[index] = itemHandler;
                baseOffsets[index] = currentSlotIndex;
                handlerIndices.put(itemHandler, index);
            }
            this.slotCounts[index++] = slots;
            currentSlotIndex += slots;
            if (itemHandler instanceof INotifiableHandler notifiableHandler) {
                notifiers.add(notifiableHandler);
            }
        }
        this.totalSlots = currentSlotIndex;
        this.backingHandlersView = Collections.unmodifiableList(Arrays.asList(this.handlers));
        this.backingNotifiers = notifiers.build();
    }

    /**
     * 惰性构建 handlerBySlotIndex，仅在首次按 slot 访问时执行。
     */
    private void ensureSlotIndexBuilt() {
        if (handlerBySlotIndex != null) return;
        handlerBySlotIndex = new Int2ObjectOpenHashMap<>(totalSlots);
        for (int i = 0; i < handlers.length; i++) {
            IItemHandler handler = handlers[i];
            int baseIndex = baseOffsets[i];
            int slotsCount = slotCounts[i];
            for (int slotIndex = 0; slotIndex < slotsCount; slotIndex++) {
                handlerBySlotIndex.put(baseIndex + slotIndex, handler);
            }
        }
    }

    public int getIndexOffset(IItemHandler handler) {
        return offsetOf(handler);
    }

    private int offsetOf(IItemHandler handler) {
        int index = handlerIndices == null ? -1 : handlerIndices.getInt(handler);
        if (index >= 0) return baseOffsets[index];
        // Preserve equality-based lookup for an equivalent wrapper supplied by an external caller.
        return baseIndexOffset.getInt(handler);
    }

    public int getSlotCount(IItemHandler handler) {
        if (handler == null) return 0;
        int index = handlerIndices == null ? -1 : handlerIndices.getInt(handler);
        if (index >= 0) return slotCounts[index];
        for (int i = 0; i < handlers.length; i++) {
            if (Objects.equals(handlers[i], handler)) {
                return slotCounts[i];
            }
        }
        return 0;
    }

    public static boolean isSlotModifiable(@Nullable IItemHandler handler, int slot) {
        if (handler == null || slot < 0 || slot >= handler.getSlots()) return false;
        if (!(handler instanceof IItemHandlerModifiable)) return false;
        if (handler instanceof ISlotModifiableHandler modifiable) return modifiable.isSlotModifiable(slot);
        return true;
    }

    public static boolean isSlotInsertReversible(@Nullable IItemHandler handler, int slot) {
        if (handler == null || slot < 0 || slot >= handler.getSlots()) return false;
        if (handler instanceof ISlotModifiableHandler modifiable) return modifiable.isSlotInsertReversible(slot);
        return handler instanceof IItemHandlerModifiable;
    }

    @Nullable
    private IItemHandler resolveChildHandler(int slot) {
        if (invalidSlot(slot)) return null;
        ensureSlotIndexBuilt();
        return handlerBySlotIndex.get(slot);
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        IItemHandler itemHandler = resolveChildHandler(slot);
        if (itemHandler == null) return false;
        return isSlotModifiable(itemHandler, slot - offsetOf(itemHandler));
    }

    @Override
    public boolean isSlotInsertReversible(int slot) {
        IItemHandler itemHandler = resolveChildHandler(slot);
        if (itemHandler == null) return false;
        return isSlotInsertReversible(itemHandler, slot - offsetOf(itemHandler));
    }

    @Override
    public int getSlots() {
        return totalSlots;
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (invalidSlot(slot)) return;
        ensureSlotIndexBuilt();
        IItemHandler itemHandler = handlerBySlotIndex.get(slot);
        if (itemHandler == null) return;
        int actualSlot = slot - offsetOf(itemHandler);
        if (actualSlot < 0 || actualSlot >= itemHandler.getSlots()) return;
        if (itemHandler.getClass() == VanillaHopperItemHandler.class) {
            // InvWrapper's direct setter skips markDirty. Compare the stored result after the hopper clamps it.
            VanillaHopperItemHandler hopper = (VanillaHopperItemHandler) itemHandler;
            ItemStack previous = hopper.getStackInSlot(actualSlot);
            // The hopper can clamp the supplied stack in place, including the live stack from this slot.
            if (previous == stack) previous = previous.copy();
            hopper.setStackInSlot(actualSlot, stack);
            if (!ItemStack.areItemStacksEqual(previous, hopper.getStackInSlot(actualSlot))) {
                hopper.getInv().markDirty();
            }
        } else if (itemHandler instanceof IItemHandlerModifiable modifiable) {
            modifiable.setStackInSlot(actualSlot, stack);
        } else {
            throw new UnsupportedOperationException(
                    "Cannot setStackInSlot on non-modifiable backing handler " +
                            itemHandler.getClass().getName() + " at slot " + actualSlot);
        }
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        if (invalidSlot(slot)) return ItemStack.EMPTY;
        ensureSlotIndexBuilt();
        IItemHandler itemHandler = handlerBySlotIndex.get(slot);
        if (itemHandler == null) return ItemStack.EMPTY;
        int actualSlot = slot - offsetOf(itemHandler);
        if (actualSlot < 0 || actualSlot >= itemHandler.getSlots()) return ItemStack.EMPTY;
        return itemHandler.getStackInSlot(actualSlot);
    }

    @Override
    public int getSlotLimit(int slot) {
        if (invalidSlot(slot)) return 0;
        ensureSlotIndexBuilt();
        IItemHandler itemHandler = handlerBySlotIndex.get(slot);
        if (itemHandler == null) return 0;
        int actualSlot = slot - offsetOf(itemHandler);
        if (actualSlot < 0 || actualSlot >= itemHandler.getSlots()) return 0;
        return itemHandler.getSlotLimit(actualSlot);
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (invalidSlot(slot)) return stack;
        ensureSlotIndexBuilt();
        IItemHandler itemHandler = handlerBySlotIndex.get(slot);
        if (itemHandler == null) return stack;
        int actualSlot = slot - offsetOf(itemHandler);
        if (actualSlot < 0 || actualSlot >= itemHandler.getSlots()) return stack;
        return itemHandler.insertItem(actualSlot, stack, simulate);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (invalidSlot(slot)) return ItemStack.EMPTY;
        ensureSlotIndexBuilt();
        IItemHandler itemHandler = handlerBySlotIndex.get(slot);
        if (itemHandler == null) return ItemStack.EMPTY;
        int actualSlot = slot - offsetOf(itemHandler);
        if (actualSlot < 0 || actualSlot >= itemHandler.getSlots()) return ItemStack.EMPTY;
        return itemHandler.extractItem(actualSlot, amount, simulate);
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        if (invalidSlot(slot)) return false;
        ensureSlotIndexBuilt();
        IItemHandler itemHandler = handlerBySlotIndex.get(slot);
        if (itemHandler == null) return false;
        int actualSlot = slot - offsetOf(itemHandler);
        if (actualSlot < 0 || actualSlot >= itemHandler.getSlots()) return false;
        return itemHandler.isItemValid(actualSlot, stack);
    }

    @NotNull
    public Collection<IItemHandler> getBackingHandlers() {
        return backingHandlersView;
    }

    @Override
    public @NotNull Collection<INotifiableHandler> getBackingNotifiers() {
        return backingNotifiers;
    }


    private boolean invalidSlot(int slot) {
        return slot < 0 || slot >= this.getSlots();
    }
}
