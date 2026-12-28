package gregtech.api.capability.impl;

import gregtech.api.capability.CircuitCommitResult;
import gregtech.api.capability.CircuitInputSnapshot;
import gregtech.api.capability.CircuitIntent;
import gregtech.api.capability.CircuitOrder;
import gregtech.api.capability.CircuitQuote;
import gregtech.api.capability.DualHandler;
import gregtech.api.capability.ICircuitRecipeInput;
import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.IRecipeMapHolder;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.RecipeMap;
import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.api.util.TaskScheduler;
import gregtech.api.util.world.ChunkUnloadChecks;
import gregtech.common.metatileentities.multi.multiblockpart.MetaTileEntityMultiblockPart;

import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidTank;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Server-thread endpoint for a physical, reversible inventory and its digital selector. */
public final class CircuitRecipeInput {

    private final MetaTileEntity owner;
    private final GhostCircuitItemStackHandler ghost;
    private final IItemHandlerModifiable items;
    private final IMultipleTankHandler fluids;

    public CircuitRecipeInput(MetaTileEntity owner, GhostCircuitItemStackHandler ghost,
                              IItemHandlerModifiable items, IMultipleTankHandler fluids) {
        this.owner = owner;
        this.ghost = ghost;
        this.items = items;
        this.fluids = fluids;
    }

    public boolean isReserved() {
        return ghost.isReserved();
    }

    public CircuitInputSnapshot inspect() {
        CircuitOrder order = ghost.pendingOrder();
        CircuitIntent pending = order != null && order.hasRemaining(items, fluids) ?
                order.getIntent() : CircuitIntent.UNMANAGED;
        return new CircuitInputSnapshot(ghost.getCircuitValue(), pending, occupied(items) || occupied(fluids));
    }

    public CircuitQuote simulate(CircuitOrder order) {
        AbstractRecipeLogic logic = resolveLogic();
        List<ItemStack> stacks = order.copyItems();
        List<FluidStack> liquids = order.copyFluids();
        CircuitQuote quote = validate(logic, order.getIntent(), stacks, liquids);
        if (!quote.isAccepted()) return quote;
        return CircuitTransfer.plan(items, fluids, stacks, liquids) == null ? CircuitQuote.NO_CAPACITY : quote;
    }

    public CircuitCommitResult tryCommit(CircuitOrder order) {
        AbstractRecipeLogic logic = resolveLogic();
        List<ItemStack> stacks = order.copyItems();
        List<FluidStack> liquids = order.copyFluids();
        CircuitIntent intent = order.getIntent();
        if (logic == null || !validate(logic, intent, stacks, liquids).isAccepted()) {
            return CircuitCommitResult.REJECTED;
        }
        CircuitTransfer plan = CircuitTransfer.plan(items, fluids, stacks, liquids);
        if (plan == null) return CircuitCommitResult.REJECTED;

        int previous = ghost.getCircuitValue();
        boolean success = false;
        logic.circuitOrders.committing = true;
        try {
            ghost.beginCommit(intent.getConfiguration());
            if (!plan.apply() || !configured(intent) || resolveLogic() != logic) {
                return CircuitCommitResult.WRITE_FAILED;
            }
            ghost.finishCommit(order);
            logic.circuitOrders.register(this);
            logic.getMetaTileEntity().addNotifiedInput(ghost);
            owner.markDirty();
            success = true;
            return CircuitCommitResult.COMMITTED;
        } finally {
            try {
                if (!success) {
                    try {
                        plan.rollback();
                    } finally {
                        ghost.abortCommit(previous);
                    }
                }
            } finally {
                logic.circuitOrders.committing = false;
            }
        }
    }

    private @Nullable AbstractRecipeLogic resolveLogic() {
        World world = owner.getWorld();
        if (world != null) {
            if (world.isRemote || TaskScheduler.isPreviewWorld(world.getClass())) return null;
            MinecraftServer server = world.getMinecraftServer();
            if (server == null || !server.isCallingFromMinecraftThread() || !owner.isValid()) return null;
            Chunk chunk = ChunkUnloadChecks.getActiveLoadedChunk(world, owner.getPos());
            if (chunk == null || chunk.getTileEntityMap().get(owner.getPos()) != owner.getHolder() ||
                    world.getTileEntity(owner.getPos()) != owner.getHolder()) return null;
        } else if (owner.getHolder() != null) {
            return null;
        }
        if (ghost.getMetaTileEntity() != owner || !(owner instanceof ICircuitRecipeInput source)) return null;
        CircuitRecipeInput live = source.getCircuitInput();
        if (live == null || live.ghost != ghost || live.items != items || live.fluids != fluids) return null;
        if (owner instanceof MetaTileEntityMultiblockPart part) {
            if (part.hasMultipleFormedControllers()) return null;
            MultiblockControllerBase controller = part.peekActiveController();
            if (!(controller instanceof IRecipeMapHolder holder) || !controller.isStructureFormed()) return null;
            return holder.getRecipeMapWorkable();
        }
        return owner.getRecipeLogic();
    }

    private CircuitQuote validate(@Nullable AbstractRecipeLogic logic, CircuitIntent intent,
                                  List<ItemStack> stacks, List<FluidStack> liquids) {
        if (logic == null) return CircuitQuote.UNAVAILABLE;
        if (logic.circuitOrders.committing) return CircuitQuote.BUSY;
        if (intent == CircuitIntent.UNMANAGED || stacks.isEmpty() && liquids.isEmpty()) {
            return CircuitQuote.INVALID_ORDER;
        }
        if (ghost.getCircuitValue() == GhostCircuitItemStackHandler.CUSTOM_ITEM_CONFIG) return CircuitQuote.CUSTOM_SLOT;
        for (ItemStack stack : stacks) {
            if (stack.isEmpty() || IntCircuitIngredient.isIntegratedCircuit(stack)) return CircuitQuote.INVALID_ORDER;
        }
        for (FluidStack fluid : liquids) {
            if (fluid == null || fluid.amount <= 0 || fluid.getFluid() == null) return CircuitQuote.INVALID_ORDER;
        }
        RecipeMap<?> map = logic.getCircuitOrderMap();
        if (map == null || !logic.isRecipeMapValid(map)) return CircuitQuote.UNAVAILABLE;
        if (!logic.acceptsCircuitInput(this)) return CircuitQuote.BUSY;
        Recipe locked = logic.getLockedRecipe();
        if (locked != null) {
            if (!intent.matches(locked) || !map.ownsRecipe(locked)) {
                return CircuitQuote.RECIPE_LOCKED;
            }
            if (intent != CircuitIntent.CLEAR) {
                stacks.add(IntCircuitIngredient.getIntegratedCircuit(intent.getConfiguration()));
            }
            boolean matches = locked.matches(false, stacks, liquids);
            if (intent != CircuitIntent.CLEAR) stacks.remove(stacks.size() - 1);
            if (!matches) return CircuitQuote.RECIPE_LOCKED;
        }
        return CircuitQuote.ACCEPTED;
    }

    boolean configured(CircuitIntent intent) {
        if (ghost.getCircuitValue() != intent.getConfiguration()) return false;
        ItemStack stack = ghost.getStackInSlot(0);
        return intent == CircuitIntent.CLEAR ? stack.isEmpty() :
                IntCircuitIngredient.circuitInput(intent.getConfiguration()).acceptsStack(stack);
    }

    // Observe removal immediately, even if automation refills the same key before the next recipe search.
    void watch(boolean active) {
        if (items instanceof NotifiableItemStackHandler handler) handler.pendingCircuitInput = active ? this : null;
        for (int i = 0; i < fluids.getTanks(); i++) {
            if (unwrap(fluids.getTankAt(i)) instanceof NotifiableFluidTank tank) {
                tank.pendingCircuitInput = active ? this : null;
            }
        }
    }

    boolean releaseIfConsumed() {
        CircuitOrder order = ghost.pendingOrder();
        if (order == null) return true;
        if (order.hasRemaining(items, fluids)) return false;
        ghost.releaseOrder();
        return true;
    }

    CircuitOrder pending() {
        return ghost.pendingOrder();
    }

    boolean sameSlot(CircuitRecipeInput input) {
        return ghost == input.ghost;
    }

    boolean belongsTo(IItemHandler view) {
        return includes(view, ghost);
    }

    boolean canStart(IItemHandler view, IMultipleTankHandler tanks) {
        return covers(view, tanks) && !occupied(view) && !occupied(tanks);
    }

    boolean covers(IItemHandler view, IMultipleTankHandler tanks) {
        if (!belongsTo(view) || items.getSlots() > 0 && !includes(view, items)) return false;
        for (int i = 0; i < fluids.getTanks(); i++) {
            if (!includes(tanks, fluids.getTankAt(i))) return false;
        }
        return true;
    }

    boolean overlaps(IItemHandler view, IMultipleTankHandler tanks) {
        if (belongsTo(view) || items.getSlots() > 0 && includes(view, items)) return true;
        CircuitOrder order = pending();
        for (int i = 0; i < fluids.getTanks(); i++) {
            IMultipleTankHandler.ITankEntry tank = fluids.getTankAt(i);
            if (order.containsFluid(tank.getFluid()) && includes(tanks, tank)) return true;
        }
        return false;
    }

    private boolean occupied(IItemHandler view) {
        if (view == ghost) return false;
        if (view instanceof DualHandler dual) return occupied(dual.getItemDelegate());
        if (view instanceof ItemHandlerList list) {
            for (IItemHandler handler : list.getBackingHandlers()) {
                if (occupied(handler)) return true;
            }
            return false;
        }
        for (int i = 0; i < view.getSlots(); i++) {
            if (!view.getStackInSlot(i).isEmpty()) return true;
        }
        return false;
    }

    private static boolean occupied(IMultipleTankHandler tanks) {
        for (int i = 0; i < tanks.getTanks(); i++) {
            if (tanks.getTankAt(i).getFluidAmount() > 0) return true;
        }
        return false;
    }

    private static boolean includes(IItemHandler view, IItemHandler target) {
        if (view == target) return true;
        if (view instanceof DualHandler dual) return includes(dual.getItemDelegate(), target);
        if (view instanceof ItemHandlerList list) {
            for (IItemHandler child : list.getBackingHandlers()) {
                if (includes(child, target)) return true;
            }
        }
        return false;
    }

    private static boolean includes(IMultipleTankHandler tanks, IFluidTank target) {
        IFluidTank real = unwrap(target);
        for (int i = 0; i < tanks.getTanks(); i++) {
            if (unwrap(tanks.getTankAt(i)) == real) return true;
        }
        return false;
    }

    private static IFluidTank unwrap(IFluidTank tank) {
        while (tank instanceof IMultipleTankHandler.ITankEntry entry && entry.getDelegate() != tank) {
            tank = entry.getDelegate();
        }
        return tank;
    }
}
