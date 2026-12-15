package gregtech.common.pipelike.itempipe.longdistance;

import gregtech.api.GTValues;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.interfaces.IGregTechTileEntity;
import gregtech.api.transfer.item.OverlayItemHandlerStorage;
import gregtech.api.transfer.item.TransactionalItemStorage;
import gregtech.api.transfer.transaction.TransactionContext;
import gregtech.api.util.GTUtility;
import gregtech.client.renderer.texture.Textures;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.metatileentities.storage.MetaTileEntityLongDistanceEndpoint;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import codechicken.lib.render.CCRenderState;
import codechicken.lib.render.pipeline.ColourMultiplier;
import codechicken.lib.render.pipeline.IVertexOperation;
import codechicken.lib.vec.Matrix4;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public class MetaTileEntityLDItemEndpoint extends MetaTileEntityLongDistanceEndpoint {

    private static final int MAX_RETAINED_DEPTH = 16;

    private final LinkedItemHandler[] linkedHandlers = new LinkedItemHandler[EnumFacing.VALUES.length];

    private static final ItemStackHandler DEFAULT_INVENTORY = new ItemStackHandler(1) {

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return stack;
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }
    };

    public MetaTileEntityLDItemEndpoint(ResourceLocation metaTileEntityId) {
        super(metaTileEntityId, LDItemPipeType.INSTANCE);
    }

    @Override
    public MetaTileEntity createMetaTileEntity(IGregTechTileEntity tileEntity) {
        return new MetaTileEntityLDItemEndpoint(this.metaTileEntityId);
    }

    @Override
    public <T> T getCapability(Capability<T> capability, EnumFacing side) {
        if (capability != null && capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            IItemHandler handler = isEndpointOnline() && side != null && side == getFrontFacing() && isInput()
                    ? getLinkedHandler(side)
                    : DEFAULT_INVENTORY;
            return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(handler);
        }
        return super.getCapability(capability, side);
    }

    private LinkedItemHandler getLinkedHandler(EnumFacing side) {
        int index = side.getIndex();
        LinkedItemHandler handler = this.linkedHandlers[index];
        if (handler == null) {
            handler = new LinkedItemHandler(side);
            this.linkedHandlers[index] = handler;
        }
        return handler;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void renderMetaTileEntity(CCRenderState renderState, Matrix4 translation, IVertexOperation[] pipeline) {
        IVertexOperation[] colouredPipeline = ArrayUtils.add(pipeline,
                new ColourMultiplier(GTUtility.convertRGBtoOpaqueRGBA_CL(getPaintingColorForRendering())));
        Textures.VOLTAGE_CASINGS[GTValues.LV].render(renderState, translation, colouredPipeline);
        Textures.LD_ITEM_PIPE.renderOrientedState(renderState, translation, pipeline, frontFacing, false, false);
        Textures.PIPE_IN_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.ITEM_HATCH_INPUT_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.PIPE_OUT_OVERLAY.renderSided(getFrontFacing().getOpposite(), renderState, translation, pipeline);
        Textures.PIPE_ITEM_OVERLAY.renderSided(getFrontFacing(), renderState, translation, pipeline);
        Textures.ITEM_HATCH_OUTPUT_OVERLAY.renderSided(getFrontFacing().getOpposite(), renderState, translation,
                pipeline);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public Pair<TextureAtlasSprite, Integer> getParticleTexture() {
        return Pair.of(Textures.VOLTAGE_CASINGS[GTValues.LV].getParticleSprite(), 0xFFFFFF);
    }

    public static @Nullable IItemHandler wrapForWorkbench(@NotNull IItemHandler access, @NotNull IItemHandler leaf) {
        if (leaf instanceof LinkedItemHandler linked) {
            return new WorkbenchSafeLDView(access, linked);
        }
        return null;
    }

    private static IItemHandler readOnlyRejectInserts(@NotNull IItemHandler access) {
        return new IItemHandler() {

            @Override
            public int getSlots() {
                return access.getSlots();
            }

            @NotNull
            @Override
            public ItemStack getStackInSlot(int slot) {
                return access.getStackInSlot(slot);
            }

            @NotNull
            @Override
            public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return stack;
            }

            @NotNull
            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return access.getSlotLimit(slot);
            }

            @Override
            public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                return false;
            }
        };
    }

    private static final class CommitContext {

        boolean requireReversible;
        private @Nullable Int2ObjectOpenHashMap<IItemHandler> rollbackTargets;

        void recordRollbackTarget(int slot, @NotNull IItemHandler target) {
            if (rollbackTargets == null) {
                rollbackTargets = new Int2ObjectOpenHashMap<>(4);
            }
            if (rollbackTargets.get(slot) == null) {
                rollbackTargets.put(slot, target);
            }
        }

        @Nullable
        IItemHandler getRollbackTarget(int slot) {
            return rollbackTargets == null ? null : rollbackTargets.get(slot);
        }

        void clear() {
            requireReversible = false;
            if (rollbackTargets != null) {
                rollbackTargets.clear();
            }
        }
    }

    private static final class WorkbenchSafeLDView extends ItemHandlerDelegate
            implements TransactionalItemStorage.Provider {

        private final LinkedItemHandler linked;
        private final @Nullable IItemHandler failClosedFallback;

        private WorkbenchSafeLDView(@NotNull IItemHandler access, @NotNull LinkedItemHandler linked) {
            super(access);
            this.linked = linked;
            boolean rebindable = ItemHandlerDelegate.rebindTransparent(
                    access, linked.asRetainedStorageView(0, null)) != null;
            this.failClosedFallback = rebindable ? null : readOnlyRejectInserts(access);
        }

        @NotNull
        @Override
        public TransactionalItemStorage transactionalStorage() {
            if (failClosedFallback != null) {
                return new OverlayItemHandlerStorage(failClosedFallback);
            }
            CommitContext commitContext = new CommitContext();
            IItemHandler rebound = ItemHandlerDelegate.rebindTransparent(
                    delegate, linked.asRetainedStorageView(0, commitContext));
            if (rebound == null) {
                return new OverlayItemHandlerStorage(readOnlyRejectInserts(delegate));
            }
            return new WorkbenchLDStorage(rebound, linked, commitContext);
        }
    }

    private static final class WorkbenchLDStorage extends OverlayItemHandlerStorage {

        private final LinkedItemHandler linked;
        private final CommitContext commitContext;

        private WorkbenchLDStorage(@NotNull IItemHandler backing, @NotNull LinkedItemHandler linked,
                                   @NotNull CommitContext commitContext) {
            super(backing);
            this.linked = linked;
            this.commitContext = commitContext;
        }

        @Override
        protected boolean onlyUnwrapTransparentDelegates() {
            return true;
        }

        @Override
        protected boolean isReversibleInsertSlot(int slot, @NotNull ItemStack template, int plannedCount) {
            return linked.isRetainedSlotReversible(slot, template, plannedCount, 0);
        }

        @NotNull
        @Override
        protected ItemStack commitInsert(int slot, @NotNull ItemStack stack, boolean simulate, boolean opaque) {
            boolean previous = commitContext.requireReversible;
            commitContext.requireReversible = !opaque;
            try {
                return super.commitInsert(slot, stack, simulate, opaque);
            } finally {
                commitContext.requireReversible = previous;
            }
        }

        @NotNull
        @Override
        protected IItemHandler resolveRollbackHandler(int slot) {
            IItemHandler target = commitContext.getRollbackTarget(slot);
            return target != null ? target : getBacking();
        }

        @Override
        protected void rollbackFinalCommit() {
            try {
                super.rollbackFinalCommit();
            } finally {
                commitContext.clear();
            }
        }

        @Override
        protected void onOuterClose(TransactionContext.Result result) {
            try {
                super.onOuterClose(result);
            } finally {
                commitContext.clear();
            }
        }
    }

    public static class ItemHandlerWrapper extends ItemHandlerDelegate {

        public ItemHandlerWrapper(IItemHandler delegate) {
            super(delegate);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }
    }

    private final class LinkedItemHandler implements IItemHandler {

        private final EnumFacing side;

        private LinkedItemHandler(EnumFacing side) {
            this.side = side;
        }

        private <R> R access(Function<IItemHandler, R> operation) {
            return withLinkedHandler(this.side, CapabilityItemHandler.ITEM_HANDLER_CAPABILITY,
                    DEFAULT_INVENTORY, operation);
        }

        private boolean hasSlot(IItemHandler handler, int slot) {
            return handler != DEFAULT_INVENTORY && slot >= 0 && slot < handler.getSlots();
        }

        private IItemHandler asRetainedStorageView(int depth, @Nullable CommitContext commitContext) {
            return new IItemHandler() {

                @Override
                public int getSlots() {
                    return access(handler -> handler == DEFAULT_INVENTORY ? 0 : handler.getSlots());
                }

                @NotNull
                @Override
                public ItemStack getStackInSlot(int slot) {
                    return access(handler -> hasSlot(handler, slot) ? handler.getStackInSlot(slot) : ItemStack.EMPTY);
                }

                @NotNull
                @Override
                public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                    if (stack.isEmpty()) {
                        return ItemStack.EMPTY;
                    }
                    return access(handler -> insertRetained(handler, slot, stack, simulate, depth, commitContext));
                }

                @NotNull
                @Override
                public ItemStack extractItem(int slot, int amount, boolean simulate) {
                    return ItemStack.EMPTY;
                }

                @Override
                public int getSlotLimit(int slot) {
                    return access(handler -> hasSlot(handler, slot) ? handler.getSlotLimit(slot) : 0);
                }

                @Override
                public boolean isItemValid(int slot, @NotNull ItemStack stack) {
                    return access(handler -> isRetainedItemValid(handler, slot, stack, depth));
                }
            };
        }

        private boolean isRetainedSlotReversible(int slot, @NotNull ItemStack template, int plannedCount, int depth) {
            return access(handler -> isRemoteSlotReversible(handler, slot, template, plannedCount, depth));
        }

        private boolean isRemoteSlotReversible(IItemHandler handler, int slot, ItemStack template,
                                               int plannedCount, int depth) {
            if (!hasSlot(handler, slot)) {
                return false;
            }
            IItemHandler leaf = ItemHandlerDelegate.unwrapTransparent(handler);
            if (leaf == null || CoverItemVoiding.isVoidingHandler(leaf) || leaf instanceof ItemNetHandler) {
                return false;
            }
            if (leaf instanceof LinkedItemHandler nextLinked) {
                if (depth >= MAX_RETAINED_DEPTH) {
                    return false;
                }
                if (ItemHandlerDelegate.rebindTransparent(
                        handler, nextLinked.asRetainedStorageView(depth + 1, null)) == null) {
                    return false;
                }
                return nextLinked.isRetainedSlotReversible(slot, template, plannedCount, depth + 1);
            }
            return OverlayItemHandlerStorage.isHandlerSlotReversible(handler, slot, template, plannedCount, true);
        }

        private boolean isRetainedItemValid(IItemHandler handler, int slot, ItemStack stack, int depth) {
            if (!hasSlot(handler, slot)) {
                return false;
            }
            IItemHandler leaf = ItemHandlerDelegate.unwrapTransparent(handler);
            if (leaf == null || CoverItemVoiding.isVoidingHandler(leaf) || leaf instanceof ItemNetHandler) {
                return false;
            }
            if (leaf instanceof LinkedItemHandler nextLinked) {
                if (depth >= MAX_RETAINED_DEPTH) {
                    return false;
                }
                IItemHandler rebound = ItemHandlerDelegate.rebindTransparent(
                        handler, nextLinked.asRetainedStorageView(depth + 1, null));
                return rebound != null && rebound.isItemValid(slot, stack);
            }
            return handler.isItemValid(slot, stack);
        }

        private ItemStack insertRetained(IItemHandler handler, int slot, ItemStack stack, boolean simulate, int depth,
                                         @Nullable CommitContext commitContext) {
            if (!hasSlot(handler, slot)) {
                return stack;
            }
            IItemHandler leaf = ItemHandlerDelegate.unwrapTransparent(handler);
            if (leaf == null || CoverItemVoiding.isVoidingHandler(leaf) || leaf instanceof ItemNetHandler) {
                return stack;
            }
            if (leaf instanceof LinkedItemHandler nextLinked) {
                if (depth >= MAX_RETAINED_DEPTH) {
                    return stack;
                }
                IItemHandler rebound = ItemHandlerDelegate.rebindTransparent(
                        handler, nextLinked.asRetainedStorageView(depth + 1, commitContext));
                return rebound == null ? stack : rebound.insertItem(slot, stack, simulate);
            }
            ItemStack stored = handler.getStackInSlot(slot);
            long required = (long) stored.getCount() + stack.getCount();
            if (required > handler.getSlotLimit(slot)) {
                return stack;
            }
            if (!simulate && commitContext != null && commitContext.requireReversible &&
                    !OverlayItemHandlerStorage.isHandlerSlotReversible(handler, slot, stack, stack.getCount(), true)) {
                return stack;
            }
            if (!simulate && commitContext != null) {
                IItemHandler bound = commitContext.getRollbackTarget(slot);
                if (bound != null && bound != handler) {
                    return stack;
                }
            }
            ItemStack rem = handler.insertItem(slot, stack, simulate);
            if (!simulate && commitContext != null && rem.getCount() < stack.getCount()) {
                commitContext.recordRollbackTarget(slot, handler);
            }
            return rem;
        }

        @Override
        public int getSlots() {
            return access(handler -> handler == DEFAULT_INVENTORY ? 0 : handler.getSlots());
        }

        @NotNull
        @Override
        public ItemStack getStackInSlot(int slot) {
            return access(handler -> hasSlot(handler, slot) ? handler.getStackInSlot(slot) : ItemStack.EMPTY);
        }

        @NotNull
        @Override
        public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            return access(handler -> hasSlot(handler, slot) ? handler.insertItem(slot, stack, simulate) : stack);
        }

        @NotNull
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return access(handler -> hasSlot(handler, slot) ? handler.getSlotLimit(slot) : 0);
        }

        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            return access(handler -> hasSlot(handler, slot) && handler.isItemValid(slot, stack));
        }
    }
}
