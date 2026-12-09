package gregtech.api.transfer.item;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.transfer.transaction.TransactionContext;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Composite {@link TransactionalItemStorage} routing slot ranges across heterogeneous child storages
 * (e.g. internal inventory + chests + Storage Drawers adapters inside one {@link ItemHandlerList}).
 * Nested composites are flattened for O(log N) binary-search slot routing.
 */
public final class CompositeTransactionalItemStorage implements TransactionalItemStorage {

    private final Segment[] segments;
    private final int totalSlots;

    public CompositeTransactionalItemStorage(@NotNull List<? extends TransactionalItemStorage> children) {
        Objects.requireNonNull(children, "Children list must not be null.");
        List<Segment> built = new ArrayList<>(children.size());
        int offset = 0;
        for (int i = 0; i < children.size(); i++) {
            TransactionalItemStorage child = Objects.requireNonNull(children.get(i), "Child storage must not be null.");
            int childSlots = Math.max(0, child.getSlots());
            appendFlattened(built, child, offset, childSlots);
            offset += childSlots;
        }
        this.segments = built.toArray(new Segment[0]);
        this.totalSlots = offset;
    }

    private CompositeTransactionalItemStorage(@NotNull Segment[] segments, int totalSlots) {
        this.segments = segments;
        this.totalSlots = totalSlots;
    }

    /**
     * Recursively wraps every backing handler in {@code handlerList} using {@link TransactionalItemStorage#of(IItemHandler)},
     * preserving each backing handler's exact slot offset from {@link ItemHandlerList#getIndexOffset(IItemHandler)}.
     */
    @NotNull
    public static CompositeTransactionalItemStorage fromItemHandlerList(@NotNull ItemHandlerList handlerList) {
        Objects.requireNonNull(handlerList, "ItemHandlerList must not be null.");
        Collection<IItemHandler> backingHandlers = handlerList.getBackingHandlers();
        List<IndexedHandler> ordered = new ArrayList<>(backingHandlers.size());
        for (IItemHandler backing : backingHandlers) {
            int baseOffset = handlerList.getIndexOffset(backing);
            if (baseOffset >= 0) {
                ordered.add(new IndexedHandler(baseOffset, backing));
            }
        }
        ordered.sort(Comparator.comparingInt(h -> h.baseOffset));

        List<Segment> built = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            IndexedHandler entry = ordered.get(i);
            TransactionalItemStorage wrapped = TransactionalItemStorageRegistry.wrap(entry.handler);
            int childSlots = Math.min(handlerList.getSlotCount(entry.handler), Math.max(0, wrapped.getSlots()));
            appendFlattened(built, wrapped, entry.baseOffset, childSlots);
        }
        return new CompositeTransactionalItemStorage(built.toArray(new Segment[0]), Math.max(0, handlerList.getSlots()));
    }

    private static void appendFlattened(@NotNull List<Segment> out, @NotNull TransactionalItemStorage child,
                                        int baseOffset, int childSlots) {
        if (childSlots <= 0) {
            return;
        }
        if (child instanceof CompositeTransactionalItemStorage) {
            CompositeTransactionalItemStorage composite = (CompositeTransactionalItemStorage) child;
            for (Segment sub : composite.segments) {
                if (sub.startSlot >= childSlots) {
                    break;
                }
                int endSlot = Math.min(sub.endSlot, childSlots);
                if (endSlot > sub.startSlot) {
                    out.add(new Segment(baseOffset + sub.startSlot, baseOffset + endSlot, sub.storage));
                }
            }
        } else {
            out.add(new Segment(baseOffset, baseOffset + childSlots, child));
        }
    }

    /**
     * @return unmodifiable view of the flattened leaf child storages in slot order
     */
    @NotNull
    public List<TransactionalItemStorage> getChildren() {
        if (segments.length == 0) {
            return Collections.emptyList();
        }
        List<TransactionalItemStorage> list = new ArrayList<>(segments.length);
        for (Segment seg : segments) {
            list.add(seg.storage);
        }
        return Collections.unmodifiableList(list);
    }

    @Override
    public int getSlots() {
        return totalSlots;
    }

    @Override
    public int getSlotLimit(int slot) {
        Segment seg = findSegment(slot);
        return seg == null ? 0 : seg.storage.getSlotLimit(slot - seg.startSlot);
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        Segment seg = findSegment(slot);
        return seg == null ? ItemStack.EMPTY : seg.storage.getStackInSlot(slot - seg.startSlot);
    }

    @NotNull
    @Override
    public ItemStack extract(int slot, int amount, @NotNull TransactionContext transaction) {
        Transaction.validateActive(transaction);
        Segment seg = findSegment(slot);
        return seg == null ? ItemStack.EMPTY : seg.storage.extract(slot - seg.startSlot, amount, transaction);
    }

    @NotNull
    @Override
    public ItemStack insert(int slot, @NotNull ItemStack stack, @NotNull TransactionContext transaction) {
        Transaction.validateActive(transaction);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Segment seg = findSegment(slot);
        return seg == null ? stack.copy() : seg.storage.insert(slot - seg.startSlot, stack, transaction);
    }

    @NotNull
    @Override
    public List<ItemStack> drainRollbackOverflow() {
        List<ItemStack> overflow = null;
        for (Segment seg : segments) {
            List<ItemStack> childOverflow = seg.storage.drainRollbackOverflow();
            if (!childOverflow.isEmpty()) {
                if (overflow == null) {
                    overflow = new ArrayList<>(childOverflow.size());
                }
                overflow.addAll(childOverflow);
            }
        }
        return overflow == null ? Collections.emptyList() : overflow;
    }

    @Nullable
    private Segment findSegment(int slot) {
        if (slot < 0 || slot >= totalSlots || segments.length == 0) {
            return null;
        }
        int low = 0;
        int high = segments.length - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            Segment seg = segments[mid];
            if (slot < seg.startSlot) {
                high = mid - 1;
            } else if (slot >= seg.endSlot) {
                low = mid + 1;
            } else {
                return seg;
            }
        }
        return null;
    }

    private static final class Segment {

        final int startSlot;
        final int endSlot;
        final TransactionalItemStorage storage;

        Segment(int startSlot, int endSlot, @NotNull TransactionalItemStorage storage) {
            this.startSlot = startSlot;
            this.endSlot = endSlot;
            this.storage = storage;
        }
    }

    private static final class IndexedHandler {

        final int baseOffset;
        final IItemHandler handler;

        IndexedHandler(int baseOffset, @NotNull IItemHandler handler) {
            this.baseOffset = baseOffset;
            this.handler = handler;
        }
    }
}
