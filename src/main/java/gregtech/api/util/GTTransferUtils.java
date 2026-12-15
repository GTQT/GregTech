package gregtech.api.util;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.FluidHandlerDelegate;
import gregtech.api.capability.impl.FluidHandlerProxy;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;

import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public class GTTransferUtils {

    public enum FluidTransferStatus {
        SKIPPED,
        COMPLETE,
        ABORTED
    }

    public static final class FluidTransferResult {

        public final FluidTransferStatus status;
        public final int transferred;

        private FluidTransferResult(@NotNull FluidTransferStatus status, int transferred) {
            this.status = status;
            this.transferred = transferred;
        }
    }

    private static final FluidTransferResult TRANSFER_SKIPPED = new FluidTransferResult(FluidTransferStatus.SKIPPED, 0);
    private static final FluidTransferResult TRANSFER_ABORTED_ZERO = new FluidTransferResult(
            FluidTransferStatus.ABORTED, 0);

    public static int transferFluids(@NotNull IFluidHandler sourceHandler, @NotNull IFluidHandler destHandler) {
        return transferFluids(sourceHandler, destHandler, Integer.MAX_VALUE, fluidStack -> true);
    }

    public static int transferFluids(@NotNull IFluidHandler sourceHandler, @NotNull IFluidHandler destHandler,
                                     int transferLimit) {
        return transferFluids(sourceHandler, destHandler, transferLimit, fluidStack -> true);
    }

    public static int transferFluids(@NotNull IFluidHandler sourceHandler, @NotNull IFluidHandler destHandler,
                                     int transferLimit, @NotNull Predicate<FluidStack> fluidFilter) {
        return transferFluidsDetailed(sourceHandler, destHandler, transferLimit, fluidFilter).transferred;
    }

    public static @NotNull FluidTransferResult transferFluidsDetailed(@NotNull IFluidHandler sourceHandler,
                                                                      @NotNull IFluidHandler destHandler,
                                                                      int transferLimit,
                                                                      @NotNull Predicate<FluidStack> fluidFilter) {
        if (transferLimit <= 0) {
            return TRANSFER_SKIPPED;
        }
        IFluidTankProperties[] properties = safeGetTankProperties(sourceHandler, "transferFluids");
        if (properties == null) {
            return TRANSFER_ABORTED_ZERO;
        }
        int fluidLeftToTransfer = transferLimit;

        for (IFluidTankProperties tankProperties : properties) {
            if (tankProperties == null) {
                GTLog.logger.error("transferFluids encountered null tank property from {}", sourceHandler);
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }
            FluidStack currentFluid;
            try {
                currentFluid = tankProperties.getContents();
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error("transferFluids failed reading tank contents from {}", sourceHandler, e);
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }
            if (GTUtility.isEmpty(currentFluid) || !fluidFilter.test(currentFluid)) {
                continue;
            }

            FluidStack drainRequest = new FluidStack(currentFluid, fluidLeftToTransfer);
            FluidStack simulatedDrain;
            try {
                simulatedDrain = sourceHandler.drain(drainRequest, false);
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error(
                        "transferFluids simulated drain of {} mB {} from {} to {} threw exception",
                        fluidLeftToTransfer, drainRequest.getFluid().getName(), sourceHandler, destHandler, e);
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }
            if (GTUtility.isEmpty(simulatedDrain) || !drainRequest.isFluidEqual(simulatedDrain)) {
                continue;
            }

            int simDrainAmount = Math.min(simulatedDrain.amount, fluidLeftToTransfer);
            int canInsertAmount;
            try {
                canInsertAmount = destHandler.fill(new FluidStack(simulatedDrain, simDrainAmount), false);
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error(
                        "transferFluids simulated fill of {} mB {} from {} to {} threw exception",
                        simDrainAmount, simulatedDrain.getFluid().getName(), sourceHandler, destHandler, e);
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }
            int transferAmount = Math.min(canInsertAmount, simDrainAmount);
            if (transferAmount <= 0) {
                continue;
            }

            FluidStack realRequest = new FluidStack(simulatedDrain, transferAmount);
            FluidStack drained;
            try {
                drained = sourceHandler.drain(realRequest, true);
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error(
                        "transferFluids real drain of {} mB {} from {} to {} threw exception",
                        transferAmount, realRequest.getFluid().getName(), sourceHandler, destHandler, e);
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }
            if (GTUtility.isEmpty(drained)) {
                GTLog.logger.error(
                        "transferFluids real drain of {} mB {} from {} to {} returned empty after simulation succeeded",
                        transferAmount, realRequest.getFluid().getName(), sourceHandler, destHandler);
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }
            if (!realRequest.isFluidEqual(drained)) {
                int rolledBack = rollbackFluidToSource(sourceHandler, drained, drained.amount);
                GTLog.logger.error(
                        "Fluid transfer from {} to {} drained unexpected fluid {} (expected {}); rolled back {} of {} mB",
                        sourceHandler, destHandler, drained.getFluid().getName(),
                        realRequest.getFluid().getName(), rolledBack, drained.amount);
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }

            int fillAmount = Math.min(drained.amount, transferAmount);
            int rawFilled;
            try {
                rawFilled = destHandler.fill(new FluidStack(drained, fillAmount), true);
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error(
                        "transferFluids real fill of {} mB {} from {} to {} threw exception; aborting without rollback",
                        fillAmount, drained.getFluid().getName(), sourceHandler, destHandler, e);
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }
            boolean outOfRange = rawFilled < 0 || rawFilled > fillAmount;
            if (outOfRange) {
                GTLog.logger.error(
                        "Destination fluid handler {} returned out-of-range fill {} for {} mB of {} from {}",
                        destHandler, rawFilled, fillAmount, drained.getFluid().getName(), sourceHandler);
            }
            int effectiveFilled = Math.max(0, Math.min(rawFilled, fillAmount));
            if (effectiveFilled < drained.amount) {
                int unfilled = drained.amount - effectiveFilled;
                int rolledBack = rollbackFluidToSource(sourceHandler, drained, unfilled);
                GTLog.logger.error(
                        "Incomplete fluid transfer of {} from {} to {}: drained {} mB, filled {} mB (raw {}), rolled back {} of {} mB",
                        drained.getFluid().getName(), sourceHandler, destHandler,
                        drained.amount, effectiveFilled, rawFilled, rolledBack, unfilled);
            }

            fluidLeftToTransfer -= effectiveFilled;
            if (effectiveFilled < drained.amount || outOfRange) {
                return abortedResult(transferLimit - fluidLeftToTransfer);
            }
            if (fluidLeftToTransfer <= 0) {
                break;
            }
        }
        int totalTransferred = transferLimit - fluidLeftToTransfer;
        return totalTransferred > 0 ?
                new FluidTransferResult(FluidTransferStatus.COMPLETE, totalTransferred) : TRANSFER_SKIPPED;
    }

    public static boolean transferExactFluidStack(@NotNull IFluidHandler sourceHandler,
                                                  @NotNull IFluidHandler destHandler, FluidStack fluidStack) {
        if (GTUtility.isEmpty(fluidStack)) {
            return false;
        }
        int requested = fluidStack.amount;
        return transferExactFluidStackAmount(sourceHandler, destHandler, fluidStack) == requested;
    }

    public static int transferExactFluidStackAmount(@NotNull IFluidHandler sourceHandler,
                                                    @NotNull IFluidHandler destHandler,
                                                    @Nullable FluidStack fluidStack) {
        return transferExactFluidStackDetailed(sourceHandler, destHandler, fluidStack).transferred;
    }

    public static @NotNull FluidTransferResult transferExactFluidStackDetailed(@NotNull IFluidHandler sourceHandler,
                                                                               @NotNull IFluidHandler destHandler,
                                                                               @Nullable FluidStack fluidStack) {
        if (GTUtility.isEmpty(fluidStack)) {
            return TRANSFER_SKIPPED;
        }
        int amount = fluidStack.amount;
        FluidStack request = new FluidStack(fluidStack, amount);
        FluidStack simulatedDrain;
        try {
            simulatedDrain = sourceHandler.drain(request, false);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "Exact fluid transfer simulated drain of {} mB {} from {} to {} threw exception",
                    amount, request.getFluid().getName(), sourceHandler, destHandler, e);
            return TRANSFER_ABORTED_ZERO;
        }
        if (GTUtility.isEmpty(simulatedDrain) || !request.isFluidEqual(simulatedDrain) ||
                simulatedDrain.amount != amount) {
            return TRANSFER_SKIPPED;
        }
        int canInsertAmount;
        try {
            canInsertAmount = destHandler.fill(new FluidStack(request, amount), false);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "Exact fluid transfer simulated fill of {} mB {} from {} to {} threw exception",
                    amount, request.getFluid().getName(), sourceHandler, destHandler, e);
            return TRANSFER_ABORTED_ZERO;
        }
        if (canInsertAmount != amount) {
            return TRANSFER_SKIPPED;
        }

        FluidStack drained;
        try {
            drained = sourceHandler.drain(new FluidStack(request, amount), true);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "Exact fluid transfer real drain of {} mB {} from {} to {} threw exception",
                    amount, request.getFluid().getName(), sourceHandler, destHandler, e);
            return TRANSFER_ABORTED_ZERO;
        }
        if (GTUtility.isEmpty(drained)) {
            GTLog.logger.error(
                    "Exact fluid transfer of {} mB {} from {} to {} drained empty after simulation succeeded",
                    amount, request.getFluid().getName(), sourceHandler, destHandler);
            return TRANSFER_ABORTED_ZERO;
        }
        if (!request.isFluidEqual(drained) || drained.amount != amount) {
            int rolledBack = rollbackFluidToSource(sourceHandler, drained, drained.amount);
            GTLog.logger.error(
                    "Exact fluid transfer from {} to {} drained {} mB of {} (expected {} mB of {}); rolled back {} mB",
                    sourceHandler, destHandler, drained.amount, drained.getFluid().getName(),
                    amount, request.getFluid().getName(), rolledBack);
            return TRANSFER_ABORTED_ZERO;
        }

        int rawFilled;
        try {
            rawFilled = destHandler.fill(new FluidStack(drained, amount), true);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "Exact fluid transfer real fill of {} mB {} from {} to {} threw exception; aborting without rollback",
                    amount, drained.getFluid().getName(), sourceHandler, destHandler, e);
            return TRANSFER_ABORTED_ZERO;
        }
        boolean outOfRange = rawFilled < 0 || rawFilled > amount;
        if (outOfRange) {
            GTLog.logger.error(
                    "Destination fluid handler {} returned out-of-range fill {} for exact {} mB of {} from {}",
                    destHandler, rawFilled, amount, drained.getFluid().getName(), sourceHandler);
        }
        int effectiveFilled = Math.max(0, Math.min(rawFilled, amount));
        if (effectiveFilled < amount) {
            int unfilled = amount - effectiveFilled;
            int rolledBack = rollbackFluidToSource(sourceHandler, drained, unfilled);
            GTLog.logger.error(
                    "Incomplete exact fluid transfer of {} from {} to {}: drained {} mB, filled {} mB (raw {}), rolled back {} of {} mB",
                    drained.getFluid().getName(), sourceHandler, destHandler,
                    amount, effectiveFilled, rawFilled, rolledBack, unfilled);
            return abortedResult(effectiveFilled);
        }
        if (outOfRange) {
            return abortedResult(effectiveFilled);
        }
        return new FluidTransferResult(FluidTransferStatus.COMPLETE, effectiveFilled);
    }

    private static FluidTransferResult abortedResult(int transferred) {
        return transferred == 0 ? TRANSFER_ABORTED_ZERO :
                new FluidTransferResult(FluidTransferStatus.ABORTED, transferred);
    }

    public static final class ItemInsertResult {

        public final @NotNull ItemStack remainder;
        public final int confirmedInserted;
        public final boolean contractViolated;

        public ItemInsertResult(@NotNull ItemStack remainder, int confirmedInserted, boolean contractViolated) {
            this.remainder = remainder;
            this.confirmedInserted = confirmedInserted;
            this.contractViolated = contractViolated;
        }
    }

    public static void moveInventoryItems(IItemHandler sourceInventory, IItemHandler targetInventory) {
        moveInventoryItems(sourceInventory, targetInventory, stack -> true);
    }

    public static void moveInventoryItems(IItemHandler sourceInventory, IItemHandler targetInventory,
                                          Predicate<ItemStack> predicate) {
        for (int srcIndex = 0; srcIndex < sourceInventory.getSlots(); srcIndex++) {
            ItemStack sourceStack = sourceInventory.extractItem(srcIndex, Integer.MAX_VALUE, true);
            if (sourceStack.isEmpty() || (predicate != null && !predicate.test(sourceStack))) {
                continue;
            }
            ItemStack remainder = insertItem(targetInventory, sourceStack.copy(), true);
            int amountToInsert = sourceStack.getCount() - remainder.getCount();
            if (amountToInsert > 0) {
                sourceStack = sourceInventory.extractItem(srcIndex, amountToInsert, false);
                if (sourceStack.isEmpty()) {
                    continue;
                }
                ItemInsertResult insertResult = insertItemDetailed(targetInventory, sourceStack.copy(), false);
                if (!insertResult.remainder.isEmpty()) {
                    returnItemsToSource(sourceInventory, srcIndex, insertResult.remainder);
                }
                if (insertResult.contractViolated || insertResult.confirmedInserted == 0) {
                    break;
                }
            }
        }
    }

    @NotNull
    public static ItemStack returnItemsToSource(@Nullable IItemHandler sourceInventory, int preferredSlot,
                                                @NotNull ItemStack remainder) {
        ItemStack leftover = tryReturnItemsToSource(sourceInventory, preferredSlot, remainder);
        if (!leftover.isEmpty()) {
            GTLog.logger.error("Failed returning {} uninserted items to source {} (preferred slot {})",
                    leftover, sourceInventory, preferredSlot);
        }
        return leftover;
    }

    @NotNull
    public static ItemStack tryReturnItemsToSource(@Nullable IItemHandler sourceInventory, int preferredSlot,
                                                   @NotNull ItemStack remainder) {
        return tryReturnItemsToSource(sourceInventory, preferredSlot, remainder, 0, true, true);
    }

    @NotNull
    public static ItemStack tryReturnItemsToSource(@Nullable IItemHandler sourceInventory, int preferredSlot,
                                                   @NotNull ItemStack remainder, int depth) {
        return tryReturnItemsToSource(sourceInventory, preferredSlot, remainder, depth, true, true);
    }

    @NotNull
    public static ItemStack tryReturnItemsToSource(@Nullable IItemHandler sourceInventory, int preferredSlot,
                                                   @NotNull ItemStack remainder, int depth,
                                                   boolean allowCrossSlotFallback) {
        return tryReturnItemsToSource(sourceInventory, preferredSlot, remainder, depth, allowCrossSlotFallback, true);
    }

    @NotNull
    public static ItemStack tryReturnItemsToSource(@Nullable IItemHandler sourceInventory, int preferredSlot,
                                                   @NotNull ItemStack remainder, int depth,
                                                   boolean allowCrossSlotFallback, boolean allowFilterUnwrap) {
        if (sourceInventory == null || remainder.isEmpty() || depth > 8) {
            return remainder.isEmpty() ? ItemStack.EMPTY : remainder;
        }
        ItemStack leftover = remainder.copy();
        if (sourceInventory instanceof ItemHandlerDelegate delegate &&
                (sourceInventory.getClass() == ItemHandlerDelegate.class ||
                        (allowFilterUnwrap && sourceInventory instanceof ItemHandlerDelegate.SlotPreservingFilter))) {
            if (depth >= 8 || delegate.delegate == null || delegate.delegate == sourceInventory) {
                return leftover;
            }
            leftover = tryReturnItemsToSource(delegate.delegate, preferredSlot, leftover, depth + 1, false,
                    allowFilterUnwrap);
            if (!leftover.isEmpty() && allowCrossSlotFallback && !containsItemHandlerProxy(sourceInventory, 0)) {
                ItemInsertResult fallback = insertItemDetailed(sourceInventory, leftover, false);
                return fallback.contractViolated ? ItemStack.EMPTY : fallback.remainder;
            }
            return leftover;
        }
        if (sourceInventory instanceof ItemHandlerProxy proxy) {
            return proxy.returnExtractedItem(preferredSlot, leftover, depth, allowCrossSlotFallback, allowFilterUnwrap);
        }
        if (sourceInventory instanceof ItemHandlerList list) {
            if (depth >= 8) {
                return leftover;
            }
            if (preferredSlot >= 0) {
                for (IItemHandler child : list.getBackingHandlers()) {
                    int offset = list.getIndexOffset(child);
                    int slots = list.getSlotCount(child);
                    if (offset >= 0 && preferredSlot >= offset && preferredSlot < offset + slots) {
                        leftover = tryReturnItemsToSource(child, preferredSlot - offset, leftover, depth + 1,
                                allowCrossSlotFallback, allowFilterUnwrap);
                        break;
                    }
                }
            }
            if (!leftover.isEmpty() && allowCrossSlotFallback && !containsItemHandlerProxy(list, 0)) {
                ItemInsertResult fallback = insertItemDetailed(list, leftover, false);
                return fallback.contractViolated ? ItemStack.EMPTY : fallback.remainder;
            }
            return leftover;
        }
        if (sourceInventory instanceof ItemHandlerDelegate && containsItemHandlerProxy(sourceInventory, 0)) {
            return leftover;
        }
        if (preferredSlot >= 0 && preferredSlot < sourceInventory.getSlots()) {
            int requested = leftover.getCount();
            ItemStack raw = sourceInventory.insertItem(preferredSlot, leftover, false);
            if (raw.isEmpty()) {
                return ItemStack.EMPTY;
            }
            if (raw.getCount() > requested || !ItemHandlerHelper.canItemStacksStack(leftover, raw)) {
                GTLog.logger.error(
                        "Source item handler {} returned invalid remainder {} for {} requested at preferred slot {}",
                        sourceInventory, raw, requested, preferredSlot);
                return ItemStack.EMPTY;
            }
            leftover = raw;
        }
        if (!leftover.isEmpty() && allowCrossSlotFallback) {
            ItemInsertResult fallback = insertItemDetailed(sourceInventory, leftover, false);
            return fallback.contractViolated ? ItemStack.EMPTY : fallback.remainder;
        }
        return leftover;
    }

    private static boolean containsItemHandlerProxy(@Nullable IItemHandler handler, int depth) {
        if (handler == null) {
            return false;
        }
        if (depth >= 8) {
            return true;
        }
        if (handler instanceof ItemHandlerProxy) {
            return true;
        }
        if (handler instanceof ItemHandlerDelegate delegate) {
            return containsItemHandlerProxy(delegate.delegate, depth + 1);
        }
        if (handler instanceof ItemHandlerList list) {
            for (IItemHandler child : list.getBackingHandlers()) {
                if (containsItemHandlerProxy(child, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Simulates the insertion of items into a target inventory, then optionally performs the insertion.
     * <br />
     * <br />
     * Simulating will not modify any of the input parameters. Insertion will either succeed completely, or fail
     * without modifying anything.
     * This method should be called with {@code simulate} {@code true} first, then {@code simulate} {@code false},
     * only if it returned {@code true}.
     *
     * @param handler  the target inventory
     * @param simulate whether to simulate ({@code true}) or actually perform the insertion ({@code false})
     * @param items    the items to insert into {@code handler}.
     * @return {@code true} if the insertion succeeded, {@code false} otherwise.
     */
    public static boolean addItemsToItemHandler(final IItemHandler handler,
                                                final boolean simulate,
                                                final List<ItemStack> items) {
        // determine if there is sufficient room to insert all items into the target inventory
        if (simulate) {
            OverlayedItemHandler overlayedItemHandler = new OverlayedItemHandler(handler);
            Object2IntMap<ItemStack> stackKeyMap = GTHashMaps.fromItemStackCollection(items);

            for (Object2IntMap.Entry<ItemStack> entry : stackKeyMap.object2IntEntrySet()) {
                int amountToInsert = entry.getIntValue();
                int amount = overlayedItemHandler.insertStackedItemStack(entry.getKey(), amountToInsert);
                if (amount > 0) {
                    return false;
                }
            }
            return true;
        }

        // perform the merge.
        items.forEach(stack -> insertItem(handler, stack, false));
        return true;
    }

    /**
     * Simulates the insertion of fluid into a target fluid handler, then optionally performs the insertion.
     * <br />
     * <br />
     * Simulating will not modify any of the input parameters. Insertion will either succeed completely, or fail
     * without modifying anything.
     * This method should be called with {@code simulate} {@code true} first, then {@code simulate} {@code false},
     * only if it returned {@code true}.
     *
     * @param fluidHandler the target inventory
     * @param simulate     whether to simulate ({@code true}) or actually perform the insertion ({@code false})
     * @param fluidStacks  the items to insert into {@code fluidHandler}.
     * @return {@code true} if the insertion succeeded, {@code false} otherwise.
     */
    public static boolean addFluidsToFluidHandler(IMultipleTankHandler fluidHandler,
                                                  boolean simulate,
                                                  List<FluidStack> fluidStacks) {
        if (simulate) {
            OverlayedFluidHandler overlayedFluidHandler = new OverlayedFluidHandler(fluidHandler);
            for (FluidStack fluidStack : fluidStacks) {
                int inserted = overlayedFluidHandler.insertFluid(fluidStack, fluidStack.amount);
                if (inserted != fluidStack.amount) {
                    return false;
                }
            }
            return true;
        }

        for (FluidStack fluidStack : fluidStacks) {
            fluidHandler.fill(fluidStack, true);
        }
        return true;
    }

    /**
     * Inserts items by trying to fill slots with the same item first, and then fill empty slots.
     */
    public static ItemStack insertItem(IItemHandler handler, ItemStack stack, boolean simulate) {
        return insertItemDetailed(handler, stack, simulate).remainder;
    }

    public static @NotNull ItemInsertResult insertItemDetailed(IItemHandler handler, ItemStack stack,
                                                               boolean simulate) {
        if (handler == null || stack.isEmpty()) {
            return new ItemInsertResult(stack, 0, false);
        }
        if (handler instanceof ItemNetHandler netHandler) {
            ItemInsertResult pipeResult = netHandler.insertItemDetailed(stack, simulate);
            if (pipeResult != null) {
                return pipeResult;
            }
        }
        IItemHandler unwrapped = ItemHandlerDelegate.unwrapTransparent(handler);
        if (unwrapped instanceof ItemNetHandler netHandler && unwrapped != handler) {
            ItemInsertResult[] captured = new ItemInsertResult[1];
            boolean[] unstubbedMock = new boolean[1];
            IItemHandler captureLeaf = new ItemHandlerDelegate(netHandler) {
                @NotNull
                @Override
                public ItemStack insertItem(int slot, @NotNull ItemStack s, boolean sim) {
                    ItemInsertResult res = netHandler.insertItemDetailed(s, sim);
                    if (res != null) {
                        captured[0] = res;
                        return res.remainder;
                    }
                    unstubbedMock[0] = true;
                    return s;
                }
            };
            IItemHandler rebound = ItemHandlerDelegate.rebindTransparent(handler, captureLeaf);
            if (rebound != null) {
                ItemStack rem = rebound.insertItem(0, stack, simulate);
                if (captured[0] != null) {
                    return captured[0];
                }
                if (!unstubbedMock[0]) {
                    return new ItemInsertResult(rem, 0, false);
                }
            }
        }

        IntList emptySlots = new IntArrayList();
        int slots = handler.getSlots();
        int confirmedInserted = 0;

        for (int i = 0; i < slots; i++) {
            ItemStack slotStack = handler.getStackInSlot(i);
            if (slotStack.isEmpty()) {
                emptySlots.add(i);
            } else if (ItemHandlerHelper.canItemStacksStack(stack, slotStack)) {
                int requested = stack.getCount();
                ItemStack next = handler.insertItem(i, stack, simulate);
                if (next.isEmpty()) {
                    confirmedInserted += requested;
                    return new ItemInsertResult(ItemStack.EMPTY, confirmedInserted, false);
                }
                if (!ItemHandlerHelper.canItemStacksStack(stack, next)) {
                    GTLog.logger.error(
                            "Item handler {} returned mismatched remainder {} for {} at slot {}",
                            handler, next, stack, i);
                    return new ItemInsertResult(
                            simulate ? ItemHandlerHelper.copyStackWithSize(stack, requested) : ItemStack.EMPTY,
                            confirmedInserted, true);
                }
                if (next.getCount() > requested) {
                    GTLog.logger.error(
                            "Item handler {} returned inflated remainder {} for {} requested at slot {}",
                            handler, next, requested, i);
                    return new ItemInsertResult(ItemHandlerHelper.copyStackWithSize(stack, requested),
                            confirmedInserted, true);
                }
                confirmedInserted += requested - next.getCount();
                stack = next;
            }
        }

        for (int idx = 0; idx < emptySlots.size(); idx++) {
            int slot = emptySlots.getInt(idx);
            int requested = stack.getCount();
            ItemStack next = handler.insertItem(slot, stack, simulate);
            if (next.isEmpty()) {
                confirmedInserted += requested;
                return new ItemInsertResult(ItemStack.EMPTY, confirmedInserted, false);
            }
            if (!ItemHandlerHelper.canItemStacksStack(stack, next)) {
                GTLog.logger.error(
                        "Item handler {} returned mismatched remainder {} for {} at slot {}",
                        handler, next, stack, slot);
                return new ItemInsertResult(
                        simulate ? ItemHandlerHelper.copyStackWithSize(stack, requested) : ItemStack.EMPTY,
                        confirmedInserted, true);
            }
            if (next.getCount() > requested) {
                GTLog.logger.error(
                        "Item handler {} returned inflated remainder {} for {} requested at slot {}",
                        handler, next, requested, slot);
                return new ItemInsertResult(ItemHandlerHelper.copyStackWithSize(stack, requested),
                        confirmedInserted, true);
            }
            confirmedInserted += requested - next.getCount();
            stack = next;
        }
        return new ItemInsertResult(stack, confirmedInserted, false);
    }

    /**
     * Only inerts to empty slots. Perfect for not stackable items
     */
    public static ItemStack insertToEmpty(IItemHandler handler, ItemStack stack, boolean simulate) {
        if (handler == null || stack.isEmpty()) {
            return stack;
        }
        int slots = handler.getSlots();
        for (int i = 0; i < slots; i++) {
            ItemStack slotStack = handler.getStackInSlot(i);
            if (slotStack.isEmpty()) {
                stack = handler.insertItem(i, stack, simulate);
                if (stack.isEmpty()) {
                    return ItemStack.EMPTY;
                }
            }
        }
        return stack;
    }

    // TODO try to remove this one day
    public static void fillInternalTankFromFluidContainer(IFluidHandler fluidHandler,
                                                          IItemHandlerModifiable itemHandler, int inputSlot,
                                                          int outputSlot) {
        if (fluidHandler == null || itemHandler == null) {
            return;
        }
        ItemStack inputContainerStack = itemHandler.extractItem(inputSlot, 1, true);
        if (inputContainerStack.isEmpty()) {
            return;
        }
        FluidActionResult preSimResult = safeTryEmptyContainer(inputContainerStack, fluidHandler, false);
        if (!preSimResult.isSuccess()) {
            return;
        }
        ItemStack preSimRemaining = preSimResult.getResult();
        if (ItemStack.areItemStacksEqual(inputContainerStack, preSimRemaining)) {
            return;
        }
        if (!preSimRemaining.isEmpty()) {
            ItemStack preSimCopy = safeCopyStack(preSimRemaining);
            if (preSimCopy == null || !itemHandler.insertItem(outputSlot, preSimCopy, true).isEmpty()) {
                return;
            }
        }

        ItemStack extracted = itemHandler.extractItem(inputSlot, 1, false);
        if (extracted.isEmpty()) {
            return;
        }
        if (!ItemStack.areItemStacksEqual(inputContainerStack, extracted)) {
            restoreItemToSlot(itemHandler, inputSlot, extracted);
            GTLog.logger.error(
                    "Input slot {} extracted unexpected container {} (expected {}) before filling {}",
                    inputSlot, extracted, inputContainerStack, fluidHandler);
            return;
        }

        TrackingFluidHandler postSimTracker = new TrackingFluidHandler(fluidHandler);
        FluidActionResult postSimResult = safeTryEmptyContainer(extracted, postSimTracker, false);
        ItemStack postSimRemaining = postSimResult.isSuccess() ? postSimResult.getResult() : ItemStack.EMPTY;
        if (!postSimResult.isSuccess() || postSimTracker.simulatedAmount <= 0 ||
                postSimTracker.simulatedFluid == null || ItemStack.areItemStacksEqual(extracted, postSimRemaining)) {
            restoreItemToSlot(itemHandler, inputSlot, extracted);
            return;
        }
        if (!postSimRemaining.isEmpty()) {
            ItemStack postSimCopy = safeCopyStack(postSimRemaining);
            if (postSimCopy == null || !itemHandler.insertItem(outputSlot, postSimCopy, true).isEmpty()) {
                restoreItemToSlot(itemHandler, inputSlot, extracted);
                return;
            }
        }
        int simAmount = postSimTracker.simulatedAmount;
        FluidStack simFluid = postSimTracker.simulatedFluid;
        ItemStack verifiedByInt = probeDrainExactByInt(extracted, simFluid, simAmount, itemHandler, outputSlot);
        if (verifiedByInt == null) {
            restoreItemToSlot(itemHandler, inputSlot, extracted);
            return;
        }

        TrackingFluidHandler trackingHandler = new TrackingFluidHandler(fluidHandler);
        FluidActionResult realResult = safeTryEmptyContainer(extracted, trackingHandler, true);
        if (trackingHandler.realFillThrew) {
            if (realResult.isSuccess()) {
                ItemStack fallback = realResult.getResult();
                if (!fallback.isEmpty() && !ItemStack.areItemStacksEqual(extracted, fallback)) {
                    deliverContainerOrRestoreInput(itemHandler, inputSlot, outputSlot, fallback);
                }
            }
            return;
        }
        if (trackingHandler.actualFilled <= 0 || trackingHandler.filledFluid == null) {
            restoreItemToSlot(itemHandler, inputSlot, extracted);
            if (realResult.isSuccess()) {
                GTLog.logger.error(
                        "Fluid container empty of {} reported success but filled 0 mB into {}",
                        extracted, fluidHandler);
            }
            return;
        }
        if (!realResult.isSuccess()) {
            int rolledBack = rollbackTrackedFill(trackingHandler);
            if (rolledBack == trackingHandler.actualFilled) {
                restoreItemToSlot(itemHandler, inputSlot, extracted);
            } else {
                ItemStack fallback = drainExactFromContainerCopy(
                        extracted, trackingHandler.filledFluid, trackingHandler.actualFilled);
                if ((fallback == null || fallback.isEmpty() || ItemStack.areItemStacksEqual(extracted, fallback)) &&
                        trackingHandler.actualFilled == simAmount &&
                        simFluid.isFluidEqual(trackingHandler.filledFluid) &&
                        !verifiedByInt.isEmpty() && !ItemStack.areItemStacksEqual(extracted, verifiedByInt)) {
                    fallback = verifiedByInt;
                }
                if (fallback != null && !fallback.isEmpty() && !ItemStack.areItemStacksEqual(extracted, fallback)) {
                    deliverContainerOrRestoreInput(itemHandler, inputSlot, outputSlot, fallback);
                }
            }
            GTLog.logger.error(
                    "Fluid container empty of {} failed after filling {} mB of {} into {}; rolled back {} mB",
                    extracted, trackingHandler.actualFilled, trackingHandler.filledFluid.getFluid().getName(),
                    fluidHandler, rolledBack);
            return;
        }

        ItemStack remainingItem = realResult.getResult();
        if (trackingHandler.actualFilled < trackingHandler.requestedFillAmount) {
            ItemStack partialRemaining = drainExactFromContainerCopy(
                    extracted, trackingHandler.filledFluid, trackingHandler.actualFilled);
            if (partialRemaining == null) {
                int rolledBack = rollbackTrackedFill(trackingHandler);
                if (rolledBack == trackingHandler.actualFilled) {
                    restoreItemToSlot(itemHandler, inputSlot, extracted);
                } else if (!remainingItem.isEmpty() && !ItemStack.areItemStacksEqual(extracted, remainingItem)) {
                    deliverContainerOrRestoreInput(itemHandler, inputSlot, outputSlot, remainingItem);
                }
                GTLog.logger.error(
                        "Fluid container {} drained {} mB of {} but {} accepted {} mB; rolled back {} mB",
                        extracted, trackingHandler.requestedFillAmount,
                        trackingHandler.filledFluid.getFluid().getName(),
                        fluidHandler, trackingHandler.actualFilled, rolledBack);
                return;
            }
            remainingItem = partialRemaining;
        }

        if (ItemStack.areItemStacksEqual(extracted, remainingItem)) {
            int rolledBack = rollbackTrackedFill(trackingHandler);
            if (rolledBack == trackingHandler.actualFilled) {
                restoreItemToSlot(itemHandler, inputSlot, extracted);
            }
            GTLog.logger.error(
                    "Fluid container {} did not change after filling {} mB into {}; rolled back {} mB",
                    extracted, trackingHandler.actualFilled, fluidHandler, rolledBack);
            return;
        }

        if (remainingItem.isEmpty()) {
            return;
        }
        if (!ItemStack.areItemStacksEqual(verifiedByInt, remainingItem)) {
            ItemStack probeCopy = safeCopyStack(remainingItem);
            if (!itemHandler.insertItem(outputSlot, probeCopy != null ? probeCopy : remainingItem, true).isEmpty()) {
                settleRefusedContainerOutput(trackingHandler, itemHandler, inputSlot, outputSlot, extracted,
                        remainingItem);
                return;
            }
        }
        ItemStack outputBefore = safeCopyStack(itemHandler.getStackInSlot(outputSlot));
        ItemStack toInsert = safeCopyStack(remainingItem);
        ItemStack leftover = itemHandler.insertItem(outputSlot, toInsert != null ? toInsert : remainingItem, false);
        if (!leftover.isEmpty()) {
            if (outputBefore != null &&
                    !ItemStack.areItemStacksEqual(outputBefore, itemHandler.getStackInSlot(outputSlot))) {
                itemHandler.setStackInSlot(outputSlot, outputBefore);
            }
            settleRefusedContainerOutput(trackingHandler, itemHandler, inputSlot, outputSlot, extracted,
                    remainingItem);
        }
    }

    private static void deliverContainerOrRestoreInput(@NotNull IItemHandlerModifiable itemHandler,
                                                       int inputSlot, int outputSlot,
                                                       @NotNull ItemStack container) {
        ItemStack toInsert = safeCopyStack(container);
        ItemStack unreturned = itemHandler.insertItem(outputSlot, toInsert != null ? toInsert : container, false);
        if (!unreturned.isEmpty()) {
            restoreItemToSlot(itemHandler, inputSlot, unreturned);
        }
    }

    @Nullable
    private static ItemStack probeDrainExactByInt(@NotNull ItemStack extracted, @NotNull FluidStack simFluid,
                                                  int simAmount, @NotNull IItemHandlerModifiable itemHandler,
                                                  int outputSlot) {
        try {
            ItemStack copy = ItemHandlerHelper.copyStackWithSize(extracted, 1);
            IFluidHandlerItem handler = FluidUtil.getFluidHandler(copy);
            if (handler == null) {
                return null;
            }
            FluidStack drained = handler.drain(simAmount, true);
            if (GTUtility.isEmpty(drained) || !simFluid.isFluidEqual(drained) || drained.amount != simAmount) {
                return null;
            }
            ItemStack rem = handler.getContainer();
            if (ItemStack.areItemStacksEqual(extracted, rem)) {
                return null;
            }
            if (!rem.isEmpty()) {
                ItemStack probeCopy = safeCopyStack(rem);
                if (!itemHandler.insertItem(outputSlot, probeCopy != null ? probeCopy : rem, true).isEmpty()) {
                    return null;
                }
            }
            return rem;
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "Pre-commit int-drain probe of {} mB {} from {} threw exception",
                    simAmount, simFluid.getFluid().getName(), extracted, e);
            return null;
        }
    }

    @Nullable
    private static ItemStack safeCopyStack(@NotNull ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        try {
            return stack.copy();
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Failed copying ItemStack {} (external capability init threw)", stack, e);
            return null;
        }
    }

    private static void settleRefusedContainerOutput(@NotNull TrackingFluidHandler trackingHandler,
                                                     @NotNull IItemHandlerModifiable itemHandler,
                                                     int inputSlot, int outputSlot,
                                                     @NotNull ItemStack extracted, @NotNull ItemStack remainingItem) {
        int rolledBack = rollbackTrackedFill(trackingHandler);
        if (rolledBack == trackingHandler.actualFilled) {
            restoreItemToSlot(itemHandler, inputSlot, extracted);
        } else {
            restoreItemToSlot(itemHandler, inputSlot, remainingItem);
        }
        GTLog.logger.error(
                "Output slot {} refused container {} after filling {} mB of {} into {}; rolled back {} mB",
                outputSlot, remainingItem, trackingHandler.actualFilled,
                trackingHandler.filledFluid.getFluid().getName(), trackingHandler.delegate, rolledBack);
    }

    private static @NotNull FluidActionResult safeTryEmptyContainer(@NotNull ItemStack container,
                                                                    @NotNull IFluidHandler fluidHandler,
                                                                    boolean doDrain) {
        try {
            return FluidUtil.tryEmptyContainer(container, fluidHandler, Integer.MAX_VALUE, null, doDrain);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "FluidUtil.tryEmptyContainer(doDrain={}) failed for {} into {}",
                    doDrain, container, fluidHandler, e);
            return FluidActionResult.FAILURE;
        }
    }

    @Nullable
    private static ItemStack drainExactFromContainerCopy(@NotNull ItemStack inputContainerStack,
                                                         @NotNull FluidStack fluid, int amount) {
        FluidStack request = new FluidStack(fluid, amount);
        try {
            ItemStack copy = ItemHandlerHelper.copyStackWithSize(inputContainerStack, 1);
            IFluidHandlerItem handler = FluidUtil.getFluidHandler(copy);
            if (handler == null) {
                return null;
            }
            FluidStack simDrained = handler.drain(request, false);
            if (GTUtility.isEmpty(simDrained) || !request.isFluidEqual(simDrained) || simDrained.amount != amount) {
                return null;
            }
            FluidStack actualDrained = handler.drain(new FluidStack(fluid, amount), true);
            if (GTUtility.isEmpty(actualDrained) || !request.isFluidEqual(actualDrained) ||
                    actualDrained.amount != amount) {
                return null;
            }
            return handler.getContainer();
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "Partial container drain of {} mB {} from {} threw exception",
                    amount, fluid.getFluid().getName(), inputContainerStack, e);
            return null;
        }
    }

    public static int rollbackFluidToSource(@NotNull IFluidHandler sourceHandler, @NotNull FluidStack fluid,
                                            int amount) {
        if (amount <= 0) {
            return 0;
        }
        IFluidHandler target = resolveSourceRollbackTarget(sourceHandler);
        if (target == null) {
            GTLog.logger.error(
                    "Skipped fluid rollback of {} mB {} into split proxy source {} to avoid contaminating input tank",
                    amount, fluid.getFluid().getName(), sourceHandler);
            return 0;
        }
        try {
            int rawFilled = target.fill(new FluidStack(fluid, amount), true);
            if (rawFilled < 0 || rawFilled > amount) {
                GTLog.logger.error(
                        "Rollback fill into {} returned out-of-range {} for {} mB of {}",
                        target, rawFilled, amount, fluid.getFluid().getName());
            }
            return Math.max(0, Math.min(rawFilled, amount));
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "Rollback fill of {} mB {} into {} threw exception",
                    amount, fluid.getFluid().getName(), target, e);
            return 0;
        }
    }

    private static int rollbackTrackedFill(@NotNull TrackingFluidHandler trackingHandler) {
        int amount = trackingHandler.actualFilled;
        FluidStack filledFluid = trackingHandler.filledFluid;
        IFluidHandler fillTarget = trackingHandler.fillRollbackTarget;
        if (amount <= 0 || filledFluid == null || fillTarget == null) {
            return 0;
        }
        if (fillTarget instanceof IMultipleTankHandler) {
            if (!trackingHandler.multiTankRollbackValid || trackingHandler.recordedDeltas == null ||
                    trackingHandler.recordedDeltas.isEmpty()) {
                return 0;
            }
            return rollbackMultipleTankDeltas(trackingHandler.recordedDeltas, filledFluid, amount);
        }
        if (!(fillTarget instanceof IFluidTank)) {
            IFluidTankProperties[] props = safeGetTankProperties(fillTarget, "rollbackTrackedFill");
            if (props == null || props.length != 1) {
                return 0;
            }
        }
        return rollbackSingleTankExact(fillTarget, filledFluid, amount);
    }

    private static int rollbackMultipleTankDeltas(@NotNull List<TankDelta> deltas, @NotNull FluidStack filledFluid,
                                                  int expectedTotal) {
        int sum = 0;
        for (TankDelta delta : deltas) {
            try {
                if (delta.entry.getDelegate() != delta.expectedDelegate) {
                    GTLog.logger.error("Multi-tank entry delegate changed before simulated rollback drain on {}",
                            delta.entry);
                    return 0;
                }
                FluidStack simDrained = delta.entry.drain(new FluidStack(filledFluid, delta.amount), false);
                if (GTUtility.isEmpty(simDrained) || !filledFluid.isFluidEqual(simDrained) ||
                        simDrained.amount != delta.amount) {
                    return 0;
                }
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error(
                        "Simulated multi-tank rollback drain of {} mB {} from {} threw exception",
                        delta.amount, filledFluid.getFluid().getName(), delta.entry, e);
                return 0;
            }
            sum += delta.amount;
        }
        if (sum != expectedTotal) {
            return 0;
        }

        List<TankDelta> drainedSoFar = new ArrayList<>(deltas.size());
        for (TankDelta delta : deltas) {
            FluidStack drained;
            try {
                if (delta.entry.getDelegate() != delta.expectedDelegate) {
                    GTLog.logger.error("Multi-tank entry delegate changed before real rollback drain on {}",
                            delta.entry);
                    refillTankDeltas(drainedSoFar, filledFluid);
                    return 0;
                }
                drained = delta.entry.drain(new FluidStack(filledFluid, delta.amount), true);
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error(
                        "Real multi-tank rollback drain of {} mB {} from {} threw exception",
                        delta.amount, filledFluid.getFluid().getName(), delta.entry, e);
                refillTankDeltas(drainedSoFar, filledFluid);
                return 0;
            }
            if (GTUtility.isEmpty(drained) || !filledFluid.isFluidEqual(drained) || drained.amount != delta.amount) {
                if (!GTUtility.isEmpty(drained)) {
                    refillSingleDelta(delta, drained, drained.amount);
                }
                refillTankDeltas(drainedSoFar, filledFluid);
                GTLog.logger.error(
                        "Multi-tank rollback drain mismatch on {} for {} mB of {}",
                        delta.entry, delta.amount, filledFluid.getFluid().getName());
                return 0;
            }
            drainedSoFar.add(delta);
        }
        return expectedTotal;
    }

    private static void refillTankDeltas(@NotNull List<TankDelta> drainedSoFar, @NotNull FluidStack fluid) {
        for (TankDelta delta : drainedSoFar) {
            refillSingleDelta(delta, fluid, delta.amount);
        }
    }

    private static void refillSingleDelta(@NotNull TankDelta delta, @NotNull FluidStack fluid, int amount) {
        if (amount <= 0) {
            return;
        }
        if (delta.expectedDelegate instanceof IFluidHandler delegateHandler) {
            rollbackFluidToSource(delegateHandler, fluid, amount);
            return;
        }
        try {
            int rawFilled = delta.expectedDelegate.fill(new FluidStack(fluid, amount), true);
            if (rawFilled < 0 || rawFilled > amount) {
                GTLog.logger.error(
                        "Rollback fill into pure tank {} returned out-of-range {} for {} mB of {}",
                        delta.expectedDelegate, rawFilled, amount, fluid.getFluid().getName());
            }
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Failed refilling pure tank delegate {} during rollback abort",
                    delta.expectedDelegate, e);
        }
    }

    private static int rollbackSingleTankExact(@NotNull IFluidHandler fillTarget, @NotNull FluidStack filledFluid,
                                               int amount) {
        try {
            FluidStack simDrained = fillTarget.drain(new FluidStack(filledFluid, amount), false);
            if (GTUtility.isEmpty(simDrained) || !filledFluid.isFluidEqual(simDrained) ||
                    simDrained.amount != amount) {
                return 0;
            }
            FluidStack drained = fillTarget.drain(new FluidStack(filledFluid, amount), true);
            if (GTUtility.isEmpty(drained)) {
                return 0;
            }
            if (!filledFluid.isFluidEqual(drained)) {
                rollbackFluidToSource(fillTarget, drained, drained.amount);
                GTLog.logger.error(
                        "Fluid rollback drained unexpected fluid {} while rolling back {} mB of {} from {}",
                        drained.getFluid().getName(), amount, filledFluid.getFluid().getName(), fillTarget);
                return 0;
            }
            if (drained.amount > amount) {
                rollbackFluidToSource(fillTarget, drained, drained.amount - amount);
                return amount;
            }
            if (drained.amount < amount) {
                rollbackFluidToSource(fillTarget, drained, drained.amount);
                return 0;
            }
            return amount;
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error(
                    "Fluid fill rollback of {} mB {} from {} threw exception",
                    amount, filledFluid.getFluid().getName(), fillTarget, e);
            return 0;
        }
    }

    @Nullable
    private static IFluidHandler resolveFillRollbackTarget(@NotNull IFluidHandler handler) {
        IFluidHandler current = handler;
        for (int depth = 0; depth < 8; depth++) {
            if (current.getClass() == FluidHandlerProxy.class) {
                FluidHandlerProxy proxy = (FluidHandlerProxy) current;
                if (proxy.input == null) {
                    return null;
                }
                current = proxy.input;
                continue;
            }
            if (containsFluidHandlerProxy(current)) {
                return null;
            }
            return current;
        }
        return null;
    }

    @Nullable
    private static IFluidHandler resolveSourceRollbackTarget(@NotNull IFluidHandler sourceHandler) {
        IFluidHandler current = sourceHandler;
        for (int depth = 0; depth < 8; depth++) {
            if (current.getClass() == FluidHandlerProxy.class) {
                FluidHandlerProxy proxy = (FluidHandlerProxy) current;
                if (proxy.output == null) {
                    return null;
                }
                current = proxy.output;
                continue;
            }
            if (containsFluidHandlerProxy(current)) {
                return null;
            }
            return current;
        }
        return null;
    }

    private static boolean containsFluidHandlerProxy(@Nullable IFluidHandler handler) {
        IFluidHandler current = handler;
        for (int depth = 0; depth < 8 && current != null; depth++) {
            if (current instanceof FluidHandlerProxy) {
                return true;
            }
            if (current instanceof FluidHandlerDelegate delegate) {
                current = delegate.delegate;
                continue;
            }
            return false;
        }
        return current != null;
    }

    @Nullable
    private static IFluidTankProperties[] safeGetTankProperties(@NotNull IFluidHandler handler,
                                                                @NotNull String context) {
        try {
            return handler.getTankProperties();
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("{} failed querying tank properties from {}", context, handler, e);
            return null;
        }
    }

    private static void restoreItemToSlot(@NotNull IItemHandlerModifiable itemHandler, int slot,
                                          @NotNull ItemStack stack) {
        ItemStack toInsert = safeCopyStack(stack);
        ItemStack leftover = itemHandler.insertItem(slot, toInsert != null ? toInsert : stack, false);
        if (leftover.isEmpty()) {
            return;
        }
        ItemStack current = itemHandler.getStackInSlot(slot);
        if (current.isEmpty()) {
            itemHandler.setStackInSlot(slot, leftover);
        } else if (ItemHandlerHelper.canItemStacksStack(current, leftover)) {
            ItemStack merged = safeCopyStack(current);
            if (merged != null) {
                merged.grow(leftover.getCount());
                itemHandler.setStackInSlot(slot, merged);
            } else {
                leftover.grow(current.getCount());
                itemHandler.setStackInSlot(slot, leftover);
            }
        } else {
            GTLog.logger.error(
                    "Failed to return container {} to slot {} (currently occupied by {})",
                    leftover, slot, current);
        }
    }

    private static final class TankDelta {

        private final IMultipleTankHandler.ITankEntry entry;
        private final IFluidTank expectedDelegate;
        private final int amount;

        private TankDelta(@NotNull IMultipleTankHandler.ITankEntry entry,
                          @NotNull IFluidTank expectedDelegate, int amount) {
            this.entry = entry;
            this.expectedDelegate = expectedDelegate;
            this.amount = amount;
        }
    }

    private static final class TrackingFluidHandler implements IFluidHandler {

        private final IFluidHandler delegate;
        private FluidStack simulatedFluid;
        private int simulatedAmount;
        private FluidStack filledFluid;
        private int requestedFillAmount;
        private int actualFilled;
        private boolean realFillThrew;
        private IFluidHandler fillRollbackTarget;
        private List<TankDelta> recordedDeltas;
        private boolean multiTankRollbackValid = true;

        private TrackingFluidHandler(@NotNull IFluidHandler delegate) {
            this.delegate = delegate;
        }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return delegate.getTankProperties();
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            if (!doFill) {
                if (GTUtility.isEmpty(resource)) {
                    return 0;
                }
                int simFilled = delegate.fill(resource.copy(), false);
                if (simFilled > 0) {
                    int clampedSim = Math.min(simFilled, resource.amount);
                    this.simulatedFluid = new FluidStack(resource, clampedSim);
                    this.simulatedAmount = clampedSim;
                }
                return simFilled;
            }
            if (GTUtility.isEmpty(resource)) {
                return 0;
            }
            IFluidHandler fillTarget = resolveFillRollbackTarget(delegate);
            this.fillRollbackTarget = fillTarget;
            List<IMultipleTankHandler.ITankEntry> snapshotEntries = null;
            IFluidTank[] beforeDelegates = null;
            FluidStack[] beforeFluids = null;
            if (fillTarget instanceof IMultipleTankHandler multi) {
                if (this.recordedDeltas != null) {
                    this.multiTankRollbackValid = false;
                } else {
                    try {
                        List<IMultipleTankHandler.ITankEntry> tanks = multi.getFluidTanks();
                        if (tanks != null && !tanks.isEmpty()) {
                            List<IMultipleTankHandler.ITankEntry> copiedEntries = new ArrayList<>(tanks);
                            IFluidTank[] delegateSnapshot = new IFluidTank[copiedEntries.size()];
                            FluidStack[] fluidSnapshot = new FluidStack[copiedEntries.size()];
                            Set<IMultipleTankHandler.ITankEntry> seenEntries = Collections
                                    .newSetFromMap(new IdentityHashMap<>());
                            Set<IFluidTank> seenDelegates = Collections.newSetFromMap(new IdentityHashMap<>());
                            for (int i = 0; i < copiedEntries.size(); i++) {
                                IMultipleTankHandler.ITankEntry entry = copiedEntries.get(i);
                                if (entry == null || !seenEntries.add(entry)) {
                                    this.multiTankRollbackValid = false;
                                    fluidSnapshot = null;
                                    break;
                                }
                                IFluidTank delegateTank = entry.getDelegate();
                                if (delegateTank == null || !seenDelegates.add(delegateTank)) {
                                    this.multiTankRollbackValid = false;
                                    fluidSnapshot = null;
                                    break;
                                }
                                delegateSnapshot[i] = delegateTank;
                                FluidStack existing = entry.getFluid();
                                fluidSnapshot[i] = existing == null ? null : existing.copy();
                            }
                            if (fluidSnapshot != null) {
                                snapshotEntries = copiedEntries;
                                beforeDelegates = delegateSnapshot;
                                beforeFluids = fluidSnapshot;
                            }
                        } else {
                            this.multiTankRollbackValid = false;
                        }
                    } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                             IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                        this.multiTankRollbackValid = false;
                    }
                }
            }

            int rawFilled;
            try {
                rawFilled = delegate.fill(resource.copy(), true);
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                this.realFillThrew = true;
                GTLog.logger.error(
                        "Fluid handler {} threw on real fill of {} mB {}",
                        delegate, resource.amount, resource.getFluid().getName(), e);
                return 0;
            }
            if (rawFilled < 0 || rawFilled > resource.amount) {
                GTLog.logger.error(
                        "Fluid handler {} returned out-of-range fill amount {} for {} mB of {}",
                        delegate, rawFilled, resource.amount, resource.getFluid().getName());
            }
            int clamped = Math.max(0, Math.min(rawFilled, resource.amount));
            this.filledFluid = resource.copy();
            this.requestedFillAmount += resource.amount;
            this.actualFilled += clamped;

            if (snapshotEntries != null && beforeDelegates != null && beforeFluids != null &&
                    clamped > 0 && this.multiTankRollbackValid) {
                captureMultiTankDeltas(snapshotEntries, beforeDelegates, beforeFluids, resource, clamped);
            }
            return clamped;
        }

        private void captureMultiTankDeltas(@NotNull List<IMultipleTankHandler.ITankEntry> snapshotEntries,
                                            @NotNull IFluidTank[] beforeDelegates,
                                            @NotNull FluidStack[] beforeFluids,
                                            @NotNull FluidStack filledResource, int clampedFilled) {
            List<TankDelta> deltas = new ArrayList<>();
            int deltaSum = 0;
            try {
                for (int i = 0; i < snapshotEntries.size(); i++) {
                    IMultipleTankHandler.ITankEntry entry = snapshotEntries.get(i);
                    if (entry.getDelegate() != beforeDelegates[i]) {
                        this.multiTankRollbackValid = false;
                        return;
                    }
                    FluidStack before = beforeFluids[i];
                    int beforeAmt = before == null ? 0 : before.amount;
                    FluidStack after = entry.getFluid();
                    int afterAmt = after == null ? 0 : after.amount;
                    if (beforeAmt > 0) {
                        if (after == null || !before.isFluidEqual(after) || afterAmt < beforeAmt) {
                            this.multiTankRollbackValid = false;
                            return;
                        }
                        if (afterAmt > beforeAmt) {
                            if (!filledResource.isFluidEqual(after)) {
                                this.multiTankRollbackValid = false;
                                return;
                            }
                            int diff = afterAmt - beforeAmt;
                            deltas.add(new TankDelta(entry, beforeDelegates[i], diff));
                            deltaSum += diff;
                        }
                    } else if (afterAmt > 0) {
                        if (after == null || !filledResource.isFluidEqual(after)) {
                            this.multiTankRollbackValid = false;
                            return;
                        }
                        deltas.add(new TankDelta(entry, beforeDelegates[i], afterAmt));
                        deltaSum += afterAmt;
                    }
                }
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                this.multiTankRollbackValid = false;
                return;
            }
            if (deltaSum == clampedFilled && !deltas.isEmpty()) {
                this.recordedDeltas = deltas;
            } else {
                this.multiTankRollbackValid = false;
            }
        }

        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return delegate.drain(resource, doDrain);
        }

        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) {
            return delegate.drain(maxDrain, doDrain);
        }
    }

    public static void dropInventoryItems(World world, BlockPos pos, IItemHandlerModifiable inventory) {
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
    }
}
