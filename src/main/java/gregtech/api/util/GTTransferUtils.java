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
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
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
            int transferAmount = GTTransferValidation.computeTransferAmount(
                    simulatedDrain.amount, canInsertAmount, fluidLeftToTransfer);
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
            boolean outOfRange = GTTransferValidation.isOutOfRangeFill(rawFilled, fillAmount);
            if (outOfRange) {
                GTLog.logger.error(
                        "Destination fluid handler {} returned out-of-range fill {} for {} mB of {} from {}",
                        destHandler, rawFilled, fillAmount, drained.getFluid().getName(), sourceHandler);
            }
            int effectiveFilled = GTTransferValidation.clampFilledAmount(rawFilled, fillAmount);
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
        boolean outOfRange = GTTransferValidation.isOutOfRangeFill(rawFilled, amount);
        if (outOfRange) {
            GTLog.logger.error(
                    "Destination fluid handler {} returned out-of-range fill {} for exact {} mB of {} from {}",
                    destHandler, rawFilled, amount, drained.getFluid().getName(), sourceHandler);
        }
        int effectiveFilled = GTTransferValidation.clampFilledAmount(rawFilled, amount);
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
        ItemStack copied = safeCopyStack(remainder);
        ItemStack leftover = copied != null ? copied : remainder.copy();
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
            if (GTTransferValidation.isRemainderContractViolated(requested,
                    ItemHandlerHelper.canItemStacksStack(leftover, raw), raw.getCount())) {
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
                boolean canStack = ItemHandlerHelper.canItemStacksStack(stack, next);
                if (GTTransferValidation.isRemainderContractViolated(requested, canStack, next.getCount())) {
                    if (!canStack) {
                        GTLog.logger.error(
                                "Item handler {} returned mismatched remainder {} for {} at slot {}",
                                handler, next, stack, i);
                        return new ItemInsertResult(
                                simulate ? ItemHandlerHelper.copyStackWithSize(stack, requested) : ItemStack.EMPTY,
                                confirmedInserted, true);
                    }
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
            boolean canStack = ItemHandlerHelper.canItemStacksStack(stack, next);
            if (GTTransferValidation.isRemainderContractViolated(requested, canStack, next.getCount())) {
                if (!canStack) {
                    GTLog.logger.error(
                            "Item handler {} returned mismatched remainder {} for {} at slot {}",
                            handler, next, stack, slot);
                    return new ItemInsertResult(
                            simulate ? ItemHandlerHelper.copyStackWithSize(stack, requested) : ItemStack.EMPTY,
                            confirmedInserted, true);
                }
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

    public static void fillInternalTankFromFluidContainer(IFluidHandler fluidHandler,
                                                          IItemHandlerModifiable itemHandler, int inputSlot,
                                                          int outputSlot) {
        if (fluidHandler == null || itemHandler == null) {
            return;
        }
        fillInternalTankFromFluidContainerSlot(fluidHandler, itemHandler, inputSlot, itemHandler, outputSlot);
    }

    public static void fillInternalTankFromFluidContainer(IFluidHandler fluidHandler,
                                                          IItemHandlerModifiable importItems,
                                                          IItemHandlerModifiable exportItems) {
        if (fluidHandler == null || importItems == null || exportItems == null) {
            return;
        }
        int slots = importItems.getSlots();
        for (int i = 0; i < slots; i++) {
            fillInternalTankFromFluidContainerSlot(fluidHandler, importItems, i, exportItems, -1);
        }
    }

    public static void fillContainerFromInternalTank(IFluidHandler fluidHandler,
                                                     IItemHandlerModifiable importItems,
                                                     IItemHandlerModifiable exportItems) {
        if (fluidHandler == null || importItems == null || exportItems == null) {
            return;
        }
        int slots = importItems.getSlots();
        for (int i = 0; i < slots; i++) {
            fillContainerFromInternalTankSlot(fluidHandler, importItems, i, exportItems);
        }
    }

    private static void fillInternalTankFromFluidContainerSlot(@NotNull IFluidHandler fluidHandler,
                                                               @NotNull IItemHandlerModifiable importItems,
                                                               int inputSlot,
                                                               @NotNull IItemHandlerModifiable exportItems,
                                                               int fixedOutputSlot) {
        ItemStack inputContainerStack = importItems.extractItem(inputSlot, 1, true);
        if (inputContainerStack.isEmpty() || !safeHasFluidCapability(inputContainerStack)) {
            return;
        }
        if (inputContainerStack.getCount() != 1) {
            GTLog.logger.error(
                    "Input slot {} simulated extraction returned {} items (expected 1) before filling {}",
                    inputSlot, inputContainerStack.getCount(), fluidHandler);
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
        if (!canAcceptContainerOutput(exportItems, fixedOutputSlot, preSimRemaining)) {
            return;
        }

        boolean multiSlotExport = fixedOutputSlot < 0;
        ItemStack extracted = importItems.extractItem(inputSlot, 1, false);
        if (extracted.isEmpty()) {
            return;
        }
        if (!ItemStack.areItemStacksEqual(inputContainerStack, extracted)) {
            restoreExtractedItem(importItems, inputSlot, extracted, multiSlotExport);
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
            restoreExtractedItem(importItems, inputSlot, extracted, multiSlotExport);
            return;
        }
        if (!canAcceptContainerOutput(exportItems, fixedOutputSlot, postSimRemaining)) {
            restoreExtractedItem(importItems, inputSlot, extracted, multiSlotExport);
            return;
        }
        int simAmount = postSimTracker.simulatedAmount;
        FluidStack simFluid = postSimTracker.simulatedFluid;
        ItemStack verifiedByInt = probeDrainExactByInt(extracted, simFluid, simAmount, exportItems, fixedOutputSlot);
        if (verifiedByInt == null) {
            restoreExtractedItem(importItems, inputSlot, extracted, multiSlotExport);
            return;
        }

        TrackingFluidHandler trackingHandler = new TrackingFluidHandler(fluidHandler);
        FluidActionResult realResult = safeTryEmptyContainer(extracted, trackingHandler, true);
        if (trackingHandler.realFillThrew) {
            if (realResult.isSuccess()) {
                ItemStack fallback = realResult.getResult();
                if (!fallback.isEmpty() && !ItemStack.areItemStacksEqual(extracted, fallback)) {
                    deliverContainerOrRestoreInput(importItems, inputSlot, exportItems, fixedOutputSlot, fallback);
                }
            }
            return;
        }
        if (trackingHandler.actualFilled <= 0 || trackingHandler.filledFluid == null) {
            restoreExtractedItem(importItems, inputSlot, extracted, multiSlotExport);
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
                restoreExtractedItem(importItems, inputSlot, extracted, multiSlotExport);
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
                    deliverContainerOrRestoreInput(importItems, inputSlot, exportItems, fixedOutputSlot, fallback);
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
                    restoreExtractedItem(importItems, inputSlot, extracted, multiSlotExport);
                } else if (!remainingItem.isEmpty() && !ItemStack.areItemStacksEqual(extracted, remainingItem)) {
                    deliverContainerOrRestoreInput(importItems, inputSlot, exportItems, fixedOutputSlot, remainingItem);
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
                restoreExtractedItem(importItems, inputSlot, extracted, multiSlotExport);
            }
            GTLog.logger.error(
                    "Fluid container {} did not change after filling {} mB into {}; rolled back {} mB",
                    extracted, trackingHandler.actualFilled, fluidHandler, rolledBack);
            return;
        }

        if (remainingItem.isEmpty()) {
            return;
        }
        if (!ItemStack.areItemStacksEqual(verifiedByInt, remainingItem) &&
                !canAcceptContainerOutput(exportItems, fixedOutputSlot, remainingItem)) {
            settleRefusedContainerOutput(trackingHandler, importItems, inputSlot, exportItems, fixedOutputSlot,
                    extracted, remainingItem);
            return;
        }

        if (fixedOutputSlot >= 0) {
            ItemStack outputBefore = safeCopyStack(exportItems.getStackInSlot(fixedOutputSlot));
            ItemStack leftover = exportItems.insertItem(fixedOutputSlot, remainingItem, false);
            if (!leftover.isEmpty()) {
                if (outputBefore != null && ItemHandlerList.isSlotModifiable(exportItems, fixedOutputSlot) &&
                        !ItemStack.areItemStacksEqual(outputBefore, exportItems.getStackInSlot(fixedOutputSlot))) {
                    exportItems.setStackInSlot(fixedOutputSlot, outputBefore);
                }
                settleRefusedContainerOutput(trackingHandler, importItems, inputSlot, exportItems, fixedOutputSlot,
                        extracted, remainingItem);
            }
            return;
        }

        ItemInsertResult insertResult = insertItemDetailed(exportItems, remainingItem, false);
        if (insertResult.contractViolated) {
            if (insertResult.confirmedInserted == 0 && !insertResult.remainder.isEmpty()) {
                settleRefusedContainerOutput(trackingHandler, importItems, inputSlot, exportItems, fixedOutputSlot,
                        extracted, remainingItem);
            } else {
                GTLog.logger.error(
                        "Export inventory {} violated contract on emptied container {} after filling {} mB of {} into {}",
                        exportItems, remainingItem, trackingHandler.actualFilled,
                        trackingHandler.filledFluid.getFluid().getName(), fluidHandler);
            }
        } else if (!insertResult.remainder.isEmpty()) {
            if (insertResult.confirmedInserted == 0) {
                settleRefusedContainerOutput(trackingHandler, importItems, inputSlot, exportItems, fixedOutputSlot,
                        extracted, remainingItem);
            } else {
                ItemStack unsettled = trySettleTransformedContainer(importItems, inputSlot, insertResult.remainder);
                if (!unsettled.isEmpty()) {
                    GTLog.logger.error(
                            "Export inventory {} partially refused emptied container {}; unsettled remainder {} after filling {} mB of {} into {}",
                            exportItems, remainingItem, unsettled, trackingHandler.actualFilled,
                            trackingHandler.filledFluid.getFluid().getName(), fluidHandler);
                }
            }
        }
    }

    private static void fillContainerFromInternalTankSlot(@NotNull IFluidHandler fluidHandler,
                                                          @NotNull IItemHandlerModifiable importItems,
                                                          int inputSlot,
                                                          @NotNull IItemHandlerModifiable exportItems) {
        ItemStack inputSnapshot = importItems.extractItem(inputSlot, 1, true);
        if (inputSnapshot.isEmpty() || !safeHasFluidCapability(inputSnapshot)) {
            return;
        }
        if (inputSnapshot.getCount() != 1) {
            GTLog.logger.error(
                    "Input slot {} simulated extraction returned {} items (expected 1) before draining {}",
                    inputSlot, inputSnapshot.getCount(), fluidHandler);
            return;
        }
        FluidStack preDrainable = safeDrainFluid(fluidHandler, Integer.MAX_VALUE, false);
        if (GTUtility.isEmpty(preDrainable)) {
            return;
        }
        ContainerFillPlan prePlan = planContainerFill(inputSnapshot, fluidHandler, preDrainable);
        if (prePlan == null || !canAcceptContainerOutput(exportItems, -1, prePlan.product)) {
            return;
        }
        if (!prePlan.product.isEmpty() &&
                findMergeFirstTargetSlot(exportItems, prePlan.product, true) < 0 &&
                !canImportRecoverAfterExtract(importItems, inputSlot, prePlan.product)) {
            GTLog.logger.error(
                    "Refusing irreversible container fill of {} from {}: export {} has no insert-reversible slot and import {} cannot recover product",
                    prePlan.product, fluidHandler, exportItems, importItems);
            return;
        }

        ItemStack extracted = importItems.extractItem(inputSlot, 1, false);
        if (extracted.isEmpty()) {
            return;
        }
        if (!ItemStack.areItemStacksEqual(inputSnapshot, extracted)) {
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            GTLog.logger.error(
                    "Input slot {} extracted unexpected container {} (expected {}) before draining {}",
                    inputSlot, extracted, inputSnapshot, fluidHandler);
            return;
        }

        FluidStack postDrainable = safeDrainFluid(fluidHandler, Integer.MAX_VALUE, false);
        if (GTUtility.isEmpty(postDrainable)) {
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            return;
        }
        ContainerFillPlan commitPlan = planContainerFill(extracted, fluidHandler, postDrainable);
        if (commitPlan == null || !canAcceptContainerOutput(exportItems, -1, commitPlan.product)) {
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            return;
        }

        if (!commitPlan.product.isEmpty()) {
            int exportSlot = findMergeFirstTargetSlot(exportItems, commitPlan.product, true);
            if (exportSlot >= 0) {
                deliverFirstThenDrain(fluidHandler, importItems, inputSlot, exportItems, exportSlot, extracted,
                        commitPlan);
                return;
            }
            if (!canAcceptContainerOutput(importItems, -1, commitPlan.product)) {
                restoreExtractedItem(importItems, inputSlot, extracted, true);
                GTLog.logger.error(
                        "Refusing irreversible container fill of {} from {}: export {} is not insert-reversible and import {} cannot recover product",
                        commitPlan.product, fluidHandler, exportItems, importItems);
                return;
            }
        }

        FluidStack drainRequest = commitPlan.fluid.copy();
        FluidStack actualDrained = safeDrainFluid(fluidHandler, drainRequest.copy(), true);
        if (GTUtility.isEmpty(actualDrained)) {
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            GTLog.logger.error(
                    "Fluid handler {} drained empty for {} mB {} into container {} after simulation",
                    fluidHandler, drainRequest.amount, drainRequest.getFluid().getName(), extracted);
            return;
        }
        if (!drainRequest.isFluidEqual(actualDrained)) {
            int rolledBack = rollbackFluidToSource(fluidHandler, actualDrained, actualDrained.amount);
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            GTLog.logger.error(
                    "Fluid handler {} drained unexpected fluid {} (expected {}) for container {}; rolled back {} of {} mB",
                    fluidHandler, actualDrained.getFluid().getName(), drainRequest.getFluid().getName(),
                    extracted, rolledBack, actualDrained.amount);
            return;
        }

        ItemStack productToDeliver;
        FluidStack committedFluid;
        if (actualDrained.amount == drainRequest.amount) {
            productToDeliver = commitPlan.product;
            committedFluid = new FluidStack(actualDrained, drainRequest.amount);
        } else if (actualDrained.amount > drainRequest.amount) {
            int excess = actualDrained.amount - drainRequest.amount;
            int rolledBackExcess = rollbackFluidToSource(fluidHandler, actualDrained, excess);
            GTLog.logger.error(
                    "Fluid handler {} over-drained {} mB of {} (requested {} mB) for container {}; rolled back {} of {} mB excess",
                    fluidHandler, actualDrained.amount, actualDrained.getFluid().getName(),
                    drainRequest.amount, extracted, rolledBackExcess, excess);
            productToDeliver = commitPlan.product;
            committedFluid = new FluidStack(actualDrained, drainRequest.amount);
        } else {
            ItemStack partialProduct = fillExactIntoContainerCopy(extracted, actualDrained);
            if (partialProduct == null) {
                int rolledBack = rollbackFluidToSource(fluidHandler, actualDrained, actualDrained.amount);
                restoreExtractedItem(importItems, inputSlot, extracted, true);
                GTLog.logger.error(
                        "Fluid handler {} partially drained {} of {} mB {} which container {} cannot accept; rolled back {} mB",
                        fluidHandler, actualDrained.amount, drainRequest.amount,
                        actualDrained.getFluid().getName(), extracted, rolledBack);
                return;
            }
            if (!canAcceptContainerOutput(exportItems, -1, partialProduct)) {
                settleRefusedFillOutput(fluidHandler, importItems, inputSlot, exportItems, extracted,
                        partialProduct, actualDrained.copy());
                return;
            }
            productToDeliver = partialProduct;
            committedFluid = actualDrained.copy();
        }

        deliverFilledContainerProduct(fluidHandler, importItems, inputSlot, exportItems, extracted,
                productToDeliver, committedFluid);
    }

    private static void deliverFirstThenDrain(@NotNull IFluidHandler fluidHandler,
                                              @NotNull IItemHandlerModifiable importItems,
                                              int inputSlot,
                                              @NotNull IItemHandlerModifiable exportItems,
                                              int exportSlot,
                                              @NotNull ItemStack extracted,
                                              @NotNull ContainerFillPlan commitPlan) {
        ItemStack rawBefore = exportItems.getStackInSlot(exportSlot);
        ItemStack exportSlotBefore = rawBefore.isEmpty() ? ItemStack.EMPTY :
                safeCopyWithCount(rawBefore, rawBefore.getCount());
        int productCount = commitPlan.product.getCount();
        ItemStack insertRemainder = exportItems.insertItem(exportSlot, commitPlan.product, false);
        if (!insertRemainder.isEmpty()) {
            if (exportSlotBefore != null &&
                    !ItemStack.areItemStacksEqual(exportSlotBefore, exportItems.getStackInSlot(exportSlot))) {
                if (ItemHandlerList.isSlotModifiable(exportItems, exportSlot)) {
                    exportItems.setStackInSlot(exportSlot, exportSlotBefore);
                } else if (productCount > 1 && insertRemainder.getCount() < productCount &&
                        ItemHandlerHelper.canItemStacksStack(commitPlan.product, insertRemainder)) {
                    exportItems.extractItem(exportSlot, productCount - insertRemainder.getCount(), false);
                }
            }
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            GTLog.logger.error(
                    "Export inventory {} (slot {}) refused filled container {} before draining {}; restored input",
                    exportItems, exportSlot, commitPlan.product, fluidHandler);
            return;
        }

        FluidStack drainRequest = commitPlan.fluid.copy();
        FluidStack actualDrained = safeDrainFluid(fluidHandler, drainRequest.copy(), true);
        if (GTUtility.isEmpty(actualDrained)) {
            boolean undone = undoExportedProduct(exportItems, exportSlot, productCount, exportSlotBefore);
            if (undone) {
                restoreExtractedItem(importItems, inputSlot, extracted, true);
            }
            GTLog.logger.error(
                    "Fluid handler {} drained empty for {} mB {} after pre-delivery to {} (slot {}); export undone={}",
                    fluidHandler, drainRequest.amount, drainRequest.getFluid().getName(),
                    exportItems, exportSlot, undone);
            return;
        }
        if (!drainRequest.isFluidEqual(actualDrained)) {
            boolean undone = undoExportedProduct(exportItems, exportSlot, productCount, exportSlotBefore);
            int rolledBack = rollbackFluidToSource(fluidHandler, actualDrained, actualDrained.amount);
            if (undone) {
                restoreExtractedItem(importItems, inputSlot, extracted, true);
            }
            GTLog.logger.error(
                    "Fluid handler {} drained unexpected fluid {} (expected {}) after pre-delivery; export undone={}, rolled back {} of {} mB",
                    fluidHandler, actualDrained.getFluid().getName(), drainRequest.getFluid().getName(),
                    undone, rolledBack, actualDrained.amount);
            return;
        }
        if (actualDrained.amount == drainRequest.amount) {
            return;
        }
        if (actualDrained.amount > drainRequest.amount) {
            int excess = actualDrained.amount - drainRequest.amount;
            int rolledBackExcess = rollbackFluidToSource(fluidHandler, actualDrained, excess);
            GTLog.logger.error(
                    "Fluid handler {} over-drained {} mB of {} (requested {} mB); rolled back {} of {} mB excess",
                    fluidHandler, actualDrained.amount, actualDrained.getFluid().getName(),
                    drainRequest.amount, rolledBackExcess, excess);
            return;
        }
        boolean undone = undoExportedProduct(exportItems, exportSlot, productCount, exportSlotBefore);
        if (!undone) {
            GTLog.logger.error(
                    "Fluid handler {} partially drained {} of {} mB {} after pre-delivery to {} (slot {}) and export undo failed",
                    fluidHandler, actualDrained.amount, drainRequest.amount,
                    actualDrained.getFluid().getName(), exportItems, exportSlot);
            return;
        }
        ItemStack partialProduct = fillExactIntoContainerCopy(extracted, actualDrained);
        if (partialProduct == null) {
            int rolledBack = rollbackFluidToSource(fluidHandler, actualDrained, actualDrained.amount);
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            GTLog.logger.error(
                    "Fluid handler {} partially drained {} of {} mB {} which container {} cannot accept; rolled back {} mB",
                    fluidHandler, actualDrained.amount, drainRequest.amount,
                    actualDrained.getFluid().getName(), extracted, rolledBack);
            return;
        }
        if (!canAcceptContainerOutput(exportItems, -1, partialProduct)) {
            settleRefusedFillOutput(fluidHandler, importItems, inputSlot, exportItems, extracted,
                    partialProduct, actualDrained.copy());
            return;
        }
        deliverFilledContainerProduct(fluidHandler, importItems, inputSlot, exportItems, extracted,
                partialProduct, actualDrained.copy());
    }

    private static boolean canImportRecoverAfterExtract(@NotNull IItemHandlerModifiable importItems, int inputSlot,
                                                        @NotNull ItemStack product) {
        if (product.isEmpty()) {
            return true;
        }
        if (canAcceptContainerOutput(importItems, -1, product)) {
            return true;
        }
        if (isSlotBackedByProxy(importItems, inputSlot, 0)) {
            return false;
        }
        ItemStack slotStack = importItems.getStackInSlot(inputSlot);
        if (slotStack.getCount() != 1) {
            return false;
        }
        ItemStack simCopy = safeCopyStack(product);
        return simCopy != null && importItems.isItemValid(inputSlot, simCopy) &&
                importItems.getSlotLimit(inputSlot) >= simCopy.getCount();
    }

    private static boolean isSlotBackedByProxy(@Nullable IItemHandler handler, int slot, int depth) {
        if (handler == null || slot < 0 || slot >= handler.getSlots()) {
            return false;
        }
        if (depth >= 8) {
            return true;
        }
        if (handler instanceof ItemHandlerProxy) {
            return true;
        }
        if (handler instanceof ItemHandlerDelegate delegate) {
            return isSlotBackedByProxy(delegate.delegate, slot, depth + 1);
        }
        if (handler instanceof ItemHandlerList list) {
            for (IItemHandler child : list.getBackingHandlers()) {
                int offset = list.getIndexOffset(child);
                int slots = list.getSlotCount(child);
                if (offset >= 0 && slot >= offset && slot < offset + slots) {
                    return isSlotBackedByProxy(child, slot - offset, depth + 1);
                }
            }
        }
        return false;
    }

    private static int findMergeFirstTargetSlot(@NotNull IItemHandlerModifiable exportItems,
                                                @NotNull ItemStack product,
                                                boolean requireReversible) {
        ItemStack simCopy = safeCopyStack(product);
        if (simCopy == null || simCopy.isEmpty()) {
            return -1;
        }
        int slots = exportItems.getSlots();
        IntList emptySlots = new IntArrayList();
        for (int i = 0; i < slots; i++) {
            if (requireReversible && !ItemHandlerList.isSlotInsertReversible(exportItems, i)) {
                continue;
            }
            ItemStack slotStack = exportItems.getStackInSlot(i);
            if (slotStack.isEmpty()) {
                emptySlots.add(i);
            } else if (ItemHandlerHelper.canItemStacksStack(simCopy, slotStack)) {
                if (exportItems.insertItem(i, simCopy, true).isEmpty()) {
                    return i;
                }
            }
        }
        for (int idx = 0; idx < emptySlots.size(); idx++) {
            int slot = emptySlots.getInt(idx);
            if (exportItems.insertItem(slot, simCopy, true).isEmpty()) {
                return slot;
            }
        }
        return -1;
    }

    private static boolean undoExportedProduct(@NotNull IItemHandlerModifiable exportItems, int exportSlot,
                                               int productCount, @Nullable ItemStack exportSlotBefore) {
        ItemStack pulled = exportItems.extractItem(exportSlot, productCount, false);
        if (!pulled.isEmpty() && pulled.getCount() == productCount) {
            return true;
        }
        if (exportSlotBefore != null && ItemHandlerList.isSlotModifiable(exportItems, exportSlot)) {
            exportItems.setStackInSlot(exportSlot, exportSlotBefore);
            return true;
        }
        return false;
    }

    private static void deliverFilledContainerProduct(@NotNull IFluidHandler fluidHandler,
                                                      @NotNull IItemHandlerModifiable importItems,
                                                      int inputSlot,
                                                      @NotNull IItemHandlerModifiable exportItems,
                                                      @NotNull ItemStack extracted,
                                                      @NotNull ItemStack productToDeliver,
                                                      @NotNull FluidStack committedFluid) {
        if (productToDeliver.isEmpty()) {
            return;
        }
        ItemInsertResult insertResult = insertItemDetailed(exportItems, productToDeliver, false);
        if (insertResult.contractViolated) {
            if (insertResult.confirmedInserted == 0 && !insertResult.remainder.isEmpty()) {
                settleRefusedFillOutput(fluidHandler, importItems, inputSlot, exportItems, extracted,
                        productToDeliver, committedFluid);
            } else {
                GTLog.logger.error(
                        "Export inventory {} violated contract on filled container {} ({} mB of {} from {})",
                        exportItems, productToDeliver, committedFluid.amount,
                        committedFluid.getFluid().getName(), fluidHandler);
            }
        } else if (!insertResult.remainder.isEmpty()) {
            if (insertResult.confirmedInserted == 0) {
                settleRefusedFillOutput(fluidHandler, importItems, inputSlot, exportItems, extracted,
                        productToDeliver, committedFluid);
            } else {
                ItemStack unsettled = trySettleTransformedContainer(importItems, inputSlot, insertResult.remainder);
                if (!unsettled.isEmpty()) {
                    GTLog.logger.error(
                            "Export inventory {} partially refused filled container {}; unsettled remainder {} ({} mB of {} from {})",
                            exportItems, productToDeliver, unsettled, committedFluid.amount,
                            committedFluid.getFluid().getName(), fluidHandler);
                }
            }
        }
    }

    @Nullable
    private static ContainerFillPlan planContainerFill(@NotNull ItemStack containerInput,
                                                       @NotNull IFluidHandler fluidHandler,
                                                       @NotNull FluidStack available) {
        ItemStack copy = safeCopySingle(containerInput);
        if (copy == null) {
            return null;
        }
        IFluidHandlerItem containerHandler = safeGetFluidHandler(copy);
        if (containerHandler == null) {
            return null;
        }
        int simFill = safeFillHandler(containerHandler, available.copy(), false);
        if (simFill <= 0) {
            return null;
        }
        int targetAmount = Math.min(simFill, available.amount);
        FluidStack exactSimDrain = safeDrainFluid(fluidHandler, new FluidStack(available, targetAmount), false);
        if (GTUtility.isEmpty(exactSimDrain) || !available.isFluidEqual(exactSimDrain)) {
            return null;
        }
        if (exactSimDrain.amount < targetAmount) {
            int adjustedSim = safeFillHandler(containerHandler, exactSimDrain.copy(), false);
            if (adjustedSim <= 0) {
                return null;
            }
            targetAmount = Math.min(adjustedSim, exactSimDrain.amount);
        }
        FluidStack planned = new FluidStack(available, targetAmount);
        int filledOnCopy = safeFillHandler(containerHandler, planned.copy(), true);
        if (filledOnCopy <= 0) {
            return null;
        }
        if (filledOnCopy > targetAmount) {
            GTLog.logger.error(
                    "Fluid container {} returned out-of-range fill {} for {} mB of {}",
                    containerInput, filledOnCopy, targetAmount, planned.getFluid().getName());
            return null;
        }
        if (filledOnCopy < targetAmount) {
            FluidStack shrunkDrain = safeDrainFluid(fluidHandler, new FluidStack(planned, filledOnCopy), false);
            if (GTUtility.isEmpty(shrunkDrain) || !planned.isFluidEqual(shrunkDrain) ||
                    shrunkDrain.amount != filledOnCopy) {
                return null;
            }
            planned = new FluidStack(planned, filledOnCopy);
        }
        ItemStack product = safeGetContainer(containerHandler);
        if (product == null) {
            return null;
        }
        return new ContainerFillPlan(planned, product);
    }

    private static boolean canContainerAcceptExact(@NotNull ItemStack untouchedInput, @NotNull FluidStack exactFluid) {
        ItemStack copy = safeCopySingle(untouchedInput);
        if (copy == null) {
            return false;
        }
        IFluidHandlerItem handler = safeGetFluidHandler(copy);
        if (handler == null) {
            return false;
        }
        return safeFillHandler(handler, exactFluid.copy(), false) == exactFluid.amount;
    }

    @Nullable
    private static ItemStack fillExactIntoContainerCopy(@NotNull ItemStack untouchedInput,
                                                        @NotNull FluidStack exactFluid) {
        ItemStack copy = safeCopySingle(untouchedInput);
        if (copy == null) {
            return null;
        }
        IFluidHandlerItem handler = safeGetFluidHandler(copy);
        if (handler == null) {
            return null;
        }
        if (safeFillHandler(handler, exactFluid.copy(), false) != exactFluid.amount) {
            return null;
        }
        if (safeFillHandler(handler, exactFluid.copy(), true) != exactFluid.amount) {
            return null;
        }
        return safeGetContainer(handler);
    }

    private static void settleRefusedFillOutput(@NotNull IFluidHandler fluidHandler,
                                                @NotNull IItemHandlerModifiable importItems,
                                                int inputSlot,
                                                @NotNull IItemHandlerModifiable exportItems,
                                                @NotNull ItemStack extracted,
                                                @NotNull ItemStack productToDeliver,
                                                @NotNull FluidStack committedFluid) {
        if (!productToDeliver.isEmpty()) {
            ItemStack unsettledProduct = trySettleTransformedContainer(importItems, inputSlot, productToDeliver);
            if (unsettledProduct.isEmpty()) {
                GTLog.logger.error(
                        "Export inventory {} refused filled container {} ({} mB of {} from {}); settled {} into import {}",
                        exportItems, productToDeliver, committedFluid.amount,
                        committedFluid.getFluid().getName(), fluidHandler, productToDeliver, importItems);
                return;
            }
        }
        int rolledBack = 0;
        IFluidHandler rollbackTarget = resolveSourceRollbackTarget(fluidHandler);
        if (rollbackTarget != null) {
            int simRollback = safeFillHandler(rollbackTarget, committedFluid.copy(), false);
            if (simRollback >= committedFluid.amount) {
                rolledBack = rollbackFluidToSource(fluidHandler, committedFluid, committedFluid.amount);
            } else if (simRollback > 0) {
                int remaining = committedFluid.amount - simRollback;
                if (canContainerAcceptExact(extracted, new FluidStack(committedFluid, remaining))) {
                    rolledBack = rollbackFluidToSource(fluidHandler, committedFluid, simRollback);
                }
            }
        }
        if (rolledBack == committedFluid.amount) {
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            GTLog.logger.error(
                    "Export inventory {} refused filled container {} ({} mB of {} from {}); rolled back {} mB and restored input",
                    exportItems, productToDeliver, committedFluid.amount,
                    committedFluid.getFluid().getName(), fluidHandler, rolledBack);
            return;
        }
        int unreturnedFluid = committedFluid.amount - rolledBack;
        ItemStack settledContainer = rolledBack == 0 ? productToDeliver :
                fillExactIntoContainerCopy(extracted, new FluidStack(committedFluid, unreturnedFluid));
        if (settledContainer == null && rolledBack > 0) {
            FluidStack redrainReq = new FluidStack(committedFluid, rolledBack);
            FluidStack redrained = safeDrainFluid(fluidHandler, redrainReq.copy(), true);
            if (!GTUtility.isEmpty(redrained)) {
                if (!redrainReq.isFluidEqual(redrained)) {
                    rollbackFluidToSource(fluidHandler, redrained, redrained.amount);
                } else if (redrained.amount >= rolledBack) {
                    if (redrained.amount > rolledBack) {
                        rollbackFluidToSource(fluidHandler, redrained, redrained.amount - rolledBack);
                    }
                    rolledBack = 0;
                    unreturnedFluid = committedFluid.amount;
                    settledContainer = productToDeliver;
                } else {
                    ItemStack combined = fillExactIntoContainerCopy(
                            extracted, new FluidStack(committedFluid, unreturnedFluid + redrained.amount));
                    if (combined != null) {
                        rolledBack -= redrained.amount;
                        unreturnedFluid = committedFluid.amount - rolledBack;
                        settledContainer = combined;
                    } else {
                        rollbackFluidToSource(fluidHandler, redrained, redrained.amount);
                    }
                }
            }
        }
        if (settledContainer == null) {
            restoreExtractedItem(importItems, inputSlot, extracted, true);
            GTLog.logger.error(
                    "Export inventory {} refused filled container {} ({} mB of {} from {}); partial rollback kept {} mB and re-drain failed; unsettled {} mB of {} (restored original container {} to import {} slot {})",
                    exportItems, productToDeliver, committedFluid.amount,
                    committedFluid.getFluid().getName(), fluidHandler, rolledBack,
                    unreturnedFluid, committedFluid.getFluid().getName(), extracted, importItems, inputSlot);
            return;
        }
        ItemStack unsettled = trySettleTransformedContainer(importItems, inputSlot, settledContainer);
        if (!unsettled.isEmpty()) {
            GTLog.logger.error(
                    "Export inventory {} refused filled container {} ({} mB of {} from {}); rolled back {} of {} mB; unsettled container {} could not return to import {} (slot {})",
                    exportItems, productToDeliver, committedFluid.amount,
                    committedFluid.getFluid().getName(), fluidHandler, rolledBack, committedFluid.amount,
                    unsettled, importItems, inputSlot);
        } else {
            GTLog.logger.error(
                    "Export inventory {} refused filled container {} ({} mB of {} from {}); rolled back {} of {} mB and settled {} into import {}",
                    exportItems, productToDeliver, committedFluid.amount,
                    committedFluid.getFluid().getName(), fluidHandler, rolledBack, committedFluid.amount,
                    settledContainer, importItems);
        }
    }

    private static boolean canAcceptContainerOutput(@NotNull IItemHandlerModifiable exportItems, int fixedOutputSlot,
                                                    @NotNull ItemStack stack) {
        if (stack.isEmpty()) {
            return true;
        }
        ItemStack copy = safeCopyStack(stack);
        if (copy == null) {
            return false;
        }
        if (fixedOutputSlot >= 0) {
            return exportItems.insertItem(fixedOutputSlot, copy, true).isEmpty();
        }
        ItemInsertResult simResult = insertItemDetailed(exportItems, copy, true);
        return !simResult.contractViolated && simResult.remainder.isEmpty();
    }

    private static void deliverContainerOrRestoreInput(@NotNull IItemHandlerModifiable importItems,
                                                       int inputSlot,
                                                       @NotNull IItemHandlerModifiable exportItems,
                                                       int fixedOutputSlot,
                                                       @NotNull ItemStack container) {
        if (fixedOutputSlot >= 0) {
            ItemStack unreturned = exportItems.insertItem(fixedOutputSlot, container, false);
            if (!unreturned.isEmpty()) {
                restoreItemToSlot(importItems, inputSlot, unreturned);
            }
            return;
        }
        ItemInsertResult insertResult = insertItemDetailed(exportItems, container, false);
        if (!insertResult.contractViolated && !insertResult.remainder.isEmpty()) {
            ItemStack unsettled = trySettleTransformedContainer(importItems, inputSlot, insertResult.remainder);
            if (!unsettled.isEmpty()) {
                GTLog.logger.error("Failed settling container {} into export {} or import {} (slot {})",
                        unsettled, exportItems, importItems, inputSlot);
            }
        }
    }

    @Nullable
    private static ItemStack probeDrainExactByInt(@NotNull ItemStack extracted, @NotNull FluidStack simFluid,
                                                  int simAmount, @NotNull IItemHandlerModifiable exportItems,
                                                  int fixedOutputSlot) {
        try {
            ItemStack copy = safeCopySingle(extracted);
            if (copy == null) {
                return null;
            }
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
            if (!canAcceptContainerOutput(exportItems, fixedOutputSlot, rem)) {
                return null;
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

    private static boolean safeHasFluidCapability(@NotNull ItemStack stack) {
        try {
            return stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Failed checking fluid capability on {}", stack, e);
            return false;
        }
    }

    @Nullable
    private static ItemStack safeCopySingle(@NotNull ItemStack stack) {
        return safeCopyWithCount(stack, 1);
    }

    @Nullable
    private static IFluidHandlerItem safeGetFluidHandler(@NotNull ItemStack stack) {
        try {
            return FluidUtil.getFluidHandler(stack);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Failed obtaining fluid handler capability for {}", stack, e);
            return null;
        }
    }

    @Nullable
    private static ItemStack safeGetContainer(@NotNull IFluidHandlerItem handler) {
        try {
            return handler.getContainer();
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Failed reading container from fluid handler {}", handler, e);
            return null;
        }
    }

    @Nullable
    private static FluidStack safeDrainFluid(@NotNull IFluidHandler handler, int maxDrain, boolean doDrain) {
        try {
            return handler.drain(maxDrain, doDrain);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Fluid handler {} threw on drain(maxDrain={}, doDrain={})", handler, maxDrain, doDrain, e);
            return null;
        }
    }

    @Nullable
    private static FluidStack safeDrainFluid(@NotNull IFluidHandler handler, @NotNull FluidStack resource,
                                             boolean doDrain) {
        try {
            return handler.drain(resource, doDrain);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Fluid handler {} threw on drain({} mB {}, doDrain={})",
                    handler, resource.amount, resource.getFluid().getName(), doDrain, e);
            return null;
        }
    }

    private static int safeFillHandler(@NotNull IFluidHandler handler, @NotNull FluidStack resource, boolean doFill) {
        try {
            return handler.fill(resource, doFill);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Fluid handler {} threw on fill({} mB {}, doFill={})",
                    handler, resource.amount, resource.getFluid().getName(), doFill, e);
            return 0;
        }
    }

    @Nullable
    private static ItemStack safeCopyStack(@NotNull ItemStack stack) {
        return stack.isEmpty() ? ItemStack.EMPTY : safeCopyWithCount(stack, stack.getCount());
    }

    @Nullable
    private static ItemStack safeCopyWithCount(@NotNull ItemStack stack, int count) {
        if (stack.isEmpty() || count <= 0) {
            return ItemStack.EMPTY;
        }
        try {
            if (stack.hasTagCompound() && stack.getItem() != null && stack.getItem().getRegistryName() != null) {
                NBTTagCompound nbt = stack.writeToNBT(new NBTTagCompound()).copy();
                nbt.setByte("Count", (byte) Math.min(count, 127));
                ItemStack rebuilt = new ItemStack(nbt);
                if (!rebuilt.isEmpty() && rebuilt.getItem() == stack.getItem() &&
                        rebuilt.getMetadata() == stack.getMetadata()) {
                    rebuilt.setCount(count);
                    return rebuilt;
                }
            }
            return count == stack.getCount() ? stack.copy() : ItemHandlerHelper.copyStackWithSize(stack, count);
        } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                 IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
            GTLog.logger.error("Failed copying ItemStack {} (external capability init threw)", stack, e);
            return null;
        }
    }

    private static void settleRefusedContainerOutput(@NotNull TrackingFluidHandler trackingHandler,
                                                     @NotNull IItemHandlerModifiable importItems,
                                                     int inputSlot,
                                                     @NotNull IItemHandlerModifiable exportItems,
                                                     int fixedOutputSlot,
                                                     @NotNull ItemStack extracted, @NotNull ItemStack remainingItem) {
        int rolledBack = rollbackTrackedFill(trackingHandler);
        if (rolledBack == trackingHandler.actualFilled) {
            restoreExtractedItem(importItems, inputSlot, extracted, fixedOutputSlot < 0);
        } else if (fixedOutputSlot >= 0) {
            restoreItemToSlot(importItems, inputSlot, remainingItem);
        } else {
            ItemStack unsettled = trySettleTransformedContainer(importItems, inputSlot, remainingItem);
            if (!unsettled.isEmpty()) {
                GTLog.logger.error(
                        "Export inventory {} refused emptied container {} after filling {} mB of {} into {}; rolled back {} mB; unsettled container {} could not return to import {} (slot {})",
                        exportItems, remainingItem, trackingHandler.actualFilled,
                        trackingHandler.filledFluid.getFluid().getName(), trackingHandler.delegate, rolledBack,
                        unsettled, importItems, inputSlot);
                return;
            }
        }
        GTLog.logger.error(
                "Output target {} (slot {}) refused container {} after filling {} mB of {} into {}; rolled back {} mB",
                exportItems, fixedOutputSlot, remainingItem, trackingHandler.actualFilled,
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
            ItemStack copy = safeCopySingle(inputContainerStack);
            if (copy == null) {
                return null;
            }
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
            if (GTTransferValidation.isOutOfRangeFill(rawFilled, amount)) {
                GTLog.logger.error(
                        "Rollback fill into {} returned out-of-range {} for {} mB of {}",
                        target, rawFilled, amount, fluid.getFluid().getName());
            }
            return GTTransferValidation.clampFilledAmount(rawFilled, amount);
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
        if (!trackingHandler.singleTankRollbackValid || trackingHandler.recordedSingleDelta != amount) {
            return 0;
        }
        return rollbackSingleTankExact(fillTarget, filledFluid, trackingHandler.recordedSingleDelta);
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
            if (GTTransferValidation.isOutOfRangeFill(rawFilled, amount)) {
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

    private static void restoreExtractedItem(@NotNull IItemHandlerModifiable importItems, int slot,
                                             @NotNull ItemStack stack, boolean allowMultiSlotFallback) {
        if (stack.isEmpty()) {
            return;
        }
        ItemStack leftover = importItems.insertItem(slot, stack, false);
        if (leftover.isEmpty()) {
            return;
        }
        boolean slotHasProxy = isSlotBackedByProxy(importItems, slot, 0);
        if (slotHasProxy || importItems instanceof ItemHandlerDelegate) {
            try {
                leftover = tryReturnItemsToSource(importItems, slot, leftover, 0, allowMultiSlotFallback, false);
                if (leftover.isEmpty()) {
                    return;
                }
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                GTLog.logger.error("Proxy-aware return of {} to {} (slot {}) threw exception",
                        leftover, importItems, slot, e);
            }
        }
        if (!slotHasProxy && ItemHandlerList.isSlotModifiable(importItems, slot) &&
                importItems.isItemValid(slot, leftover)) {
            ItemStack current = importItems.getStackInSlot(slot);
            if (current.isEmpty()) {
                importItems.setStackInSlot(slot, leftover);
                return;
            }
            if (ItemHandlerHelper.canItemStacksStack(current, leftover)) {
                int maxCount = Math.min(importItems.getSlotLimit(slot), current.getMaxStackSize());
                if (current.getCount() + leftover.getCount() <= maxCount) {
                    ItemStack merged = safeCopyStack(current);
                    if (merged != null) {
                        merged.grow(leftover.getCount());
                        importItems.setStackInSlot(slot, merged);
                    } else {
                        leftover.grow(current.getCount());
                        importItems.setStackInSlot(slot, leftover);
                    }
                    return;
                }
            }
        }
        if (allowMultiSlotFallback && !slotHasProxy) {
            ItemInsertResult fallback = insertItemDetailed(importItems, leftover, false);
            leftover = fallback.contractViolated ? leftover : fallback.remainder;
            if (leftover.isEmpty()) {
                return;
            }
        }
        GTLog.logger.error(
                "Failed to return container {} to slot {} (currently occupied by {})",
                leftover, slot, importItems.getStackInSlot(slot));
    }

    @NotNull
    private static ItemStack trySettleTransformedContainer(@NotNull IItemHandlerModifiable importItems,
                                                           int preferredSlot, @NotNull ItemStack container) {
        if (container.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack leftover = importItems.insertItem(preferredSlot, container, false);
        if (leftover.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (GTTransferValidation.isRemainderContractViolated(container.getCount(),
                ItemHandlerHelper.canItemStacksStack(container, leftover), leftover.getCount())) {
            return container;
        }
        ItemInsertResult fallback = insertItemDetailed(importItems, leftover, false);
        return fallback.contractViolated ? leftover : fallback.remainder;
    }

    private static void restoreItemToSlot(@NotNull IItemHandlerModifiable itemHandler, int slot,
                                          @NotNull ItemStack stack) {
        restoreExtractedItem(itemHandler, slot, stack, false);
    }

    private static final class ContainerFillPlan {

        private final FluidStack fluid;
        private final ItemStack product;

        private ContainerFillPlan(@NotNull FluidStack fluid, @NotNull ItemStack product) {
            this.fluid = fluid;
            this.product = product;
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
        private int recordedSingleDelta;
        private boolean singleTankRollbackValid = true;
        private int singleTankFillCalls;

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
            FluidStack beforeSingleFluid = null;
            boolean beforeSingleSnapshotted = false;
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
            } else if (fillTarget != null) {
                if (this.singleTankFillCalls > 0) {
                    this.singleTankRollbackValid = false;
                } else {
                    FluidStack[] captured = snapshotSingleTankFluid(fillTarget);
                    if (captured != null) {
                        beforeSingleFluid = captured[0];
                        beforeSingleSnapshotted = true;
                    } else {
                        this.singleTankRollbackValid = false;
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
            if (GTTransferValidation.isOutOfRangeFill(rawFilled, resource.amount)) {
                GTLog.logger.error(
                        "Fluid handler {} returned out-of-range fill amount {} for {} mB of {}",
                        delegate, rawFilled, resource.amount, resource.getFluid().getName());
            }
            int clamped = GTTransferValidation.clampFilledAmount(rawFilled, resource.amount);
            this.filledFluid = resource.copy();
            this.requestedFillAmount += resource.amount;
            this.actualFilled += clamped;

            if (snapshotEntries != null && beforeDelegates != null && beforeFluids != null &&
                    clamped > 0 && this.multiTankRollbackValid) {
                captureMultiTankDeltas(snapshotEntries, beforeDelegates, beforeFluids, resource, clamped);
            } else if (fillTarget != null && !(fillTarget instanceof IMultipleTankHandler)) {
                this.singleTankFillCalls++;
                if (beforeSingleSnapshotted && clamped > 0 && this.singleTankRollbackValid) {
                    captureSingleTankDelta(fillTarget, beforeSingleFluid, resource, clamped);
                }
            }
            return clamped;
        }

        @Nullable
        private FluidStack[] snapshotSingleTankFluid(@NotNull IFluidHandler fillTarget) {
            if (fillTarget instanceof IFluidTank tank) {
                try {
                    FluidStack existing = tank.getFluid();
                    return new FluidStack[] { existing == null ? null : existing.copy() };
                } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                         IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                    return null;
                }
            }
            IFluidTankProperties[] props = safeGetTankProperties(fillTarget, "TrackingFluidHandler");
            if (props == null || props.length != 1 || props[0] == null) {
                return null;
            }
            try {
                FluidStack existing = props[0].getContents();
                return new FluidStack[] { existing == null ? null : existing.copy() };
            } catch (UnsupportedOperationException | IllegalStateException | IllegalArgumentException |
                     IndexOutOfBoundsException | ArithmeticException | NullPointerException e) {
                return null;
            }
        }

        private void captureSingleTankDelta(@NotNull IFluidHandler fillTarget, @Nullable FluidStack before,
                                            @NotNull FluidStack filledResource, int clampedFilled) {
            FluidStack[] afterCaptured = snapshotSingleTankFluid(fillTarget);
            if (afterCaptured == null) {
                this.singleTankRollbackValid = false;
                this.recordedSingleDelta = 0;
                return;
            }
            FluidStack after = afterCaptured[0];
            int beforeAmt = before == null ? 0 : before.amount;
            int afterAmt = after == null ? 0 : after.amount;
            boolean beforeMatchesAfter = before != null && after != null && before.isFluidEqual(after);
            boolean filledMatchesAfter = after != null && filledResource.isFluidEqual(after);
            if (GTTransferValidation.validateSingleTankDelta(
                    beforeAmt, afterAmt, beforeMatchesAfter, filledMatchesAfter, clampedFilled)) {
                this.recordedSingleDelta = clampedFilled;
            } else {
                this.singleTankRollbackValid = false;
                this.recordedSingleDelta = 0;
            }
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
