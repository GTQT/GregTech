package gregtech.api.transfer.item;

import gregtech.api.capability.DualHandler;
import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.transfer.transaction.SnapshotParticipant;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.transfer.transaction.TransactionContext;
import gregtech.api.util.GTLog;
import gregtech.api.util.GTUtility;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.api.util.virtualregistry.VirtualChest;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Generic {@link TransactionalItemStorage} bridge for arbitrary Forge {@link IItemHandler}s.
 * <p>
 * Lazily mirrors only touched slots via {@link ItemStack#copy()}, honors backing {@code extractItem(..., true)} /
 * {@code insertItem(..., true)} permissions, reserve caps, and unstackable ({@code maxStackSize == 1}) large slots,
 * and never mutates the backing handler during simulation or aborted transactions.
 * <p>
 * On outermost commit, real extractions run in phase 1 ({@link #tryFinalExtractCommit()}) across all participants
 * before any real insertions run in phase 2 ({@link #tryFinalCommit()}), preventing insert-only handlers from
 * receiving items when another participant's extraction fails. On rollback, insertions are undone first (falling back
 * to {@link IItemHandlerModifiable#setStackInSlot} if {@code extractItem} is blocked), then extractions are re-inserted
 * with any unreturnable items exposed via {@link #drainRollbackOverflow()}.
 */
public class OverlayItemHandlerStorage
        extends SnapshotParticipant<Int2ObjectMap<OverlayItemHandlerStorage.SlotMirror>>
        implements TransactionalItemStorage {

    private static final int MAX_UNWRAP_DEPTH = 16;

    private final IItemHandler backing;
    private final Int2ObjectMap<SlotMirror> modifiedSlots = new Int2ObjectOpenHashMap<>();
    private final TransactionContext.OuterCloseCallback outerCleanup = this::onOuterClose;

    private @Nullable List<PlannedOp> pendingInsertions;
    private int allowedOpaqueWrites = -1;
    private @Nullable List<ExtractedRecord> committedExtractions;
    private @Nullable List<InsertedRecord> committedInsertions;
    private @Nullable List<ItemStack> rollbackOverflow;

    public OverlayItemHandlerStorage(@NotNull IItemHandler backing) {
        this.backing = Objects.requireNonNull(backing, "Backing IItemHandler must not be null.");
    }

    @NotNull
    public IItemHandler getBacking() {
        return backing;
    }

    @Override
    public int getSlots() {
        return backing.getSlots();
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot < 0 || slot >= backing.getSlots()) {
            return 0;
        }
        SlotMirror mirror = modifiedSlots.get(slot);
        return mirror != null ? mirror.slotLimit : backing.getSlotLimit(slot);
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= backing.getSlots()) {
            return ItemStack.EMPTY;
        }
        SlotMirror mirror = modifiedSlots.get(slot);
        if (mirror != null) {
            return mirror.copyCurrentStack();
        }
        ItemStack stack = backing.getStackInSlot(slot);
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copy();
    }

    @NotNull
    @Override
    public ItemStack extract(int slot, int amount, @NotNull TransactionContext transaction) {
        Transaction.validateActive(transaction);
        if (amount <= 0 || slot < 0 || slot >= backing.getSlots()) {
            return ItemStack.EMPTY;
        }

        SlotMirror existingMirror = modifiedSlots.get(slot);
        ItemStack origStack;
        int origCount;
        int slotLimit;
        ItemStack currStack;
        int currCount;
        if (existingMirror != null) {
            origStack = existingMirror.origStack;
            origCount = existingMirror.origCount;
            slotLimit = existingMirror.slotLimit;
            currStack = existingMirror.currStack;
            currCount = existingMirror.currCount;
        } else {
            ItemStack raw = backing.getStackInSlot(slot);
            if (raw.isEmpty() || raw.getCount() <= 0) {
                return ItemStack.EMPTY;
            }
            origStack = raw;
            origCount = raw.getCount();
            slotLimit = Math.max(0, backing.getSlotLimit(slot));
            currStack = raw;
            currCount = raw.getCount();
        }

        if (currStack.isEmpty() || currCount <= 0) {
            return ItemStack.EMPTY;
        }

        int toExtract = Math.min(amount, currCount);
        boolean sameAsOrig = !origStack.isEmpty() &&
                sameStack(currStack, origStack);
        int effectiveOrigCount = sameAsOrig ? origCount : 0;
        int virtualBonus = Math.max(0, currCount - effectiveOrigCount);
        int needFromBacking = toExtract - virtualBonus;
        ItemStack resultTemplate = currStack;

        if (needFromBacking > 0) {
            int alreadyExtracted = Math.max(0, effectiveOrigCount - currCount);
            int backingQuery = alreadyExtracted + needFromBacking;
            int maxStackSize = Math.max(1, currStack.getMaxStackSize());

            if (backingQuery <= maxStackSize) {
                ItemStack backingSim = backing.extractItem(slot, backingQuery, true);
                int allowedFromBacking = Math.max(0, backingSim.getCount() - alreadyExtracted);
                if (allowedFromBacking <= 0) {
                    toExtract = virtualBonus;
                } else {
                    toExtract = virtualBonus + Math.min(needFromBacking, allowedFromBacking);
                    resultTemplate = backingSim;
                }
            } else {
                // Probe at maxStackSize so single-call caps (e.g. unstackable large slots) still allow
                // full extraction while reserve caps below maxStackSize are detected accurately.
                ItemStack backingSim = backing.extractItem(slot, maxStackSize, true);
                if (backingSim.isEmpty()) {
                    toExtract = virtualBonus;
                } else if (backingSim.getCount() < maxStackSize) {
                    int allowedFromBacking = Math.max(0, backingSim.getCount() - alreadyExtracted);
                    toExtract = virtualBonus + Math.min(needFromBacking, allowedFromBacking);
                    if (allowedFromBacking > 0) {
                        resultTemplate = backingSim;
                    }
                } else {
                    int remainingOrig = Math.max(0, effectiveOrigCount - alreadyExtracted);
                    toExtract = virtualBonus + Math.min(needFromBacking, remainingOrig);
                    resultTemplate = backingSim;
                }
            }
        }

        if (toExtract <= 0) {
            return ItemStack.EMPTY;
        }

        ItemStack extracted = GTUtility.copy(toExtract, resultTemplate);
        prepareMutation(transaction);
        SlotMirror mirror = existingMirror != null ? existingMirror :
                createAndStoreMirror(slot, origStack, origCount, slotLimit);
        mirror.shrink(toExtract);
        if (sameAsOrig) mirror.peakBorrowed = Math.max(mirror.peakBorrowed, origCount - mirror.currCount);
        return extracted;
    }

    @NotNull
    @Override
    public ItemStack insert(int slot, @NotNull ItemStack stack, @NotNull TransactionContext transaction) {
        Transaction.validateActive(transaction);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (slot < 0 || slot >= backing.getSlots()) {
            return stack.copy();
        }

        SlotMirror existingMirror = modifiedSlots.get(slot);
        ItemStack origStack;
        int origCount;
        int slotLimit;
        ItemStack currStack;
        int currCount;
        if (existingMirror != null) {
            origStack = existingMirror.origStack;
            origCount = existingMirror.origCount;
            slotLimit = existingMirror.slotLimit;
            currStack = existingMirror.currStack;
            currCount = existingMirror.currCount;
        } else {
            ItemStack raw = backing.getStackInSlot(slot);
            origStack = raw.isEmpty() ? ItemStack.EMPTY : raw;
            origCount = raw.isEmpty() ? 0 : raw.getCount();
            slotLimit = Math.max(0, backing.getSlotLimit(slot));
            currStack = origStack;
            currCount = origCount;
        }

        if (!currStack.isEmpty() && !sameStack(currStack, stack)) {
            return stack.copy();
        }
        if (!backing.isItemValid(slot, stack)) {
            return stack.copy();
        }

        int maxRoom = slotLimit - currCount;
        if (maxRoom <= 0) {
            return stack.copy();
        }
        int want = Math.min(stack.getCount(), maxRoom);
        boolean sameAsOrig = !origStack.isEmpty() &&
                sameStack(origStack, stack);
        int toInsert;

        if (origStack.isEmpty() || (sameAsOrig && currCount >= origCount)) {
            int alreadyInserted = sameAsOrig ? (currCount - origCount) : currCount;
            int totalInsert = alreadyInserted + want;
            ItemStack simRem = backing.insertItem(slot, GTUtility.copy(totalInsert, stack), true);
            int totalAllowed = Math.max(0, totalInsert - simRem.getCount());
            int allowedNow = Math.max(0, totalAllowed - alreadyInserted);
            toInsert = Math.min(want, allowedNow);
        } else if (sameAsOrig) {
            // Slot previously had items extracted in this transaction; verify insertion permission when possible.
            int effectiveNormalCap = Math.min(slotLimit, Math.max(1, stack.getMaxStackSize()));
            if (origCount < effectiveNormalCap &&
                    !backing.insertItem(slot, GTUtility.copy(1, stack), true).isEmpty()) {
                toInsert = 0;
            } else {
                int refillRoom = origCount - currCount;
                if (want <= refillRoom) {
                    toInsert = want;
                } else {
                    int extraWant = want - refillRoom;
                    ItemStack simRem = backing.insertItem(slot, GTUtility.copy(extraWant, stack), true);
                    int extraAllowed = Math.max(0, extraWant - simRem.getCount());
                    toInsert = refillRoom + Math.min(extraWant, extraAllowed);
                }
            }
        } else {
            // Original item was completely extracted in this transaction, leaving slot virtually empty.
            int cap = Math.min(slotLimit, Math.max(1, stack.getMaxStackSize()));
            toInsert = Math.min(want, Math.max(0, cap - currCount));
        }

        if (toInsert <= 0) {
            return stack.copy();
        }

        prepareMutation(transaction);
        SlotMirror mirror = existingMirror != null ? existingMirror :
                createAndStoreMirror(slot, origStack, origCount, slotLimit);
        mirror.grow(stack, toInsert);

        int remaining = stack.getCount() - toInsert;
        return remaining <= 0 ? ItemStack.EMPTY : GTUtility.copy(remaining, stack);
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
    protected Int2ObjectMap<SlotMirror> createSnapshot() {
        if (modifiedSlots.isEmpty()) {
            return Int2ObjectMaps.emptyMap();
        }
        Int2ObjectOpenHashMap<SlotMirror> snapshot = new Int2ObjectOpenHashMap<>(modifiedSlots.size());
        for (Int2ObjectMap.Entry<SlotMirror> entry : modifiedSlots.int2ObjectEntrySet()) {
            snapshot.put(entry.getIntKey(), entry.getValue().copy());
        }
        return snapshot;
    }

    @Override
    protected void readSnapshot(@NotNull Int2ObjectMap<SlotMirror> snapshot) {
        modifiedSlots.clear();
        if (!snapshot.isEmpty()) {
            for (Int2ObjectMap.Entry<SlotMirror> entry : snapshot.int2ObjectEntrySet()) {
                modifiedSlots.put(entry.getIntKey(), entry.getValue().copy());
            }
        }
    }

    @Override
    protected boolean tryFinalExtractCommit() {
        pendingInsertions = null;
        allowedOpaqueWrites = -1;
        if (modifiedSlots.isEmpty()) {
            return true;
        }
        int[] sortedSlots = modifiedSlots.keySet().toIntArray();
        Arrays.sort(sortedSlots);
        int liveSlots = backing.getSlots();

        List<PlannedOp> extractions = null;
        List<PlannedOp> insertions = null;
        for (int slot : sortedSlots) {
            if (slot < 0 || slot >= liveSlots) {
                return false;
            }
            SlotMirror mirror = modifiedSlots.get(slot);
            boolean sameAsOrig = !mirror.origStack.isEmpty() && !mirror.currStack.isEmpty() &&
                    sameStack(mirror.origStack, mirror.currStack);
            if (sameAsOrig) {
                int delta = mirror.currCount - mirror.origCount;
                // Replay only sees the net change. Validate real stock borrowed and returned in this round.
                if (mirror.peakBorrowed > Math.max(0, -delta) &&
                        !validateReturnedStock(slot, mirror.origStack, mirror.peakBorrowed)) return false;
                if (delta < 0) {
                    if (extractions == null) extractions = new ArrayList<>();
                    extractions.add(new PlannedOp(slot, mirror.origStack, -delta));
                } else if (delta > 0) {
                    if (insertions == null) insertions = new ArrayList<>();
                    insertions.add(new PlannedOp(slot, mirror.currStack, delta));
                }
            } else {
                if (!mirror.origStack.isEmpty() && mirror.origCount > 0) {
                    if (extractions == null) extractions = new ArrayList<>();
                    extractions.add(new PlannedOp(slot, mirror.origStack, mirror.origCount));
                }
                if (!mirror.currStack.isEmpty() && mirror.currCount > 0) {
                    if (insertions == null) insertions = new ArrayList<>();
                    insertions.add(new PlannedOp(slot, mirror.currStack, mirror.currCount));
                }
            }
        }

        if (extractions != null) {
            committedExtractions = new ArrayList<>(extractions.size());
            for (int i = 0; i < extractions.size(); i++) {
                PlannedOp op = extractions.get(i);
                int remaining = op.count;
                while (remaining > 0) {
                    if (op.slot < 0 || op.slot >= backing.getSlots()) {
                        rollbackFinalCommit();
                        return false;
                    }
                    ItemStack extracted = backing.extractItem(op.slot, remaining, false);
                    if (extracted.isEmpty() || extracted.getCount() <= 0) {
                        rollbackFinalCommit();
                        return false;
                    }
                    committedExtractions.add(new ExtractedRecord(op.slot, extracted.copy()));
                    if (extracted.getCount() > remaining ||
                            !sameStack(extracted, op.template)) {
                        rollbackFinalCommit();
                        return false;
                    }
                    remaining -= extracted.getCount();
                }
            }
        }

        pendingInsertions = insertions;
        return true;
    }

    /** Recheck a reservation even when the returned part requires no replay. */
    protected boolean validateReturnedStock(int slot, @NotNull ItemStack original, int amount) {
        return true;
    }

    @Override
    protected int countOpaqueFinalWrites() {
        if (pendingInsertions != null) {
            int opaque = 0;
            for (int i = 0; i < pendingInsertions.size(); i++) {
                PlannedOp op = pendingInsertions.get(i);
                if (!isReversibleInsertSlot(op.slot, op.template, op.count)) {
                    opaque++;
                }
            }
            allowedOpaqueWrites = opaque;
            return opaque;
        }
        if (modifiedSlots.isEmpty()) {
            allowedOpaqueWrites = 0;
            return 0;
        }
        int opaque = 0;
        int liveSlots = backing.getSlots();
        for (Int2ObjectMap.Entry<SlotMirror> entry : modifiedSlots.int2ObjectEntrySet()) {
            int slot = entry.getIntKey();
            SlotMirror mirror = entry.getValue();
            int plannedCount = plannedInsertionCount(mirror);
            if (slot >= 0 && slot < liveSlots && plannedCount > 0
                    && !isReversibleInsertSlot(slot, mirror.currStack, plannedCount)) {
                opaque++;
            }
        }
        allowedOpaqueWrites = opaque;
        return opaque;
    }

    @Override
    protected boolean tryFinalCommit() {
        List<PlannedOp> insertions = pendingInsertions;
        pendingInsertions = null;
        if (insertions == null || insertions.isEmpty()) {
            return true;
        }

        List<PlannedOp> ordered = orderInsertions(insertions);
        if (ordered == null) {
            rollbackFinalCommit();
            return false;
        }

        committedInsertions = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            PlannedOp op = ordered.get(i);
            if (op.slot < 0 || op.slot >= backing.getSlots()) {
                rollbackFinalCommit();
                return false;
            }
            if (op.opaque) {
                if (!commitInsert(op.slot, GTUtility.copy(op.count, op.template), true, true).isEmpty()
                        || op.slot >= backing.getSlots()) {
                    rollbackFinalCommit();
                    return false;
                }
                ItemStack preInsertRaw = backing.getStackInSlot(op.slot);
                ItemStack preInsertStack = preInsertRaw.isEmpty() ? ItemStack.EMPTY : preInsertRaw.copy();
                ItemStack rem = commitInsert(op.slot, GTUtility.copy(op.count, op.template), false, true);
                if (!rem.isEmpty()) {
                    int inserted = op.count - rem.getCount();
                    if (inserted > 0) {
                        committedInsertions.add(
                                new InsertedRecord(op.slot, op.template, inserted, preInsertStack));
                    }
                    rollbackFinalCommit();
                    return false;
                }
                committedInsertions.add(new InsertedRecord(op.slot, op.template, op.count, preInsertStack));
                continue;
            }
            ItemStack preInsertRaw = backing.getStackInSlot(op.slot);
            ItemStack preInsertStack = preInsertRaw.isEmpty() ? ItemStack.EMPTY : preInsertRaw.copy();
            int remaining = op.count;
            int totalInserted = 0;
            while (remaining > 0) {
                if (op.slot >= backing.getSlots()) {
                    if (totalInserted > 0) {
                        committedInsertions.add(
                                new InsertedRecord(op.slot, op.template, totalInserted, preInsertStack));
                    }
                    rollbackFinalCommit();
                    return false;
                }
                ItemStack rem = commitInsert(op.slot, GTUtility.copy(remaining, op.template), false, false);
                int inserted = remaining - rem.getCount();
                if (inserted <= 0) {
                    if (totalInserted > 0) {
                        committedInsertions.add(
                                new InsertedRecord(op.slot, op.template, totalInserted, preInsertStack));
                    }
                    rollbackFinalCommit();
                    return false;
                }
                totalInserted += inserted;
                remaining -= inserted;
            }
            committedInsertions.add(new InsertedRecord(op.slot, op.template, totalInserted, preInsertStack));
        }

        return true;
    }

    @Override
    protected void rollbackFinalCommit() {
        pendingInsertions = null;
        allowedOpaqueWrites = -1;
        if (committedInsertions != null) {
            for (int i = committedInsertions.size() - 1; i >= 0; i--) {
                rollbackInsertedRecord(committedInsertions.get(i));
            }
            committedInsertions.clear();
        }

        if (committedExtractions != null) {
            for (int i = committedExtractions.size() - 1; i >= 0; i--) {
                ExtractedRecord rec = committedExtractions.get(i);
                ItemStack rem = insertIntoSlotLoop(rec.slot, rec.stack.copy());
                int totalSlots = backing.getSlots();
                for (int other = 0; other < totalSlots && !rem.isEmpty(); other++) {
                    if (other != rec.slot) {
                        rem = insertIntoSlotLoop(other, rem);
                    }
                }
                if (!rem.isEmpty()) {
                    if (rollbackOverflow == null) {
                        rollbackOverflow = new ArrayList<>(2);
                    }
                    rollbackOverflow.add(rem);
                }
            }
            committedExtractions.clear();
        }
    }

    private static int plannedInsertionCount(@NotNull SlotMirror mirror) {
        boolean sameAsOrig = !mirror.origStack.isEmpty() && !mirror.currStack.isEmpty() &&
                sameStack(mirror.origStack, mirror.currStack);
        if (sameAsOrig) {
            return Math.max(0, mirror.currCount - mirror.origCount);
        }
        return !mirror.currStack.isEmpty() ? Math.max(0, mirror.currCount) : 0;
    }

    @Nullable
    private List<PlannedOp> orderInsertions(@NotNull List<PlannedOp> insertions) {
        List<PlannedOp> reversible = null;
        PlannedOp singleOpaque = null;
        for (int i = 0; i < insertions.size(); i++) {
            PlannedOp op = insertions.get(i);
            if (isReversibleInsertSlot(op.slot, op.template, op.count)) {
                op.opaque = false;
                if (reversible == null) {
                    reversible = new ArrayList<>(insertions.size());
                }
                reversible.add(op);
            } else {
                if (singleOpaque != null || allowedOpaqueWrites == 0) {
                    return null;
                }
                op.opaque = true;
                singleOpaque = op;
            }
        }
        if (singleOpaque == null) {
            return reversible != null ? reversible : insertions;
        }
        if (reversible == null) {
            return Collections.singletonList(singleOpaque);
        }
        reversible.add(singleOpaque);
        return reversible;
    }

    @NotNull
    protected ItemStack commitInsert(int slot, @NotNull ItemStack stack, boolean simulate, boolean opaque) {
        return backing.insertItem(slot, stack, simulate);
    }

    @NotNull
    protected IItemHandler resolveRollbackHandler(int slot) {
        return backing;
    }

    protected boolean onlyUnwrapTransparentDelegates() {
        return false;
    }

    /** Whether this overlay can undo a successful insertion. Does not authorize the insertion itself. */
    protected boolean isReversibleInsertSlot(int slot, @NotNull ItemStack template, int plannedCount) {
        return isHandlerSlotReversible(backing, slot, template, plannedCount, onlyUnwrapTransparentDelegates());
    }

    public static boolean isHandlerSlotReversible(@Nullable IItemHandler root, int slot,
                                                  @NotNull ItemStack template, int plannedCount) {
        return isHandlerSlotReversible(root, slot, template, plannedCount, false);
    }

    public static boolean isHandlerSlotReversible(@Nullable IItemHandler root, int slot,
                                                  @NotNull ItemStack template, int plannedCount,
                                                  boolean transparentDelegatesOnly) {
        IItemHandler current = root;
        int currentSlot = slot;
        for (int depth = 0; depth <= MAX_UNWRAP_DEPTH && current != null; depth++) {
            boolean validSlot = currentSlot >= 0 && currentSlot < current.getSlots();
            if (validSlot) {
                if (ItemHandlerList.isSlotModifiable(current, currentSlot)) {
                    return true;
                }
                if (current instanceof ISlotModifiableHandler handler && handler.isSlotInsertReversible(currentSlot)) {
                    return true;
                }
                if (!transparentDelegatesOnly && canUndoByExtract(current, currentSlot, template, plannedCount)) {
                    return true;
                }
            }
            SlotTarget next = unwrapOneStep(current, currentSlot, transparentDelegatesOnly);
            if (next == null) {
                return transparentDelegatesOnly && validSlot && !(current instanceof ItemHandlerDelegate)
                        && canUndoByExtract(current, currentSlot, template, plannedCount);
            }
            current = next.handler;
            currentSlot = next.slot;
        }
        return false;
    }

    private static boolean canUndoByExtract(@NotNull IItemHandler handler, int slot,
                                            @NotNull ItemStack template, int plannedCount) {
        ItemStack live = handler.getStackInSlot(slot);
        if (live.isEmpty()
                || !sameStack(live, template)
                || (long) live.getCount() + plannedCount > handler.getSlotLimit(slot)) {
            return false;
        }
        ItemStack simExtract = handler.extractItem(slot, 1, true);
        return !simExtract.isEmpty() && sameStack(simExtract, template);
    }

    private void rollbackInsertedRecord(@NotNull InsertedRecord rec) {
        int remaining = rec.count;
        int preCount = !rec.preInsertStack.isEmpty()
                && sameStack(rec.preInsertStack, rec.template)
                ? rec.preInsertStack.getCount()
                : 0;
        IItemHandler current = resolveRollbackHandler(rec.slot);
        int currentSlot = rec.slot;
        IItemHandlerModifiable fallbackModifiable = null;
        int fallbackSlot = -1;
        boolean transparentOnly = onlyUnwrapTransparentDelegates();

        for (int depth = 0; depth <= MAX_UNWRAP_DEPTH && current != null; depth++) {
            if (currentSlot >= 0 && currentSlot < current.getSlots()) {
                remaining = extractInsertedFromLayer(current, currentSlot, rec.template, preCount, remaining);
                if (remaining <= 0) {
                    return;
                }
                if (fallbackModifiable == null && ItemHandlerList.isSlotModifiable(current, currentSlot)) {
                    fallbackModifiable = (IItemHandlerModifiable) current;
                    fallbackSlot = currentSlot;
                }
            }
            SlotTarget next = unwrapOneStep(current, currentSlot, transparentOnly);
            if (next == null) {
                break;
            }
            current = next.handler;
            currentSlot = next.slot;
        }

        if (remaining > 0 && fallbackModifiable != null && fallbackSlot >= 0
                && fallbackSlot < fallbackModifiable.getSlots()) {
            ItemStack live = fallbackModifiable.getStackInSlot(fallbackSlot);
            if (!live.isEmpty()
                    && sameStack(live, rec.template)
                    && live.getCount() > preCount) {
                int targetCount = Math.max(preCount, live.getCount() - remaining);
                ItemStack restored = targetCount == preCount
                        ? rec.preInsertStack.copy()
                        : GTUtility.copy(targetCount, live);
                fallbackModifiable.setStackInSlot(fallbackSlot, restored);
                return;
            }
        }

        if (remaining > 0) {
            GTLog.logger.error(
                    "Failed to roll back {}x {} inserted into non-modifiable or out-of-bounds IItemHandler {} at slot {}",
                    remaining, rec.template, backing.getClass().getName(), rec.slot);
        }
    }

    private static int extractInsertedFromLayer(@NotNull IItemHandler handler, int slot,
                                                @NotNull ItemStack template, int preCount, int remaining) {
        while (remaining > 0 && slot >= 0 && slot < handler.getSlots()) {
            ItemStack live = handler.getStackInSlot(slot);
            if (live.isEmpty() || !sameStack(live, template)) {
                break;
            }
            int available = live.getCount() - preCount;
            if (available <= 0) {
                break;
            }
            int toPull = Math.min(remaining, available);
            ItemStack pulled = handler.extractItem(slot, toPull, false);
            if (pulled.isEmpty() || pulled.getCount() <= 0) {
                break;
            }
            if (!sameStack(pulled, template)) {
                handler.insertItem(slot, pulled, false);
                break;
            }
            if (pulled.getCount() > toPull) {
                handler.insertItem(slot, GTUtility.copy(pulled.getCount() - toPull, pulled), false);
                remaining -= toPull;
                break;
            }
            remaining -= pulled.getCount();
        }
        return remaining;
    }

    @Nullable
    private static SlotTarget unwrapOneStep(@NotNull IItemHandler handler, int slot,
                                            boolean transparentDelegatesOnly) {
        if (handler instanceof ItemHandlerDelegate delegateWrapper) {
            if (transparentDelegatesOnly && !(handler instanceof ItemHandlerDelegate.SlotPreservingFilter)
                    && handler.getClass() != ItemHandlerDelegate.class) {
                return null;
            }
            IItemHandler next = delegateWrapper.delegate;
            return next != null && next != handler ? new SlotTarget(next, slot) : null;
        }
        if (handler instanceof ItemHandlerProxy proxy) {
            IItemHandler insertSide = proxy.getInsertHandler();
            if (insertSide != null && insertSide != handler && slot >= 0 && slot < insertSide.getSlots()) {
                return new SlotTarget(insertSide, slot);
            }
            return null;
        }
        if (handler instanceof DualHandler dual) {
            IItemHandler next = dual.getItemDelegate();
            return next != handler ? new SlotTarget(next, slot) : null;
        }
        if (handler instanceof VirtualChest virtualChest) {
            return new SlotTarget(virtualChest.getBackingHandler(), slot);
        }
        if (handler instanceof ItemHandlerList list) {
            for (IItemHandler child : list.getBackingHandlers()) {
                int offset = list.getIndexOffset(child);
                int count = list.getSlotCount(child);
                if (offset >= 0 && slot >= offset && slot < offset + count) {
                    int localSlot = slot - offset;
                    return child != handler && localSlot < child.getSlots() ? new SlotTarget(child, localSlot) : null;
                }
            }
        }
        return null;
    }

    @NotNull
    private ItemStack insertIntoSlotLoop(int slot, @NotNull ItemStack stack) {
        ItemStack rem = stack;
        while (!rem.isEmpty() && slot >= 0 && slot < backing.getSlots()) {
            int before = rem.getCount();
            rem = backing.insertItem(slot, rem, false);
            if (rem.getCount() >= before) {
                break;
            }
        }
        return rem;
    }

    private void prepareMutation(@NotNull TransactionContext transaction) {
        boolean needOuterCleanup = !hasSnapshotAt(0) && !hasSnapshotAt(transaction.nestingDepth());
        updateSnapshots(transaction);
        if (needOuterCleanup) {
            transaction.addOuterCloseCallback(outerCleanup);
        }
    }

    @NotNull
    private SlotMirror createAndStoreMirror(int slot, @NotNull ItemStack origRaw, int origCount, int slotLimit) {
        SlotMirror mirror = new SlotMirror(origRaw, origCount, slotLimit);
        modifiedSlots.put(slot, mirror);
        return mirror;
    }

    protected void onOuterClose(TransactionContext.Result result) {
        pendingInsertions = null;
        allowedOpaqueWrites = -1;
        if (!modifiedSlots.isEmpty()) {
            modifiedSlots.clear();
        }
        if (committedExtractions != null) {
            committedExtractions.clear();
        }
        if (committedInsertions != null) {
            committedInsertions.clear();
        }
    }

    private static boolean sameStack(ItemStack a, ItemStack b) {
        return ItemStackHashStrategy.comparingAllButCount().equals(a, b) && a.areCapsCompatible(b);
    }

    static final class SlotMirror {

        final ItemStack origStack;
        final int origCount;
        final int slotLimit;
        ItemStack currStack;
        int currCount;
        int peakBorrowed;

        SlotMirror(@NotNull ItemStack origRaw, int origCount, int slotLimit) {
            this.origStack = origRaw.isEmpty() || origCount <= 0 ? ItemStack.EMPTY : origRaw.copy();
            this.origCount = this.origStack.isEmpty() ? 0 : origCount;
            this.slotLimit = slotLimit;
            this.currStack = this.origStack.isEmpty() ? ItemStack.EMPTY : this.origStack.copy();
            this.currCount = this.origCount;
        }

        private SlotMirror(@NotNull ItemStack origStack, int origCount, int slotLimit,
                           @NotNull ItemStack currStack, int currCount, int peakBorrowed) {
            this.origStack = origStack;
            this.origCount = origCount;
            this.slotLimit = slotLimit;
            this.currStack = currStack;
            this.currCount = currCount;
            this.peakBorrowed = peakBorrowed;
        }

        @NotNull
        ItemStack copyCurrentStack() {
            if (currStack.isEmpty() || currCount <= 0) {
                return ItemStack.EMPTY;
            }
            return GTUtility.copy(currCount, currStack);
        }

        void shrink(int amount) {
            currCount = Math.max(0, currCount - amount);
            if (currCount == 0) {
                currStack = ItemStack.EMPTY;
            }
        }

        void grow(@NotNull ItemStack template, int amount) {
            if (currStack.isEmpty()) {
                currStack = template.copy();
            }
            currCount += amount;
        }

        @NotNull
        SlotMirror copy() {
            return new SlotMirror(origStack, origCount, slotLimit,
                    currStack.isEmpty() ? ItemStack.EMPTY : currStack.copy(), currCount, peakBorrowed);
        }
    }

    private static final class PlannedOp {

        final int slot;
        final ItemStack template;
        final int count;
        boolean opaque;

        PlannedOp(int slot, @NotNull ItemStack template, int count) {
            this.slot = slot;
            this.template = template;
            this.count = count;
        }
    }

    private static final class ExtractedRecord {

        final int slot;
        final ItemStack stack;

        ExtractedRecord(int slot, @NotNull ItemStack stack) {
            this.slot = slot;
            this.stack = stack;
        }
    }

    private static final class InsertedRecord {

        final int slot;
        final ItemStack template;
        final int count;
        final ItemStack preInsertStack;

        InsertedRecord(int slot, @NotNull ItemStack template, int count, @NotNull ItemStack preInsertStack) {
            this.slot = slot;
            this.template = template;
            this.count = count;
            this.preInsertStack = preInsertStack;
        }
    }

    private static final class SlotTarget {

        final IItemHandler handler;
        final int slot;

        SlotTarget(@NotNull IItemHandler handler, int slot) {
            this.handler = handler;
            this.slot = slot;
        }
    }
}
