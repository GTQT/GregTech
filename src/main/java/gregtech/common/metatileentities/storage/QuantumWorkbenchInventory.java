package gregtech.common.metatileentities.storage;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.items.itemhandlers.GTItemStackHandler;
import gregtech.api.transfer.item.OverlayItemHandlerStorage;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.transfer.transaction.TransactionContext;
import gregtech.api.util.GTUtility;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.metatileentities.storage.MetaTileEntityCreativeChest.CreativeItemStackHandler;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** One slot range per physical chest. Only the capabilities actually reached by the scan can serve requests. */
public final class QuantumWorkbenchInventory implements IItemHandlerModifiable, ISlotModifiableHandler,
                                                      TransactionalItemStorage.Provider {

    static final class Member {

        private final Object identity;
        private final int offset;
        private final int slots;
        private final WeakReference<MetaTileEntityQuantumChest> owner;
        private final boolean creative;

        Member(IItemHandler handler, int offset) {
            Chest chest = handler instanceof Chest c ? c : null;
            this.creative = handler instanceof CreativeItemStackHandler;
            this.identity = chest != null ? chest.identity :
                    creative ? ((CreativeItemStackHandler) handler).inventoryIdentity : new Object();
            this.offset = offset;
            this.slots = handler.getSlots();
            this.owner = chest == null ? null : chest.owner;
        }
    }

    static final class Chest extends ItemHandlerList {

        private final Object identity = new Object();
        private final WeakReference<MetaTileEntityQuantumChest> owner;

        Chest(MetaTileEntityQuantumChest owner, IItemHandler export, IItemHandler virtual) {
            super(export, virtual);
            this.owner = new WeakReference<>(owner);
        }
    }

    static final class Output extends ItemHandlerProxy {

        final Member member;

        Output(MetaTileEntityQuantumChest owner, Chest inventory) {
            super(new GTItemStackHandler(owner, 0), inventory);
            member = new Member(inventory, 0);
        }
    }

    static final class Network extends ItemHandlerList {

        final Object layout = new Object();
        final List<Member> members;

        Network(List<IItemHandler> handlers) {
            super(handlers);
            members = new ArrayList<>(handlers.size());
            int offset = 0;
            for (IItemHandler handler : handlers) {
                members.add(new Member(handler, offset));
                offset += handler.getSlots();
            }
        }
    }

    private static final class Route {

        final IItemHandler access;
        final int offset;
        final GuardedItemHandler guard;
        final Object layout;

        Route(IItemHandler access, int offset, GuardedItemHandler guard, Object layout) {
            this.access = access;
            this.offset = offset;
            this.guard = guard;
            this.layout = layout;
        }

        boolean live() {
            return guard == null || guard.activeLayout() == layout;
        }
    }

    private static final class NetworkScan extends ItemHandlerList {

        final List<Route> entrances;

        NetworkScan(List<IItemHandler> handlers, List<Route> entrances) {
            super(handlers);
            this.entrances = entrances;
        }
    }

    private static final class ManualPipeView extends ItemHandlerDelegate
            implements TransactionalItemStorage.Provider {

        private ManualPipeView(IItemHandler access) {
            super(access);
        }

        @Override
        public @NotNull TransactionalItemStorage transactionalStorage() {
            return new OverlayItemHandlerStorage(this) {

                @Override
                public @NotNull ItemStack insert(int slot, @NotNull ItemStack stack,
                                                 @NotNull TransactionContext tx) {
                    Transaction.validateActive(tx);
                    return stack;
                }
            };
        }
    }

    public static boolean needsRescan(ItemHandlerList inventory) {
        if (!(inventory instanceof NetworkScan scan)) return false;
        for (int i = 0; i < scan.entrances.size(); i++) {
            Route entrance = scan.entrances.get(i);
            Object current = entrance.guard.activeLayout();
            // During a power outage or a suspended rebuild, keep the guard but deny access.
            if (current != null && current != entrance.layout) return true;
        }
        return false;
    }

    private final Member member;
    private final List<Route> routes = new ArrayList<>(2);
    private IItemHandlerModifiable direct;

    private QuantumWorkbenchInventory(Member member) {
        this.member = member;
    }

    public static ItemHandlerList combine(List<IItemHandler> scanned) {
        List<IItemHandler> result = new ArrayList<>(scanned.size());
        List<Route> entrances = new ArrayList<>();
        Map<Object, QuantumWorkbenchInventory> seen = new IdentityHashMap<>();
        for (IItemHandler access : scanned) {
            IItemHandler endpoint = ItemHandlerDelegate.unwrapTransparent(access);
            if (endpoint == null || CoverItemVoiding.isVoidingHandler(endpoint)) continue;
            if (endpoint instanceof ItemNetHandler) {
                result.add(new ManualPipeView(access));
                continue;
            }
            IItemHandler safeLd = MetaTileEntityLDItemEndpoint.wrapForWorkbench(access, endpoint);
            if (safeLd != null) {
                result.add(safeLd);
                continue;
            }
            if (endpoint instanceof GuardedItemHandler guard &&
                    guard.visitMembers((layout, member) -> {
                        Route route = add(result, seen, access, member, guard, layout);
                        if (member.offset == 0) entrances.add(route);
                    })) {
                continue;
            }
            if (endpoint instanceof Chest || endpoint instanceof CreativeItemStackHandler) {
                add(result, seen, access, new Member(endpoint, 0), null, null);
            } else if (endpoint instanceof Output output) {
                add(result, seen, access, output.member, null, null);
            } else {
                result.add(access);
            }
        }
        return entrances.isEmpty() ? new ItemHandlerList(result) : new NetworkScan(result, entrances);
    }

    private static Route add(List<IItemHandler> result, Map<Object, QuantumWorkbenchInventory> seen,
                             IItemHandler access, Member member, GuardedItemHandler guard, Object layout) {
        QuantumWorkbenchInventory view = seen.get(member.identity);
        if (view == null) {
            view = new QuantumWorkbenchInventory(member);
            seen.put(member.identity, view);
            result.add(view);
        }
        var route = new Route(access, member.offset, guard, layout);
        view.routes.add(route);
        // A creative chest's setter configures the template. Taking an item must only extract a copy.
        if (access instanceof Chest chest) view.direct = chest;
        return route;
    }

    @Override public int getSlots() { return member.slots; }

    @Override
    public @NotNull ItemStack getStackInSlot(int slot) {
        if (slot < 0 || slot >= member.slots) return ItemStack.EMPTY;
        for (Route route : routes) {
            if (route.live()) return route.access.getStackInSlot(route.offset + slot);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        if (slot < 0 || slot >= member.slots) return 0;
        for (Route route : routes) {
            if (route.live()) return route.access.getSlotLimit(route.offset + slot);
        }
        return 0;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        if (slot == 0 && member.owner != null) {
            MetaTileEntityQuantumChest chest = member.owner.get();
            if (chest == null || !chest.acceptsExport(stack)) return false;
        }
        return hasInsertRoute(slot, stack);
    }

    private boolean hasInsertRoute(int slot, ItemStack stack) {
        if (member.creative || slot < 0 || slot >= member.slots) return false;
        for (Route route : routes) {
            if (route.live() && route.access.isItemValid(route.offset + slot, stack)) return true;
        }
        return false;
    }

    @Override
    public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (slot < 0 || slot >= member.slots) return stack;
        for (Route route : routes) {
            if (!route.live()) continue;
            ItemStack remainder = route.access.insertItem(route.offset + slot, stack, simulate);
            if (remainder.getCount() < stack.getCount()) return remainder;
        }
        return stack;
    }

    @Override
    public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= member.slots || amount <= 0) return ItemStack.EMPTY;
        for (Route route : routes) {
            if (!route.live()) continue;
            ItemStack extracted = route.access.extractItem(route.offset + slot, amount, simulate);
            if (!extracted.isEmpty()) return extracted;
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean isSlotModifiable(int slot) { return ItemHandlerList.isSlotModifiable(direct, slot); }

    @Override
    public boolean hasReadOnlyItemValidity(int slot) {
        return slot == 0 && direct != null && isSlotModifiable(slot);
    }

    @Override
    public int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
        return ItemHandlerList.checkEmptiedSlotValidity(direct, slot, stack);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        if (!isSlotModifiable(slot)) return;
        // A legacy mixed chest must still allow the old export stack to be taken out.
        if (!stack.isEmpty() && !isItemValid(slot, stack)) {
            ItemStack old = direct.getStackInSlot(slot);
            if (stack.getCount() >= old.getCount() || !MetaTileEntityQuantumChest.areItemStackIdentical(old, stack)) return;
        }
        direct.setStackInSlot(slot, stack);
    }

    @Override
    public boolean isSlotInsertReversible(int slot) {
        if (slot < 0 || slot >= member.slots) return false;
        for (Route route : routes) {
            if (route.live() && ItemHandlerList.isSlotInsertReversible(route.access, route.offset + slot)) return true;
        }
        return false;
    }

    @Override
    public boolean hasReturnStorage(int slot) {
        if (member.creative || slot < 0 || slot >= member.slots) return false;
        if (member.owner == null) return isSlotInsertReversible(slot);
        // A filtered route may allow a final return even when it forbids undoing the insert.
        for (Route route : routes) {
            if (route.live() && ItemHandlerList.hasReturnStorage(route.access, route.offset + slot)) return true;
        }
        return false;
    }

    @Override
    public @NotNull TransactionalItemStorage transactionalStorage() {
        if (member.creative) {
            // The UI displays the template. A craft may draw the quantity offered by one live route.
            IItemHandler supply = new ItemHandlerDelegate(this) {
                @Override
                public @NotNull ItemStack getStackInSlot(int slot) {
                    return extractItem(slot, Integer.MAX_VALUE, true);
                }
            };
            return new OverlayItemHandlerStorage(supply) {
                @Override protected void rollbackFinalCommit() {}
            };
        }
        if (member.owner == null) return new OverlayItemHandlerStorage(this);
        IItemHandler backing = new ItemHandlerDelegate(this) {
            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return hasInsertRoute(slot, stack);
            }

            @Override
            public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                if (simulate && getStackInSlot(slot).isEmpty()) {
                    ItemStack other = getStackInSlot(1 - slot);
                    if (!other.isEmpty() && !MetaTileEntityQuantumChest.areItemStackIdentical(other, stack)) {
                        if (!hasInsertRoute(slot, stack)) return stack;
                        int limit = getSlotLimit(slot);
                        if (slot == 0) limit = Math.min(limit, stack.getMaxStackSize());
                        return stack.getCount() <= limit ? ItemStack.EMPTY : GTUtility.copy(stack.getCount() - limit, stack);
                    }
                }
                return super.insertItem(slot, stack, simulate);
            }
        };
        return new OverlayItemHandlerStorage(backing) {

            private MetaTileEntityQuantumChest.PendingChange change;

            @Override
            public @NotNull ItemStack insert(int slot, @NotNull ItemStack stack, @NotNull TransactionContext tx) {
                if (slot == 0 || slot == 1) {
                    MetaTileEntityQuantumChest chest = member.owner.get();
                    if (chest == null || !chest.matchesLock(stack)) return stack.copy();
                    ItemStack other = getStackInSlot(1 - slot);
                    if (!other.isEmpty() && !MetaTileEntityQuantumChest.areItemStackIdentical(other, stack)) {
                        return stack.copy();
                    }
                }
                return super.insert(slot, stack, tx);
            }

            @Override
            protected boolean validateReturnedStock(int slot, @NotNull ItemStack original, int amount) {
                // Separate routes may supply each permission. A full slot cannot simulate the return.
                int probe = Math.min(amount, original.getMaxStackSize());
                ItemStack available = getBacking().extractItem(slot, probe, true);
                MetaTileEntityQuantumChest chest = member.owner.get();
                return chest != null && chest.matchesLock(original) &&
                        available.getCount() >= probe && getBacking().getStackInSlot(slot).getCount() >= amount &&
                        MetaTileEntityQuantumChest.areItemStackIdentical(original, available) &&
                        hasInsertRoute(slot, available);
            }

            @Override
            protected boolean isReversibleInsertSlot(int slot, @NotNull ItemStack template, int plannedCount) {
                // PendingChange snapshots both slots and disables voiding during replay.
                MetaTileEntityQuantumChest chest = member.owner.get();
                return chest != null && chest.isQuantumOnline();
            }

            @Override
            protected boolean tryFinalExtractCommit() {
                MetaTileEntityQuantumChest chest = member.owner.get();
                if (chest == null || getBacking().getSlotLimit(0) == 0) return false;
                change = chest.beginChange();
                if (change == null) return false;
                change.applying = true;
                try {
                    if (super.tryFinalExtractCommit()) return true;
                    // Release this reservation before earlier participants roll back.
                    rollbackFinalCommit();
                    return false;
                } finally {
                    if (change != null) change.applying = false;
                }
            }

            @Override
            protected boolean tryFinalCommit() {
                change.applying = true;
                try {
                    return super.tryFinalCommit();
                } finally {
                    if (change != null) change.applying = false;
                }
            }

            @Override
            protected void rollbackFinalCommit() {
                if (change != null) {
                    change.finish(false);
                    change = null;
                }
            }

            @Override
            protected void onOuterClose(TransactionContext.Result result) {
                super.onOuterClose(result);
                if (change != null) {
                    change.finish(result.wasCommitted());
                    change = null;
                }
            }
        };
    }
}
