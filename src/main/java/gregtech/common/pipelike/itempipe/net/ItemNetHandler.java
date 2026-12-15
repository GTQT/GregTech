package gregtech.common.pipelike.itempipe.net;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverHolder;
import gregtech.api.util.FacingPos;
import gregtech.api.util.GTTransferUtils;
import gregtech.api.util.ItemStackHashStrategy;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.CoverRoboticArm;
import gregtech.common.covers.DistributionMode;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import com.google.common.math.IntMath;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

public class ItemNetHandler implements IItemHandler {

    private ItemPipeNet net;
    private TileEntityItemPipe pipe;
    private final EnumFacing facing;
    private final Object2IntMap<FacingPos> simulatedTransfersGlobalRoundRobin = new Object2IntOpenHashMap<>();
    private int simulatedTransfers = 0;
    private final ItemStackHandler testHandler = new ItemStackHandler(1);

    public ItemNetHandler(ItemPipeNet net, TileEntityItemPipe pipe, EnumFacing facing) {
        this.net = net;
        this.pipe = pipe;
        this.facing = facing;
    }

    public void updateNetwork(ItemPipeNet net) {
        this.net = net;
    }

    public void updatePipe(TileEntityItemPipe pipe) {
        this.pipe = pipe;
    }

    public ItemPipeNet getNet() {
        return net;
    }

    public EnumFacing getFacing() {
        return facing;
    }

    private void copyTransferred() {
        simulatedTransfers = pipe.getTransferredItems();
        simulatedTransfersGlobalRoundRobin.clear();
        simulatedTransfersGlobalRoundRobin.putAll(pipe.getTransferred());
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        return insertItemDetailed(stack, simulate).remainder;
    }

    @NotNull
    public GTTransferUtils.ItemInsertResult insertItemDetailed(@NotNull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }

        if (net == null || pipe == null || pipe.isInvalid() || pipe.isFaceBlocked(facing)) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }

        copyTransferred();
        Cover pipeCover = this.pipe.getCoverableImplementation().getCoverAtSide(facing);
        Cover tileCover = getCoverOnNeighbour(this.pipe, facing);

        boolean pipeConveyor = pipeCover instanceof CoverConveyor, tileConveyor = tileCover instanceof CoverConveyor;
        // abort if there are two conveyors
        if (pipeConveyor && tileConveyor) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }

        if (tileCover != null && !checkImportCover(tileCover, false, stack)) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }

        if (!pipeConveyor && !tileConveyor) {
            return insertFirstDetailed(stack, simulate);
        }

        CoverConveyor conveyor = (CoverConveyor) (pipeConveyor ? pipeCover : tileCover);
        if (conveyor.getConveyorMode() ==
                (pipeConveyor ? CoverConveyor.ConveyorMode.IMPORT : CoverConveyor.ConveyorMode.EXPORT)) {
            boolean roundRobinGlobal = conveyor.getDistributionMode() == DistributionMode.ROUND_ROBIN_GLOBAL;
            if (roundRobinGlobal || conveyor.getDistributionMode() == DistributionMode.ROUND_ROBIN_PRIO) {
                return insertRoundRobinDetailed(stack, simulate, roundRobinGlobal);
            }
        }

        return insertFirstDetailed(stack, simulate);
    }

    public static boolean checkImportCover(Cover cover, boolean onPipe, ItemStack stack) {
        if (cover == null) return true;
        if (cover instanceof CoverItemFilter filter) {
            return (filter.getFilterMode() != ItemFilterMode.FILTER_BOTH &&
                    (filter.getFilterMode() != ItemFilterMode.FILTER_INSERT || !onPipe) &&
                    (filter.getFilterMode() != ItemFilterMode.FILTER_EXTRACT || onPipe)) || filter.testItemStack(stack);
        }
        return true;
    }

    public ItemStack insertFirst(ItemStack stack, boolean simulate) {
        return insertFirstDetailed(stack, simulate).remainder;
    }

    private GTTransferUtils.ItemInsertResult insertFirstDetailed(ItemStack stack, boolean simulate) {
        int totalConfirmed = 0;
        ItemStack current = stack;
        for (ItemRoutePath inv : net.getNetData(pipe.getPipePos(), facing)) {
            GTTransferUtils.ItemInsertResult res = insertDetailed(inv, current, simulate, false);
            totalConfirmed += res.confirmedInserted;
            if (res.contractViolated) {
                return new GTTransferUtils.ItemInsertResult(res.remainder, totalConfirmed, true);
            }
            current = res.remainder;
            if (current.isEmpty()) {
                return new GTTransferUtils.ItemInsertResult(ItemStack.EMPTY, totalConfirmed, false);
            }
        }
        return new GTTransferUtils.ItemInsertResult(current, totalConfirmed, false);
    }

    public ItemStack insertRoundRobin(ItemStack stack, boolean simulate, boolean global) {
        return insertRoundRobinDetailed(stack, simulate, global).remainder;
    }

    private GTTransferUtils.ItemInsertResult insertRoundRobinDetailed(ItemStack stack, boolean simulate,
                                                                      boolean global) {
        List<ItemRoutePath> routePaths = net.getNetData(pipe.getPipePos(), facing);
        if (routePaths.isEmpty()) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }
        if (routePaths.size() == 1) {
            return insertDetailed(routePaths.get(0), stack, simulate, false);
        }
        List<ItemRoutePath> routePathsCopy = new ArrayList<>(routePaths);

        if (global) {
            return insertToHandlersEnhancedDetailed(routePathsCopy, stack, simulate);
        }
        GTTransferUtils.ItemInsertResult first = insertToHandlersDetailed(routePathsCopy, stack, simulate);
        if (first.contractViolated || first.remainder.isEmpty() || routePathsCopy.isEmpty()) {
            return first;
        }
        GTTransferUtils.ItemInsertResult second = insertToHandlersDetailed(routePathsCopy, first.remainder, simulate);
        return new GTTransferUtils.ItemInsertResult(second.remainder,
                first.confirmedInserted + second.confirmedInserted, second.contractViolated);
    }

    /**
     * Inserts items equally to all handlers
     * if it couldn't insert all items, the handler will be removed
     *
     * @param copy     to insert to
     * @param stack    to insert
     * @param simulate simulate
     * @return remainder
     */
    private GTTransferUtils.ItemInsertResult insertToHandlersDetailed(List<ItemRoutePath> copy, ItemStack stack,
                                                                      boolean simulate) {
        Iterator<ItemRoutePath> routePathIterator = copy.listIterator();
        int inserted = 0;
        int count = stack.getCount();
        int c = count / copy.size();
        int m = c == 0 ? count % copy.size() : 0;
        while (routePathIterator.hasNext()) {
            ItemRoutePath routePath = routePathIterator.next();

            int amount = c;
            if (m > 0) {
                amount++;
                m--;
            }
            amount = Math.min(amount, count - inserted);
            if (amount == 0) break;
            int insertedBefore = inserted;
            ItemStack toInsert = ItemHandlerHelper.copyStackWithSize(stack, amount);
            GTTransferUtils.ItemInsertResult res = insertDetailed(routePath, toInsert, simulate, false);
            inserted += res.confirmedInserted;
            if (res.contractViolated) {
                int safeRemCount = (count - insertedBefore - amount) + res.remainder.getCount();
                ItemStack safeRem = safeRemCount > 0 ?
                        ItemHandlerHelper.copyStackWithSize(stack, safeRemCount) : ItemStack.EMPTY;
                return new GTTransferUtils.ItemInsertResult(safeRem, inserted, true);
            }
            int r = res.remainder.getCount();
            if (r == 1 && c == 0 && amount == 1) {
                m++;
            }

            if (r > 0)
                routePathIterator.remove();
        }

        int remCount = count - inserted;
        ItemStack remainder = remCount > 0 ? ItemHandlerHelper.copyStackWithSize(stack, remCount) : ItemStack.EMPTY;
        return new GTTransferUtils.ItemInsertResult(remainder, inserted, false);
    }

    private GTTransferUtils.ItemInsertResult insertToHandlersEnhancedDetailed(List<ItemRoutePath> copy, ItemStack stack,
                                                                              boolean simulate) {
        List<EnhancedRoundRobinData> transferred = new ArrayList<>();
        IntList steps = new IntArrayList();
        int min = Integer.MAX_VALUE;
        ItemStack simStack;

        // find inventories that are not full and get the amount that was inserted in total
        for (ItemRoutePath inv : copy) {
            simStack = stack.copy();
            GTTransferUtils.ItemInsertResult probe = insertDetailed(inv, simStack, true, true);
            if (probe.contractViolated) {
                return new GTTransferUtils.ItemInsertResult(stack, 0, true);
            }
            int ins = probe.confirmedInserted;
            if (ins <= 0)
                continue;
            int didTransfer = didTransferTo(inv, simulate);
            EnhancedRoundRobinData data = new EnhancedRoundRobinData(inv, ins, didTransfer);
            transferred.add(data);

            min = Math.min(min, didTransfer);

            if (!steps.contains(didTransfer)) {
                steps.add(didTransfer);
            }
        }

        if (transferred.isEmpty() || steps.isEmpty())
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);

        if (!simulate && min < Integer.MAX_VALUE) {
            decrementBy(min);
        }

        transferred.sort(Comparator.comparingInt(data -> data.transferred));
        steps.sort(Integer::compare);

        if (transferred.get(0).transferred != steps.get(0)) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }

        int amount = stack.getCount();
        int c = amount / transferred.size();
        int m = amount % transferred.size();
        List<EnhancedRoundRobinData> transferredCopy = new ArrayList<>(transferred);
        int nextStep = steps.removeInt(0);

        // equally distribute items over all inventories
        // it takes into account how much was inserted in total
        // f.e. if inv1 has 2 inserted and inv2 has 6 inserted, it will first try to insert 4 into inv1 so that both
        // have 6 and then it will distribute the rest equally
        outer:
        while (amount > 0 && !transferredCopy.isEmpty()) {
            Iterator<EnhancedRoundRobinData> iterator = transferredCopy.iterator();
            while (iterator.hasNext()) {
                EnhancedRoundRobinData data = iterator.next();
                if (nextStep >= 0 && data.transferred >= nextStep)
                    break;

                int toInsert;
                if (nextStep <= 0) {
                    if (amount <= m) {
                        toInsert = 1;
                    } else {
                        toInsert = Math.min(c, amount);
                    }
                } else {
                    toInsert = Math.min(amount, nextStep - data.transferred);
                }
                int accepted = Math.min(toInsert, data.maxInsertable - data.toTransfer);
                data.toTransfer += accepted;
                data.transferred = IntMath.saturatedAdd(data.transferred, accepted);
                if (data.toTransfer == data.maxInsertable) iterator.remove();

                amount -= accepted;
                if (amount == 0 || transferredCopy.isEmpty()) break outer;
            }

            for (EnhancedRoundRobinData data : transferredCopy) {
                if (data.transferred < nextStep)
                    continue outer;
            }
            if (steps.isEmpty()) {
                if (nextStep >= 0) {
                    c = amount / transferredCopy.size();
                    m = amount % transferredCopy.size();
                    nextStep = -1;
                }
            } else {
                nextStep = steps.removeInt(0);
            }
        }

        int inserted = 0;

        // finally actually insert the item
        for (EnhancedRoundRobinData data : transferred) {
            if (data.toTransfer <= 0) {
                continue;
            }
            int insertedBefore = inserted;
            ItemStack toInsert = ItemHandlerHelper.copyStackWithSize(stack, data.toTransfer);
            GTTransferUtils.ItemInsertResult res = insertDetailed(data.routePath, toInsert, simulate, false);
            inserted += res.confirmedInserted;
            transferTo(data.routePath, simulate, res.confirmedInserted);
            if (res.contractViolated) {
                int safeRemCount = (stack.getCount() - insertedBefore - data.toTransfer) + res.remainder.getCount();
                ItemStack safeRem = safeRemCount > 0 ?
                        ItemHandlerHelper.copyStackWithSize(stack, safeRemCount) : ItemStack.EMPTY;
                return new GTTransferUtils.ItemInsertResult(safeRem, inserted, true);
            }
        }

        int remCount = stack.getCount() - inserted;
        ItemStack remainder = remCount > 0 ? ItemHandlerHelper.copyStackWithSize(stack, remCount) : ItemStack.EMPTY;
        return new GTTransferUtils.ItemInsertResult(remainder, inserted, false);
    }

    public ItemStack insert(ItemRoutePath routePath, ItemStack stack, boolean simulate) {
        return insertDetailed(routePath, stack, simulate, false).remainder;
    }

    public ItemStack insert(ItemRoutePath routePath, ItemStack stack, boolean simulate, boolean ignoreLimit) {
        return insertDetailed(routePath, stack, simulate, ignoreLimit).remainder;
    }

    private GTTransferUtils.ItemInsertResult insertDetailed(ItemRoutePath routePath, ItemStack stack, boolean simulate,
                                                            boolean ignoreLimit) {
        int pipeMax = checkTransferMax(routePath.getProperties().getTransferRate());
        int pipeQuota = checkTransferable(routePath.getProperties().getTransferRate(), stack.getCount(), simulate);
        int allowed = ignoreLimit ? stack.getCount() : pipeQuota;
        if (allowed == 0 || !routePath.matchesFilters(stack)) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }
        if (!routePath.getTargetPipe().isValidTile() ||
                !routePath.getTargetPipe().isNeighborLoaded(routePath.getTargetFacing())) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }
        Cover pipeCover = routePath.getTargetPipe().getCoverableImplementation()
                .getCoverAtSide(routePath.getTargetFacing());
        Cover tileCover = getCoverOnNeighbour(routePath.getTargetPipe(), routePath.getTargetFacing());

        if (pipeCover != null) {
            testHandler.setStackInSlot(0, stack.copy());
            IItemHandler itemHandler = pipeCover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY,
                    testHandler);
            if (itemHandler == null || (itemHandler != testHandler &&
                    (allowed = itemHandler.extractItem(0, allowed, true).getCount()) <= 0)) {
                testHandler.setStackInSlot(0, ItemStack.EMPTY);
                return new GTTransferUtils.ItemInsertResult(stack, 0, false);
            }
            testHandler.setStackInSlot(0, ItemStack.EMPTY);
        }
        IItemHandler neighbourHandler = routePath.getHandler();
        if (neighbourHandler == null) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }
        int quotaAllowed = Math.min(allowed, pipeQuota);
        if (pipeCover instanceof CoverRoboticArm arm &&
                arm.getConveyorMode() == CoverConveyor.ConveyorMode.EXPORT) {
            return insertOverRobotArmDetailed(neighbourHandler, arm, stack, simulate, allowed,
                    quotaAllowed, pipeMax, ignoreLimit);
        }
        if (tileCover instanceof CoverRoboticArm arm &&
                arm.getConveyorMode() == CoverConveyor.ConveyorMode.IMPORT) {
            return insertOverRobotArmDetailed(neighbourHandler, arm, stack, simulate, allowed,
                    quotaAllowed, pipeMax, ignoreLimit);
        }

        return insertDetailed(neighbourHandler, stack, simulate, allowed, ignoreLimit);
    }

    private GTTransferUtils.ItemInsertResult insertDetailed(IItemHandler handler, ItemStack stack, boolean simulate,
                                                            int allowed, boolean ignoreLimit) {
        int toAttempt = Math.min(allowed, stack.getCount());
        if (toAttempt <= 0) {
            return new GTTransferUtils.ItemInsertResult(stack, 0, false);
        }
        if (stack.getCount() == toAttempt) {
            GTTransferUtils.ItemInsertResult res = GTTransferUtils.insertItemDetailed(handler, stack, simulate);
            if (!ignoreLimit) {
                transfer(simulate, res.confirmedInserted);
            }
            return res;
        }
        ItemStack toInsert = ItemHandlerHelper.copyStackWithSize(stack, toAttempt);
        GTTransferUtils.ItemInsertResult res = GTTransferUtils.insertItemDetailed(handler, toInsert, simulate);
        if (!ignoreLimit) {
            transfer(simulate, res.confirmedInserted);
        }
        int remCount = res.remainder.getCount() + (stack.getCount() - toAttempt);
        ItemStack remainder = remCount > 0 ? ItemHandlerHelper.copyStackWithSize(stack, remCount) : ItemStack.EMPTY;
        return new GTTransferUtils.ItemInsertResult(remainder, res.confirmedInserted, res.contractViolated);
    }

    public Cover getCoverOnNeighbour(TileEntityItemPipe itemPipe, EnumFacing facing) {
        if (!itemPipe.isNeighborLoaded(facing)) return null;
        TileEntity tile = itemPipe.getNeighbor(facing);
        if (tile != null) {
            CoverHolder coverHolder = tile.getCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER,
                    facing.getOpposite());
            if (coverHolder == null) return null;
            return coverHolder.getCoverAtSide(facing.getOpposite());
        }
        return null;
    }

    public ItemStack insertOverRobotArm(IItemHandler handler, CoverRoboticArm arm, ItemStack stack, boolean simulate,
                                        int allowed, boolean ignoreLimit) {
        return insertOverRobotArmDetailed(handler, arm, stack, simulate, allowed, allowed, allowed,
                ignoreLimit).remainder;
    }

    private GTTransferUtils.ItemInsertResult insertOverRobotArmDetailed(IItemHandler handler, CoverRoboticArm arm,
                                                                        ItemStack stack, boolean simulate,
                                                                        int allowed, int quotaAllowed, int pipeMax,
                                                                        boolean ignoreLimit) {
        var matched = arm.getItemFilterContainer().match(stack);
        boolean isStackSpecific = false;
        int rate, count;

        if (matched.isMatched()) {
            int index = matched.getFilterIndex();
            rate = arm.getItemFilterContainer().getTransferLimit(index);
            isStackSpecific = true;
        } else {
            rate = arm.getItemFilterContainer().getTransferSize();
        }

        switch (arm.getTransferMode()) {
            case TRANSFER_ANY:
                return insertDetailed(handler, stack, simulate, allowed, ignoreLimit);
            case KEEP_EXACT:
                count = rate - countStack(handler, stack, arm, isStackSpecific);
                if (count <= 0) {
                    return new GTTransferUtils.ItemInsertResult(stack, 0, false);
                }
                count = Math.min(allowed, Math.min(stack.getCount(), count));
                return insertDetailed(handler, stack, simulate, count, ignoreLimit);
            case TRANSFER_EXACT:
                if (rate <= 0 || stack.getCount() < rate || quotaAllowed <= 0) {
                    return new GTTransferUtils.ItemInsertResult(stack, 0, false);
                }
                long pipeTime = pipe != null ? pipe.getWorldTime() : 0L;
                long available = (long) quotaAllowed + effectiveExactBuffer(arm, pipeTime, pipeMax, rate);
                if (available < rate) {
                    if (simulate) {
                        if (!ignoreLimit) {
                            transfer(true, quotaAllowed);
                        }
                    } else {
                        bufferExactQuota(arm, pipeTime, pipeMax, rate, quotaAllowed, ignoreLimit);
                    }
                    return new GTTransferUtils.ItemInsertResult(stack, 0, false);
                }
                GTTransferUtils.ItemInsertResult simProbe = insertDetailed(handler, stack, true, rate, true);
                if (simProbe.contractViolated || simProbe.confirmedInserted != rate) {
                    return new GTTransferUtils.ItemInsertResult(stack, 0, simProbe.contractViolated);
                }
                GTTransferUtils.ItemInsertResult res = insertDetailed(handler, stack, simulate, rate, ignoreLimit);
                if (!simulate && !res.contractViolated && res.confirmedInserted == rate) {
                    arm.clearBuffer();
                    arm.setExactWindowTick(pipeTime + 20L);
                }
                return res;
        }
        return new GTTransferUtils.ItemInsertResult(stack, 0, false);
    }

    private long elapsedExactBuffer(CoverRoboticArm arm, long pipeTime, int pipeMax, int rate) {
        long windowTick = arm.getExactWindowTick();
        if (windowTick < 0L || pipeMax <= 0 || pipeTime <= windowTick) {
            return 0L;
        }
        long lastTransferWindowEnd = pipe != null ? pipe.getLastTransferWindowEnd() : -1L;
        long effectiveStart = Math.max(windowTick, lastTransferWindowEnd);
        if (pipeTime <= effectiveStart) {
            return 0L;
        }
        long elapsedWindows = (pipeTime - effectiveStart) / 20L;
        return elapsedWindows <= 0L ? 0L : Math.min(rate, elapsedWindows * (long) pipeMax);
    }

    private long effectiveExactBuffer(CoverRoboticArm arm, long pipeTime, int pipeMax, int rate) {
        return Math.min(rate, (long) arm.getBuffer() + elapsedExactBuffer(arm, pipeTime, pipeMax, rate));
    }

    private void bufferExactQuota(CoverRoboticArm arm, long pipeTime, int pipeMax, int rate, int quotaAllowed,
                                  boolean ignoreLimit) {
        long elapsed = elapsedExactBuffer(arm, pipeTime, pipeMax, rate);
        int maxGain = Math.max(0, rate - arm.getBuffer());
        int gained = (int) Math.min(maxGain, elapsed + quotaAllowed);
        if (gained > 0) {
            arm.buffer(gained);
        }
        if (!ignoreLimit) {
            transfer(false, quotaAllowed);
        }
        arm.setExactWindowTick(pipeTime + 20L);
    }

    public static int countStack(IItemHandler handler, ItemStack stack, CoverRoboticArm arm, boolean isStackSpecific) {
        if (arm == null) return 0;
        int count = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack slot = handler.getStackInSlot(i);
            if (slot.isEmpty()) continue;
            if (isStackSpecific ? ItemStackHashStrategy.comparingAllButCount().equals(stack, slot) :
                    arm.getItemFilterContainer().test(slot)) {
                count = IntMath.saturatedAdd(count, slot.getCount());
            }
        }
        return count;
    }

    private static int checkTransferMax(float rate) {
        return (int) ((rate * 64) + 0.5);
    }

    private int checkTransferable(float rate, int amount, boolean simulate) {
        int max = checkTransferMax(rate);
        if (simulate)
            return Math.max(0, Math.min(max - simulatedTransfers, amount));
        else
            return Math.max(0, Math.min(max - pipe.getTransferredItems(), amount));
    }

    private void transfer(boolean simulate, int amount) {
        if (simulate)
            simulatedTransfers = IntMath.saturatedAdd(simulatedTransfers, amount);
        else
            pipe.addTransferredItems(amount);
    }

    @Override
    public int getSlots() {
        return 1;
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int i) {
        return ItemStack.EMPTY;
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int i) {
        return 64;
    }

    private void transferTo(ItemRoutePath routePath, boolean simulate, int amount) {
        if (simulate)
            simulatedTransfersGlobalRoundRobin.merge(routePath.toFacingPos(), amount, IntMath::saturatedAdd);
        else
            pipe.getTransferred().merge(routePath.toFacingPos(), amount, IntMath::saturatedAdd);
    }

    private boolean contains(ItemRoutePath routePath, boolean simulate) {
        return simulate ? simulatedTransfersGlobalRoundRobin.containsKey(routePath.toFacingPos()) :
                pipe.getTransferred().containsKey(routePath.toFacingPos());
    }

    private int didTransferTo(ItemRoutePath routePath, boolean simulate) {
        if (simulate)
            return simulatedTransfersGlobalRoundRobin.getInt(routePath.toFacingPos());
        return pipe.getTransferred().getInt(routePath.toFacingPos());
    }

    private void resetTransferred(boolean simulated) {
        if (simulated)
            simulatedTransfersGlobalRoundRobin.clear();
        else
            pipe.resetTransferred();
    }

    private void decrementBy(int amount) {
        for (Object2IntMap.Entry<FacingPos> entry : pipe.getTransferred().object2IntEntrySet()) {
            entry.setValue(Math.max(0, entry.getIntValue() - amount));
        }
    }

    private static class EnhancedRoundRobinData {

        private final ItemRoutePath routePath;
        private final int maxInsertable;
        private int transferred;
        private int toTransfer = 0;

        private EnhancedRoundRobinData(ItemRoutePath routePath, int maxInsertable, int transferred) {
            this.maxInsertable = maxInsertable;
            this.transferred = transferred;
            this.routePath = routePath;
        }
    }
}
