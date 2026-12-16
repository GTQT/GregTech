package gregtech.integration.storagedrawers;

import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.SnapshotParticipant;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.transfer.transaction.TransactionContext;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Transactional {@link TransactionalItemStorage} adapter for Storage Drawers 1.12.2 {@code DrawerItemHandler}.
 * <p>
 * Understands virtual input slot {@code 0}, accessible slot remapping ({@code getAccessibleDrawerSlots}),
 * standard {@code IDrawer} slots (including {@code >64} capacities and {@code maxStackSize == 1} stacks),
 * and shared-pool {@code IFractionalDrawer} groups (Compacting Drawers — including multiple compacting drawers
 * behind a single {@code TileEntityController} or {@code TileEntitySlave}).
 * <p>
 * All reads and mutations during a {@link Transaction} operate solely on an isolated in-memory snapshot;
 * zero mutations touch the real Storage Drawers tile until outermost {@link #tryFinalCommit()}.
 */
public class StorageDrawersTransactionalStorage
        extends SnapshotParticipant<StorageDrawersTransactionalStorage.OverlaySnapshot>
        implements TransactionalItemStorage {

    private static final OverlaySnapshot CLEAN_SNAPSHOT = new OverlaySnapshot(null, null);

    private final IItemHandler backing;
    private final Object drawerGroup;
    private final StorageDrawersReflector reflector;
    private final TransactionContext.OuterCloseCallback outerCleanup = result -> clearTransactionState();

    private @Nullable OverlayState overlay;
    private @Nullable List<AppliedChange> committedChanges;
    private @Nullable List<ItemStack> rollbackOverflow;

    StorageDrawersTransactionalStorage(@NotNull IItemHandler backing, @NotNull Object drawerGroup,
                                       @NotNull StorageDrawersReflector reflector) {
        this.backing = Objects.requireNonNull(backing, "Backing IItemHandler must not be null.");
        this.drawerGroup = Objects.requireNonNull(drawerGroup, "IDrawerGroup must not be null.");
        this.reflector = Objects.requireNonNull(reflector, "StorageDrawersReflector must not be null.");
    }

    @NotNull
    public IItemHandler getBacking() {
        return backing;
    }

    @Override
    public int getSlots() {
        if (overlay != null) {
            return overlay.slots.length + 1;
        }
        return reflector.getDrawerCount(drawerGroup) + 1;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot < 0 || slot >= getSlots()) {
            return 0;
        }
        if (slot == 0) {
            return Integer.MAX_VALUE;
        }
        if (overlay != null) {
            SlotEntry entry = overlay.slots[slot - 1];
            if (entry.pool != null) {
                return entry.pool.getSlotLimit(entry.memberIndex, reflector);
            }
            if (entry.standard != null) {
                return entry.standard.getSlotLimit(reflector);
            }
            return 0;
        }
        Object drawer = resolveLiveDrawer(slot - 1);
        if (drawer == null || !reflector.isEnabled(drawer)) {
            return 0;
        }
        if (reflector.isEmpty(drawer)) {
            return reflector.getMaxCapacity(drawer, ItemStack.EMPTY);
        }
        return reflector.getMaxCapacity(drawer);
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot <= 0 || slot >= getSlots()) {
            return ItemStack.EMPTY;
        }
        if (overlay == null) {
            ItemStack live = backing.getStackInSlot(slot);
            return live.isEmpty() ? ItemStack.EMPTY : live.copy();
        }
        SlotEntry entry = overlay.slots[slot - 1];
        if (entry.pool != null) {
            return entry.pool.getStack(slot - 1, entry.memberIndex);
        }
        if (entry.standard != null) {
            return entry.standard.getStack();
        }
        return ItemStack.EMPTY;
    }

    @NotNull
    @Override
    public ItemStack extract(int slot, int amount, @NotNull TransactionContext transaction) {
        Transaction.validateActive(transaction);
        if (amount <= 0 || slot <= 0) {
            return ItemStack.EMPTY;
        }
        if (overlay == null) {
            if (slot >= reflector.getDrawerCount(drawerGroup) + 1) {
                return ItemStack.EMPTY;
            }
            ItemStack live = backing.getStackInSlot(slot);
            if (live.isEmpty() || live.getCount() <= 0) {
                return ItemStack.EMPTY;
            }
        }

        OverlayState state = overlay != null ? overlay : buildOverlay();
        int idx = slot - 1;
        if (idx >= state.slots.length) {
            return ItemStack.EMPTY;
        }
        SlotEntry entry = state.slots[idx];
        if (entry.pool != null) {
            return extractFromPool(state, entry.pool, idx, entry.memberIndex, amount, transaction);
        }
        if (entry.standard != null) {
            return extractFromStandard(state, entry.standard, amount, transaction);
        }
        return ItemStack.EMPTY;
    }

    @NotNull
    @Override
    public ItemStack insert(int slot, @NotNull ItemStack stack, @NotNull TransactionContext transaction) {
        Transaction.validateActive(transaction);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (slot < 0) {
            return stack.copy();
        }
        if (slot == 0) {
            if (!reflector.isVirtualSlotInsertEnabled()) {
                return stack.copy();
            }
            OverlayState state = overlay != null ? overlay : buildOverlay();
            return insertVirtualSlot(state, stack, transaction);
        }

        OverlayState state = overlay != null ? overlay : buildOverlay();
        int idx = slot - 1;
        if (idx >= state.slots.length) {
            return stack.copy();
        }
        SlotEntry destination = state.slots[idx];
        if (idx > 0 && destination.orderedSlot > 0 && destination.isEnabled() && isEntryEmpty(destination)) {
            SlotEntry previous = state.slots[idx - 1];
            if ((!previous.isEnabled() || !isEntryEmpty(previous)) && reflector.isVirtualSlotInsertEnabled()) {
                return insertVirtualSlot(state, stack, transaction);
            }
        }
        return insertIntoEntry(state, idx, stack, transaction);
    }

    @NotNull
    private ItemStack insertVirtualSlot(@NotNull OverlayState state, @NotNull ItemStack stack,
                                        @NotNull TransactionContext transaction) {
        ItemStack remaining = stack;

        // Match Storage Drawers priority: populated drawers first, then empty drawers.
        for (int idx = 0; idx < state.slots.length && !remaining.isEmpty(); idx++) {
            if (!isEntryEmpty(state.slots[idx])) {
                remaining = insertIntoEntry(state, idx, remaining, transaction);
                if (overlay != null) {
                    state = overlay;
                }
            }
        }
        for (int idx = 0; idx < state.slots.length && !remaining.isEmpty(); idx++) {
            if (isEntryEmpty(state.slots[idx])) {
                remaining = insertIntoEntry(state, idx, remaining, transaction);
                if (overlay != null) {
                    state = overlay;
                }
            }
        }
        return remaining == stack ? stack.copy() : remaining;
    }

    private boolean isEntryEmpty(@NotNull SlotEntry entry) {
        if (entry.pool != null) {
            return entry.pool.initiallyEmpty && entry.pool.pendingInsertProto.isEmpty();
        }
        if (entry.standard != null) {
            return entry.standard.currentProto.isEmpty();
        }
        return true;
    }

    @NotNull
    private ItemStack insertIntoEntry(@NotNull OverlayState state, int idx, @NotNull ItemStack stack,
                                      @NotNull TransactionContext transaction) {
        SlotEntry entry = state.slots[idx];
        if (entry.pool != null) {
            return insertIntoPool(state, entry.pool, idx, entry.memberIndex, stack, transaction);
        }
        if (entry.standard != null) {
            return insertIntoStandard(state, entry.standard, stack, transaction);
        }
        return stack.copy();
    }

    @NotNull
    private ItemStack extractFromPool(@NotNull OverlayState state, @NotNull FractionalPoolState pool,
                                      int slotIdx, int memberIndex, int amount,
                                      @NotNull TransactionContext transaction) {
        if (pool.initiallyEmpty) {
            if (pool.pendingInsertSlotIdx != slotIdx || pool.pendingInsertProto.isEmpty() ||
                    pool.pendingInsertCount <= 0) {
                return ItemStack.EMPTY;
            }
            int toExtract = Math.min(amount, pool.pendingInsertCount);
            ItemStack extracted = GTUtility.copy(toExtract, pool.pendingInsertProto);
            beginMutation(state, transaction);
            pool.pendingInsertCount -= toExtract;
            if (pool.pendingInsertCount == 0) {
                pool.pendingInsertProto = ItemStack.EMPTY;
                pool.pendingInsertSlotIdx = -1;
            }
            return extracted;
        }

        FractionalMember member = pool.members.get(memberIndex);
        if (!member.enabled || member.empty || member.baseUnitsPerItem <= 0L) {
            return ItemStack.EMPTY;
        }
        if (pool.unlimitedVending) {
            return GTUtility.copy(amount, member.prototype);
        }
        long available = pool.pooledUnits / member.baseUnitsPerItem;
        if (available <= 0L) {
            return ItemStack.EMPTY;
        }
        int toExtract = (int) Math.min(amount, available);
        ItemStack extracted = GTUtility.copy(toExtract, member.prototype);
        beginMutation(state, transaction);
        pool.pooledUnits -= (long) toExtract * member.baseUnitsPerItem;
        return extracted;
    }

    @NotNull
    private ItemStack extractFromStandard(@NotNull OverlayState state, @NotNull StandardDrawerState std,
                                          int amount, @NotNull TransactionContext transaction) {
        if (!std.enabled || std.currentProto.isEmpty() || std.currentCount <= 0) {
            return ItemStack.EMPTY;
        }
        if (std.unlimitedVending) {
            return GTUtility.copy(amount, std.currentProto);
        }
        int toExtract = Math.min(amount, std.currentCount);
        ItemStack extracted = GTUtility.copy(toExtract, std.currentProto);
        beginMutation(state, transaction);
        std.currentCount -= toExtract;
        if (std.currentCount == 0 && !std.lockedPopulated) {
            std.currentProto = ItemStack.EMPTY;
        }
        return extracted;
    }

    @NotNull
    private ItemStack insertIntoPool(@NotNull OverlayState state, @NotNull FractionalPoolState pool,
                                     int slotIdx, int memberIndex, @NotNull ItemStack stack,
                                     @NotNull TransactionContext transaction) {
        FractionalMember member = pool.members.get(memberIndex);
        if (pool.initiallyEmpty) {
            if (pool.pendingInsertProto.isEmpty()) {
                if (!member.enabled || !reflector.canItemBeStored(member.drawer, stack)) {
                    return stack.copy();
                }
                int maxCap = Math.max(0, reflector.getMaxCapacity(member.drawer, stack));
                int accCap = Math.max(0, reflector.getAcceptingMaxCapacity(member.drawer, stack));
                int accepted = Math.min(stack.getCount(), accCap);
                if (accepted <= 0) {
                    return stack.copy();
                }
                int stored = Math.min(accepted, maxCap);
                beginMutation(state, transaction);
                pool.pendingInsertProto = copyPrototype(stack);
                pool.pendingInsertCount = stored;
                pool.pendingInsertMaxCap = maxCap;
                pool.pendingInsertVoiding = (accCap == Integer.MAX_VALUE && maxCap < Integer.MAX_VALUE);
                pool.pendingInsertSlotIdx = slotIdx;
                pool.pendingInsertDrawer = member.drawer;
                int rem = stack.getCount() - accepted;
                return rem <= 0 ? ItemStack.EMPTY : GTUtility.copy(rem, stack);
            }
            if (pool.pendingInsertSlotIdx != slotIdx ||
                    !ItemStackHashStrategy.comparingAllButCount().equals(pool.pendingInsertProto, stack)) {
                return stack.copy();
            }
            int realRoom = Math.max(0, pool.pendingInsertMaxCap - pool.pendingInsertCount);
            int accepted = pool.pendingInsertVoiding ? stack.getCount() : Math.min(stack.getCount(), realRoom);
            if (accepted <= 0) {
                return stack.copy();
            }
            int realAdd = Math.min(accepted, realRoom);
            beginMutation(state, transaction);
            pool.pendingInsertCount += realAdd;
            int rem = stack.getCount() - accepted;
            return rem <= 0 ? ItemStack.EMPTY : GTUtility.copy(rem, stack);
        }

        if (!member.enabled || member.empty || member.baseUnitsPerItem <= 0L) {
            return stack.copy();
        }
        if (!reflector.canItemBeStored(member.drawer, stack)) {
            return stack.copy();
        }
        if (pool.unlimitedVending) {
            return ItemStack.EMPTY;
        }
        long realRoomItems = Math.max(0L, pool.maxPoolUnits - pool.pooledUnits) / member.baseUnitsPerItem;
        int accepted = pool.voiding ? stack.getCount() : (int) Math.min(stack.getCount(), realRoomItems);
        if (accepted <= 0) {
            return stack.copy();
        }
        int realAdd = (int) Math.min(accepted, realRoomItems);
        if (realAdd > 0) {
            beginMutation(state, transaction);
            pool.pooledUnits += (long) realAdd * member.baseUnitsPerItem;
        }
        int rem = stack.getCount() - accepted;
        return rem <= 0 ? ItemStack.EMPTY : GTUtility.copy(rem, stack);
    }

    @NotNull
    private ItemStack insertIntoStandard(@NotNull OverlayState state, @NotNull StandardDrawerState std,
                                         @NotNull ItemStack stack, @NotNull TransactionContext transaction) {
        if (!std.enabled) {
            return stack.copy();
        }
        if (!std.currentProto.isEmpty()) {
            boolean matches;
            if (!std.initiallyEmpty &&
                    ItemStackHashStrategy.comparingAllButCount().equals(std.initialProto, std.currentProto)) {
                matches = reflector.canItemBeStored(std.drawer, stack);
            } else {
                matches = ItemStackHashStrategy.comparingAllButCount().equals(std.currentProto, stack);
            }
            if (!matches) {
                return stack.copy();
            }
            if (std.unlimitedVending) {
                return ItemStack.EMPTY;
            }
            int realRoom = Math.max(0, std.maxCapacity - std.currentCount);
            int accepted = std.voiding ? stack.getCount() : Math.min(stack.getCount(), realRoom);
            if (accepted <= 0) {
                return stack.copy();
            }
            int realAdd = Math.min(accepted, realRoom);
            if (realAdd > 0) {
                beginMutation(state, transaction);
                std.currentCount += realAdd;
            }
            int rem = stack.getCount() - accepted;
            return rem <= 0 ? ItemStack.EMPTY : GTUtility.copy(rem, stack);
        }

        if (std.initiallyEmpty) {
            if (!reflector.canItemBeStored(std.drawer, stack)) {
                return stack.copy();
            }
        } else if (std.lockedEmpty) {
            return stack.copy();
        }
        int maxCap = Math.max(0, reflector.getMaxCapacity(std.drawer, stack));
        int accCap = Math.max(0, reflector.getAcceptingMaxCapacity(std.drawer, stack));
        int accepted = Math.min(stack.getCount(), accCap);
        if (accepted <= 0) {
            return stack.copy();
        }
        int realAdd = Math.min(accepted, maxCap);
        beginMutation(state, transaction);
        std.currentProto = copyPrototype(stack);
        std.currentCount = realAdd;
        std.maxCapacity = maxCap;
        std.voiding = (accCap == Integer.MAX_VALUE && maxCap < Integer.MAX_VALUE);
        int rem = stack.getCount() - accepted;
        return rem <= 0 ? ItemStack.EMPTY : GTUtility.copy(rem, stack);
    }

    @NotNull
    @Override
    public List<ItemStack> drainRollbackOverflow() {
        if (rollbackOverflow == null || rollbackOverflow.isEmpty()) {
            return Collections.emptyList();
        }
        List<ItemStack> drained = new ArrayList<>(rollbackOverflow);
        rollbackOverflow.clear();
        return drained;
    }

    @NotNull
    @Override
    protected OverlaySnapshot createSnapshot() {
        if (overlay == null) {
            return CLEAN_SNAPSHOT;
        }
        return overlay.captureSnapshot();
    }

    @Override
    protected void readSnapshot(@NotNull OverlaySnapshot snapshot) {
        if (snapshot == CLEAN_SNAPSHOT) {
            overlay = null;
            return;
        }
        if (overlay != null) {
            overlay.restoreSnapshot(snapshot);
        }
    }

    @Override
    protected boolean tryFinalCommit() {
        if (overlay == null) {
            return true;
        }
        committedChanges = new ArrayList<>();

        for (int i = 0; i < overlay.pools.size(); i++) {
            if (!commitPool(overlay.pools.get(i))) {
                rollbackFinalCommit();
                return false;
            }
        }
        for (int i = 0; i < overlay.standardDrawers.size(); i++) {
            if (!commitStandard(overlay.standardDrawers.get(i))) {
                rollbackFinalCommit();
                return false;
            }
        }
        return true;
    }

    private boolean commitPool(@NotNull FractionalPoolState pool) {
        if (pool.initiallyEmpty) {
            if (pool.pendingInsertProto.isEmpty() || pool.pendingInsertCount <= 0 || pool.pendingInsertDrawer == null) {
                return true;
            }
            Object target = reflector.setStoredItem(pool.pendingInsertDrawer, pool.pendingInsertProto);
            return applyAdjustmentAfterBind(target, pool.pendingInsertProto, pool.pendingInsertCount);
        }
        if (pool.unlimitedVending || pool.smallestMember == null) {
            return true;
        }
        long deltaUnits = pool.pooledUnits - pool.initialPooledUnits;
        if (deltaUnits == 0L) {
            return true;
        }
        long step = pool.smallestMember.baseUnitsPerItem;
        if (step <= 0L || deltaUnits % step != 0L) {
            return false;
        }
        long deltaItemsLong = deltaUnits / step;
        if (deltaItemsLong < Integer.MIN_VALUE || deltaItemsLong > Integer.MAX_VALUE) {
            return false;
        }
        return applyAdjustment(pool.smallestMember.drawer, pool.smallestMember.prototype, (int) deltaItemsLong);
    }

    private boolean commitStandard(@NotNull StandardDrawerState std) {
        if (std.unlimitedVending) {
            return true;
        }
        if (std.initiallyEmpty) {
            if (std.currentProto.isEmpty() || std.currentCount <= 0) {
                return true;
            }
            Object target = reflector.setStoredItem(std.drawer, std.currentProto);
            return applyAdjustmentAfterBind(target, std.currentProto, std.currentCount);
        }
        boolean sameProto = !std.currentProto.isEmpty() &&
                ItemStackHashStrategy.comparingAllButCount().equals(std.initialProto, std.currentProto);
        if (sameProto || std.currentProto.isEmpty()) {
            int finalCount = std.currentProto.isEmpty() ? 0 : std.currentCount;
            int delta = finalCount - std.initialCount;
            if (delta == 0) {
                return true;
            }
            ItemStack proto = delta < 0 ? std.initialProto : std.currentProto;
            return applyAdjustment(std.drawer, proto, delta);
        }
        if (std.initialCount > 0 && !applyAdjustment(std.drawer, std.initialProto, -std.initialCount)) {
            return false;
        }
        if (std.currentCount > 0) {
            Object target = reflector.setStoredItem(std.drawer, std.currentProto);
            return applyAdjustmentAfterBind(target, std.currentProto, std.currentCount);
        }
        return true;
    }

    private boolean applyAdjustmentAfterBind(@NotNull Object target, @NotNull ItemStack prototype, int count) {
        boolean ok = false;
        try {
            ok = applyAdjustment(target, prototype, count);
            return ok;
        } finally {
            if (!ok && reflector.getStoredItemCount(target) == 0) {
                reflector.setStoredItem(target, ItemStack.EMPTY);
            }
        }
    }

    private boolean applyAdjustment(@NotNull Object drawer, @NotNull ItemStack prototype, int delta) {
        int rem = reflector.adjustStoredItemCount(drawer, delta);
        if (delta < 0) {
            int removed = (-delta) - rem;
            if (removed > 0 && committedChanges != null) {
                committedChanges.add(new AppliedChange(drawer, prototype, -removed));
            }
            return rem == 0;
        }
        int added = delta - rem;
        if (added > 0 && committedChanges != null) {
            committedChanges.add(new AppliedChange(drawer, prototype, added));
        }
        return rem == 0;
    }

    @Override
    protected void rollbackFinalCommit() {
        if (committedChanges == null || committedChanges.isEmpty()) {
            return;
        }
        for (int i = committedChanges.size() - 1; i >= 0; i--) {
            AppliedChange change = committedChanges.get(i);
            if (change.delta > 0) {
                reflector.adjustStoredItemCount(change.drawer, -change.delta);
            } else if (change.delta < 0) {
                int toRestore = -change.delta;
                Object target = change.drawer;
                if (reflector.isEmpty(target)) {
                    target = reflector.setStoredItem(target, change.prototype);
                }
                int rem = reflector.adjustStoredItemCount(target, toRestore);
                if (rem > 0) {
                    if (rollbackOverflow == null) {
                        rollbackOverflow = new ArrayList<>(2);
                    }
                    rollbackOverflow.add(GTUtility.copy(rem, change.prototype));
                }
            }
        }
        committedChanges.clear();
    }

    private void beginMutation(@NotNull OverlayState state, @NotNull TransactionContext transaction) {
        boolean needOuterCleanup = !hasSnapshotAt(0) && !hasSnapshotAt(transaction.nestingDepth());
        updateSnapshots(transaction);
        if (needOuterCleanup) {
            transaction.addOuterCloseCallback(outerCleanup);
        }
        if (overlay == null) {
            overlay = state;
        }
    }

    private void clearTransactionState() {
        overlay = null;
        if (committedChanges != null) {
            committedChanges.clear();
        }
    }

    @Nullable
    private Object resolveLiveDrawer(int drawerSlotIndex) {
        int[] order = reflector.getAccessibleDrawerSlots(drawerGroup);
        int orderedSlot = (drawerSlotIndex >= 0 && drawerSlotIndex < order.length) ? order[drawerSlotIndex] : -1;
        return orderedSlot >= 0 ? reflector.getDrawer(drawerGroup, orderedSlot) : null;
    }

    @NotNull
    private OverlayState buildOverlay() {
        int drawerCount = reflector.getDrawerCount(drawerGroup);
        int[] order = reflector.getAccessibleDrawerSlots(drawerGroup);
        SlotEntry[] entries = new SlotEntry[drawerCount];
        List<FractionalPoolState> pools = new ArrayList<>();
        IdentityHashMap<Object, FractionalPoolState> poolByKey = new IdentityHashMap<>();
        List<StandardDrawerState> standardDrawers = new ArrayList<>();

        for (int i = 0; i < drawerCount; i++) {
            int orderedSlot = (i < order.length) ? order[i] : -1;
            Object drawer = orderedSlot >= 0 ? reflector.getDrawer(drawerGroup, orderedSlot) : null;
            if (drawer == null) {
                entries[i] = SlotEntry.DISABLED;
                continue;
            }
            if (reflector.isFractionalDrawer(drawer)) {
                Object poolKey = reflector.getFractionalPoolKey(drawerGroup, orderedSlot, drawer);
                FractionalPoolState pool = poolByKey.get(poolKey);
                if (pool == null) {
                    pool = new FractionalPoolState();
                    poolByKey.put(poolKey, pool);
                    pools.add(pool);
                }
                boolean enabled = reflector.isEnabled(drawer);
                boolean empty = reflector.isEmpty(drawer);
                ItemStack proto = empty ? ItemStack.EMPTY : copyPrototype(reflector.getStoredItemPrototype(drawer));
                int convRate = (enabled && !empty) ? reflector.getConversionRate(drawer) : 0;
                boolean smallest = (enabled && !empty) && reflector.isSmallestUnit(drawer);
                int memberIndex = pool.members.size();
                pool.members.add(new FractionalMember(orderedSlot, drawer, enabled, empty, proto, convRate, smallest));
                entries[i] = new SlotEntry(orderedSlot, pool, memberIndex, null);
            } else {
                StandardDrawerState std = buildStandardState(drawer, orderedSlot);
                standardDrawers.add(std);
                entries[i] = new SlotEntry(orderedSlot, null, -1, std);
            }
        }

        for (int i = 0; i < pools.size(); i++) {
            pools.get(i).initializePool(reflector);
        }
        return new OverlayState(entries, pools, standardDrawers);
    }

    @NotNull
    private StandardDrawerState buildStandardState(@NotNull Object drawer, int orderedSlot) {
        boolean enabled = reflector.isEnabled(drawer);
        boolean empty = reflector.isEmpty(drawer);
        if (!enabled || empty) {
            return new StandardDrawerState(drawer, enabled, true, ItemStack.EMPTY, 0, 0, false, false, false, false);
        }
        ItemStack proto = copyPrototype(reflector.getStoredItemPrototype(drawer));
        int count = reflector.getStoredItemCount(drawer);
        int maxCap = reflector.getMaxCapacity(drawer);
        int remaining = reflector.getRemainingCapacity(drawer);
        int acceptingRemaining = reflector.getAcceptingRemainingCapacity(drawer);
        boolean unlimitedVending = (count == Integer.MAX_VALUE && remaining == Integer.MAX_VALUE);
        boolean voiding = !unlimitedVending && acceptingRemaining == Integer.MAX_VALUE &&
                remaining < Integer.MAX_VALUE;
        boolean lockedPopulated = reflector.isLockedPopulated(drawerGroup, orderedSlot);
        boolean lockedEmpty = reflector.isLockedEmpty(drawerGroup, orderedSlot);
        return new StandardDrawerState(drawer, true, false, proto, count, maxCap, unlimitedVending, voiding,
                lockedPopulated, lockedEmpty);
    }

    @NotNull
    private static ItemStack copyPrototype(@NotNull ItemStack stack) {
        return stack.isEmpty() ? ItemStack.EMPTY : GTUtility.copy(1, stack);
    }

    private static long gcd(long a, long b) {
        while (b != 0L) {
            long t = a % b;
            a = b;
            b = t;
        }
        return a;
    }

    private static long lcm(long a, long b) {
        if (a == 0L || b == 0L) {
            return 0L;
        }
        return (a / gcd(a, b)) * b;
    }

    private static final class OverlayState {

        final SlotEntry[] slots;
        final List<FractionalPoolState> pools;
        final List<StandardDrawerState> standardDrawers;

        OverlayState(@NotNull SlotEntry[] slots, @NotNull List<FractionalPoolState> pools,
                     @NotNull List<StandardDrawerState> standardDrawers) {
            this.slots = slots;
            this.pools = pools;
            this.standardDrawers = standardDrawers;
        }

        @NotNull
        OverlaySnapshot captureSnapshot() {
            PoolSnapshot[] poolSnaps = new PoolSnapshot[pools.size()];
            for (int i = 0; i < pools.size(); i++) {
                poolSnaps[i] = pools.get(i).capture();
            }
            StandardSnapshot[] stdSnaps = new StandardSnapshot[standardDrawers.size()];
            for (int i = 0; i < standardDrawers.size(); i++) {
                stdSnaps[i] = standardDrawers.get(i).capture();
            }
            return new OverlaySnapshot(poolSnaps, stdSnaps);
        }

        void restoreSnapshot(@NotNull OverlaySnapshot snapshot) {
            if (snapshot.pools != null) {
                for (int i = 0; i < pools.size(); i++) {
                    pools.get(i).restore(snapshot.pools[i]);
                }
            }
            if (snapshot.standards != null) {
                for (int i = 0; i < standardDrawers.size(); i++) {
                    standardDrawers.get(i).restore(snapshot.standards[i]);
                }
            }
        }
    }

    private static final class SlotEntry {

        static final SlotEntry DISABLED = new SlotEntry(-1, null, -1, null);

        final int orderedSlot;

        @Nullable
        final FractionalPoolState pool;
        final int memberIndex;
        @Nullable
        final StandardDrawerState standard;

        SlotEntry(int orderedSlot, @Nullable FractionalPoolState pool, int memberIndex,
                  @Nullable StandardDrawerState standard) {
            this.orderedSlot = orderedSlot;
            this.pool = pool;
            this.memberIndex = memberIndex;
            this.standard = standard;
        }

        boolean isEnabled() {
            return pool != null ? pool.members.get(memberIndex).enabled : standard != null && standard.enabled;
        }
    }

    private static final class FractionalMember {

        final int orderedSlot;
        final Object drawer;
        final boolean enabled;
        final boolean empty;
        final ItemStack prototype;
        final int convRate;
        final boolean smallestFlag;
        long baseUnitsPerItem;

        FractionalMember(int orderedSlot, @NotNull Object drawer, boolean enabled, boolean empty,
                         @NotNull ItemStack prototype, int convRate, boolean smallestFlag) {
            this.orderedSlot = orderedSlot;
            this.drawer = drawer;
            this.enabled = enabled;
            this.empty = empty;
            this.prototype = prototype;
            this.convRate = convRate;
            this.smallestFlag = smallestFlag;
        }
    }

    private static final class FractionalPoolState {

        final List<FractionalMember> members = new ArrayList<>(3);
        boolean initiallyEmpty;
        boolean unlimitedVending;
        boolean voiding;
        long initialPooledUnits;
        long pooledUnits;
        long maxPoolUnits;
        @Nullable
        FractionalMember smallestMember;

        // Used only when initiallyEmpty == true and an item is inserted during the transaction
        ItemStack pendingInsertProto = ItemStack.EMPTY;
        int pendingInsertCount;
        int pendingInsertMaxCap;
        boolean pendingInsertVoiding;
        int pendingInsertSlotIdx = -1;
        @Nullable
        Object pendingInsertDrawer;

        void initializePool(@NotNull StorageDrawersReflector reflector) {
            long rateLcm = 1L;
            boolean hasPopulated = false;
            for (int i = 0; i < members.size(); i++) {
                FractionalMember m = members.get(i);
                if (m.enabled && !m.empty && m.convRate > 0) {
                    hasPopulated = true;
                    rateLcm = lcm(rateLcm, m.convRate);
                }
            }
            if (!hasPopulated) {
                initiallyEmpty = true;
                return;
            }

            FractionalMember chosenSmallest = null;
            for (int i = 0; i < members.size(); i++) {
                FractionalMember m = members.get(i);
                if (m.enabled && !m.empty && m.convRate > 0) {
                    m.baseUnitsPerItem = rateLcm / m.convRate;
                    if (m.smallestFlag || chosenSmallest == null ||
                            m.baseUnitsPerItem < chosenSmallest.baseUnitsPerItem) {
                        if (chosenSmallest == null || !chosenSmallest.smallestFlag || m.smallestFlag) {
                            chosenSmallest = m;
                        }
                    }
                }
            }

            smallestMember = chosenSmallest;
            if (chosenSmallest == null) {
                initiallyEmpty = true;
                return;
            }

            int storedSmallest = reflector.getStoredItemCount(chosenSmallest.drawer);
            int maxCapSmallest = reflector.getMaxCapacity(chosenSmallest.drawer);
            int remSmallest = reflector.getRemainingCapacity(chosenSmallest.drawer);
            int accRemSmallest = reflector.getAcceptingRemainingCapacity(chosenSmallest.drawer);

            unlimitedVending = (storedSmallest == Integer.MAX_VALUE && remSmallest == Integer.MAX_VALUE);
            voiding = !unlimitedVending && accRemSmallest == Integer.MAX_VALUE && remSmallest < Integer.MAX_VALUE;
            initialPooledUnits = (long) storedSmallest * chosenSmallest.baseUnitsPerItem;
            pooledUnits = initialPooledUnits;
            maxPoolUnits = unlimitedVending ? Long.MAX_VALUE :
                    (long) maxCapSmallest * chosenSmallest.baseUnitsPerItem;
        }

        int getSlotLimit(int memberIndex, @NotNull StorageDrawersReflector reflector) {
            FractionalMember m = members.get(memberIndex);
            if (!m.enabled) {
                return 0;
            }
            if (initiallyEmpty) {
                return reflector.getMaxCapacity(m.drawer, pendingInsertProto);
            }
            if (m.empty || m.baseUnitsPerItem <= 0L) {
                return 0;
            }
            return (int) Math.min(Integer.MAX_VALUE, maxPoolUnits / m.baseUnitsPerItem);
        }

        @NotNull
        ItemStack getStack(int slotIdx, int memberIndex) {
            if (initiallyEmpty) {
                if (pendingInsertSlotIdx != slotIdx || pendingInsertProto.isEmpty() || pendingInsertCount <= 0) {
                    return ItemStack.EMPTY;
                }
                return GTUtility.copy(pendingInsertCount, pendingInsertProto);
            }
            FractionalMember m = members.get(memberIndex);
            if (!m.enabled || m.empty || m.baseUnitsPerItem <= 0L) {
                return ItemStack.EMPTY;
            }
            if (unlimitedVending) {
                return GTUtility.copy(Integer.MAX_VALUE, m.prototype);
            }
            long count = pooledUnits / m.baseUnitsPerItem;
            if (count <= 0L) {
                return ItemStack.EMPTY;
            }
            return GTUtility.copy((int) Math.min(Integer.MAX_VALUE, count), m.prototype);
        }

        @NotNull
        PoolSnapshot capture() {
            return new PoolSnapshot(pooledUnits,
                    pendingInsertProto.isEmpty() ? ItemStack.EMPTY : pendingInsertProto.copy(),
                    pendingInsertCount, pendingInsertMaxCap, pendingInsertVoiding, pendingInsertSlotIdx,
                    pendingInsertDrawer);
        }

        void restore(@NotNull PoolSnapshot snap) {
            pooledUnits = snap.pooledUnits;
            pendingInsertProto = snap.pendingInsertProto.isEmpty() ? ItemStack.EMPTY : snap.pendingInsertProto.copy();
            pendingInsertCount = snap.pendingInsertCount;
            pendingInsertMaxCap = snap.pendingInsertMaxCap;
            pendingInsertVoiding = snap.pendingInsertVoiding;
            pendingInsertSlotIdx = snap.pendingInsertSlotIdx;
            pendingInsertDrawer = snap.pendingInsertDrawer;
        }
    }

    private static final class StandardDrawerState {

        final Object drawer;
        final boolean enabled;
        final boolean initiallyEmpty;
        final ItemStack initialProto;
        final int initialCount;
        final boolean unlimitedVending;
        final boolean lockedPopulated;
        final boolean lockedEmpty;

        ItemStack currentProto;
        int currentCount;
        int maxCapacity;
        boolean voiding;

        StandardDrawerState(@NotNull Object drawer, boolean enabled, boolean initiallyEmpty,
                            @NotNull ItemStack initialProto, int initialCount, int maxCapacity,
                            boolean unlimitedVending, boolean voiding, boolean lockedPopulated,
                            boolean lockedEmpty) {
            this.drawer = drawer;
            this.enabled = enabled;
            this.initiallyEmpty = initiallyEmpty;
            this.initialProto = initialProto;
            this.initialCount = initialCount;
            this.unlimitedVending = unlimitedVending;
            this.lockedPopulated = lockedPopulated;
            this.lockedEmpty = lockedEmpty;
            this.currentProto = initialProto.isEmpty() ? ItemStack.EMPTY : initialProto.copy();
            this.currentCount = initialCount;
            this.maxCapacity = maxCapacity;
            this.voiding = voiding;
        }

        int getSlotLimit(@NotNull StorageDrawersReflector reflector) {
            if (!enabled) {
                return 0;
            }
            if (currentProto.isEmpty()) {
                return reflector.getMaxCapacity(drawer, ItemStack.EMPTY);
            }
            return maxCapacity;
        }

        @NotNull
        ItemStack getStack() {
            if (!enabled || currentProto.isEmpty() || currentCount <= 0) {
                return ItemStack.EMPTY;
            }
            return GTUtility.copy(currentCount, currentProto);
        }

        @NotNull
        StandardSnapshot capture() {
            return new StandardSnapshot(currentProto.isEmpty() ? ItemStack.EMPTY : currentProto.copy(),
                    currentCount, maxCapacity, voiding);
        }

        void restore(@NotNull StandardSnapshot snap) {
            currentProto = snap.proto.isEmpty() ? ItemStack.EMPTY : snap.proto.copy();
            currentCount = snap.count;
            maxCapacity = snap.maxCapacity;
            voiding = snap.voiding;
        }
    }

    static final class OverlaySnapshot {

        @Nullable
        final PoolSnapshot[] pools;
        @Nullable
        final StandardSnapshot[] standards;

        OverlaySnapshot(@Nullable PoolSnapshot[] pools, @Nullable StandardSnapshot[] standards) {
            this.pools = pools;
            this.standards = standards;
        }
    }

    private static final class PoolSnapshot {

        final long pooledUnits;
        final ItemStack pendingInsertProto;
        final int pendingInsertCount;
        final int pendingInsertMaxCap;
        final boolean pendingInsertVoiding;
        final int pendingInsertSlotIdx;
        @Nullable
        final Object pendingInsertDrawer;

        PoolSnapshot(long pooledUnits, @NotNull ItemStack pendingInsertProto, int pendingInsertCount,
                     int pendingInsertMaxCap, boolean pendingInsertVoiding, int pendingInsertSlotIdx,
                     @Nullable Object pendingInsertDrawer) {
            this.pooledUnits = pooledUnits;
            this.pendingInsertProto = pendingInsertProto;
            this.pendingInsertCount = pendingInsertCount;
            this.pendingInsertMaxCap = pendingInsertMaxCap;
            this.pendingInsertVoiding = pendingInsertVoiding;
            this.pendingInsertSlotIdx = pendingInsertSlotIdx;
            this.pendingInsertDrawer = pendingInsertDrawer;
        }
    }

    private static final class StandardSnapshot {

        final ItemStack proto;
        final int count;
        final int maxCapacity;
        final boolean voiding;

        StandardSnapshot(@NotNull ItemStack proto, int count, int maxCapacity, boolean voiding) {
            this.proto = proto;
            this.count = count;
            this.maxCapacity = maxCapacity;
            this.voiding = voiding;
        }
    }

    private static final class AppliedChange {

        final Object drawer;
        final ItemStack prototype;
        final int delta;

        AppliedChange(@NotNull Object drawer, @NotNull ItemStack prototype, int delta) {
            this.drawer = drawer;
            this.prototype = prototype;
            this.delta = delta;
        }
    }
}
