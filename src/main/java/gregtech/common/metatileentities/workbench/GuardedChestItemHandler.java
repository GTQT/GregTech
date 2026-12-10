package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.ISlotModifiableHandler;
import gregtech.api.capability.impl.ItemHandlerList;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.BlockRedstoneDiode;
import net.minecraft.block.BlockRedstoneWire;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;

final class GuardedChestItemHandler implements IItemHandlerModifiable, ISlotModifiableHandler {

    private static final int CHEST_SLOTS = 27;
    private static final ClassValue<Boolean> USES_VANILLA_CHEST_CAPABILITY = new ClassValue<>() {

        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("getCapability", Capability.class, EnumFacing.class)
                        .getDeclaringClass() == TileEntityChest.class;
            } catch (NoSuchMethodException e) {
                return Boolean.FALSE;
            }
        }
    };

    private final World world;
    private final BlockPos upperPos;
    private final WeakReference<TileEntityChest> upperRef;
    @Nullable
    private final BlockPos lowerPos;
    @Nullable
    private final WeakReference<TileEntityChest> lowerRef;
    private final int upperSlots;
    private final int totalSlots;

    private GuardedChestItemHandler(@NotNull World world, @NotNull BlockPos upperPos, @NotNull TileEntityChest upper,
                                    @Nullable BlockPos lowerPos, @Nullable TileEntityChest lower,
                                    int upperSlots, int totalSlots) {
        this.world = world;
        this.upperPos = upperPos.toImmutable();
        this.upperRef = new WeakReference<>(upper);
        this.lowerPos = lowerPos != null ? lowerPos.toImmutable() : null;
        this.lowerRef = lower != null ? new WeakReference<>(lower) : null;
        this.upperSlots = upperSlots;
        this.totalSlots = totalSlots;
    }

    static GuardedChestItemHandler single(@NotNull World world, @NotNull BlockPos pos, @NotNull TileEntityChest chest) {
        IItemHandler handler = chest.getSingleChestHandler();
        int slots = handler != null ? Math.max(0, handler.getSlots()) : CHEST_SLOTS;
        return new GuardedChestItemHandler(world, pos, chest, null, null, slots, slots);
    }

    static boolean usesVanillaChestCapability(@NotNull TileEntityChest chest) {
        return USES_VANILLA_CHEST_CAPABILITY.get(chest.getClass());
    }

    static GuardedChestItemHandler doubleChest(@NotNull World world, @NotNull BlockPos upperPos,
                                               @NotNull TileEntityChest upper, @NotNull BlockPos lowerPos,
                                               @NotNull TileEntityChest lower) {
        IItemHandler upperHandler = upper.getSingleChestHandler();
        IItemHandler lowerHandler = lower.getSingleChestHandler();
        int upperSlots = upperHandler != null ? Math.max(0, upperHandler.getSlots()) : CHEST_SLOTS;
        int lowerSlots = lowerHandler != null ? Math.max(0, lowerHandler.getSlots()) : CHEST_SLOTS;
        return new GuardedChestItemHandler(world, upperPos, upper, lowerPos, lower, upperSlots,
                upperSlots + lowerSlots);
    }

    static boolean isLiveChest(@Nullable World world, @Nullable BlockPos pos, @Nullable TileEntityChest chest) {
        return world != null && pos != null && chest != null && !chest.isInvalid()
                && world.isBlockLoaded(pos, false) && world.getTileEntity(pos) == chest;
    }

    private boolean isUpperSlot(int slot) {
        return lowerRef == null || slot < upperSlots;
    }

    private int toLocalSlot(int slot, boolean accessingUpper) {
        return accessingUpper ? slot : slot - upperSlots;
    }

    @Nullable
    private TileEntityChest getLiveChest(boolean accessingUpper) {
        BlockPos pos = accessingUpper ? upperPos : lowerPos;
        WeakReference<TileEntityChest> ref = accessingUpper ? upperRef : lowerRef;
        if (ref == null) {
            return null;
        }
        TileEntityChest chest = ref.get();
        return isLiveChest(world, pos, chest) ? chest : null;
    }

    @Nullable
    private IItemHandler getLiveSlotHandler(int slot, boolean accessingUpper, int localSlot) {
        if (slot < 0 || slot >= totalSlots) {
            return null;
        }
        TileEntityChest chest = getLiveChest(accessingUpper);
        if (chest == null) {
            return null;
        }
        IItemHandler handler = chest.getSingleChestHandler();
        return handler != null && localSlot >= 0 && localSlot < handler.getSlots() ? handler : null;
    }

    private void notifyPartner(boolean accessedUpper) {
        if (lowerRef == null) {
            return;
        }
        TileEntityChest partner = getLiveChest(!accessedUpper);
        if (partner == null) {
            return;
        }
        BlockPos partnerPos = !accessedUpper ? upperPos : lowerPos;
        if (world.isAreaLoaded(partnerPos, 5, false)) {
            partner.markDirty();
            return;
        }
        world.markChunkDirty(partnerPos, partner);
        if (world.getBlockState(partnerPos).getBlock() == Blocks.AIR) {
            return;
        }
        for (EnumFacing facing : EnumFacing.VALUES) {
            BlockPos adj = partnerPos.offset(facing);
            if (!world.isBlockLoaded(adj, false)) {
                continue;
            }
            IBlockState adjState = world.getBlockState(adj);
            if (isSafeNeighborTarget(world, adj, adjState)) {
                adjState.getBlock().onNeighborChange(world, adj, partnerPos);
            }
            if (adjState.getBlock().isNormalCube(adjState, world, adj)) {
                BlockPos second = adj.offset(facing);
                if (world.isBlockLoaded(second, false)) {
                    IBlockState secondState = world.getBlockState(second);
                    if (secondState.getBlock().getWeakChanges(world, second)
                            && isSafeNeighborTarget(world, second, secondState)) {
                        secondState.getBlock().onNeighborChange(world, second, partnerPos);
                    }
                }
            }
        }
    }

    private static boolean areHorizontalLoaded(@NotNull World world, @NotNull BlockPos pos) {
        if (!world.isBlockLoaded(pos, false)) {
            return false;
        }
        for (EnumFacing side : EnumFacing.HORIZONTALS) {
            if (!world.isBlockLoaded(pos.offset(side), false)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSafeNeighborTarget(@NotNull World world, @NotNull BlockPos pos,
                                                @NotNull IBlockState state) {
        if (!areHorizontalLoaded(world, pos)) {
            return false;
        }
        if (state.getBlock() instanceof BlockRedstoneDiode diode
                && state.getPropertyKeys().contains(BlockHorizontal.FACING)) {
            if (!diode.canBlockStay(world, pos)) {
                return false;
            }
            EnumFacing inputFacing = state.getValue(BlockHorizontal.FACING);
            BlockPos inputPos = pos.offset(inputFacing);
            if (!areHorizontalLoaded(world, inputPos)) {
                return false;
            }
            IBlockState inputState = world.getBlockState(inputPos);
            if (inputState.getBlock().shouldCheckWeakPower(inputState, world, inputPos, inputFacing)) {
                for (EnumFacing side : EnumFacing.HORIZONTALS) {
                    BlockPos powerSource = inputPos.offset(side);
                    IBlockState powerState = world.getBlockState(powerSource);
                    if (powerState.getBlock() == Blocks.REDSTONE_WIRE
                            && powerState.getPropertyKeys().contains(BlockRedstoneWire.POWER)
                            && powerState.getValue(BlockRedstoneWire.POWER) > 0
                            && !areHorizontalLoaded(world, powerSource)) {
                        return false;
                    }
                }
            }
            if (inputState.getBlock().isNormalCube(inputState, world, inputPos)
                    && !areHorizontalLoaded(world, inputPos.offset(inputFacing))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int getSlots() {
        return totalSlots;
    }

    @Override
    public boolean isSlotModifiable(int slot) {
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        return ItemHandlerList.isSlotModifiable(handler, localSlot);
    }

    @Override
    public boolean hasReadOnlyItemValidity(int slot) {
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        return ItemHandlerList.hasReadOnlyItemValidity(handler, localSlot);
    }

    @Override
    public int checkEmptiedSlotValidity(int slot, @NotNull ItemStack stack) {
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        return handler != null ? ItemHandlerList.checkEmptiedSlotValidity(handler, localSlot, stack) : 0;
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        return handler != null ? handler.getStackInSlot(localSlot) : ItemStack.EMPTY;
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        if (!(handler instanceof IItemHandlerModifiable modifiable)) {
            return;
        }
        ItemStack before = handler.getStackInSlot(localSlot);
        if (ItemStack.areItemStacksEqual(before, stack)) {
            return;
        }
        modifiable.setStackInSlot(localSlot, stack);
        notifyPartner(accessingUpper);
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        if (handler == null) {
            return stack;
        }
        int starting = stack.getCount();
        ItemStack remaining = handler.insertItem(localSlot, stack, simulate);
        if (!simulate && remaining.getCount() != starting) {
            notifyPartner(accessingUpper);
        }
        return remaining;
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        if (handler == null) {
            return ItemStack.EMPTY;
        }
        ItemStack extracted = handler.extractItem(localSlot, amount, simulate);
        if (!simulate && !extracted.isEmpty()) {
            notifyPartner(accessingUpper);
        }
        return extracted;
    }

    @Override
    public int getSlotLimit(int slot) {
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        return handler != null ? handler.getSlotLimit(localSlot) : 0;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        boolean accessingUpper = isUpperSlot(slot);
        int localSlot = toLocalSlot(slot, accessingUpper);
        IItemHandler handler = getLiveSlotHandler(slot, accessingUpper, localSlot);
        return handler != null && handler.isItemValid(localSlot, stack);
    }
}
