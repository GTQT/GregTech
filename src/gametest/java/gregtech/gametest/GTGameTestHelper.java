package gregtech.gametest;

import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.metatileentity.MetaTileEntityHolder;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.MultiblockShapeInfo;
import gregtech.api.util.BlockInfo;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;

public final class GTGameTestHelper {

    private final WorldServer world;
    private final BlockPos origin;
    final long startedAt = System.nanoTime();
    private final NavigableMap<Integer, List<Runnable>> scheduled = new TreeMap<>();
    private BooleanSupplier completion;
    private int tick;
    private boolean complete;

    GTGameTestHelper(WorldServer world, BlockPos origin) {
        this.world = world;
        this.origin = origin;
    }

    public WorldServer world() {
        return world;
    }

    public BlockPos origin() {
        return origin;
    }

    public int tick() {
        return tick;
    }

    public BlockPos absolute(BlockPos relative) {
        if (relative.getX() < 0 || relative.getZ() < 0 || relative.getX() >= 32 || relative.getZ() >= 32) {
            throw new IllegalArgumentException("Position outside 32×32 GameTest plot: " + relative);
        }
        return origin.add(relative);
    }

    public void setBlock(BlockPos relative, IBlockState state) {
        world.setBlockState(absolute(relative), state);
    }

    public <T extends MetaTileEntity> T placeMTE(BlockPos relative, T prototype, EnumFacing front) {
        setBlock(relative, prototype.getBlock().getDefaultState());
        MetaTileEntityHolder holder = (MetaTileEntityHolder) tile(relative);
        MetaTileEntity mte = holder.setMetaTileEntity(prototype);
        mte.setFrontFacing(front);
        mte.onPlacement();
        @SuppressWarnings("unchecked") T placed = (T) prototype.getClass().cast(mte);
        return placed;
    }

    public void placeShape(BlockPos relative, MultiblockShapeInfo shape) {
        BlockInfo[][][] blocks = shape.getBlocks();
        for (int x = 0; x < blocks.length; x++) {
            for (int y = 0; y < blocks[x].length; y++) {
                for (int z = 0; z < blocks[x][y].length; z++) {
                    BlockInfo info = blocks[x][y][z];
                    if (info == null) continue;
                    BlockPos pos = relative.add(x, y, z);
                    TileEntity tile = info.getTileEntity();
                    if (tile instanceof MetaTileEntityHolder) {
                        MetaTileEntity prototype = ((MetaTileEntityHolder) tile).getMetaTileEntity();
                        placeMTE(pos, prototype, prototype.getFrontFacing());
                    } else {
                        setBlock(pos, info.getBlockState());
                        if (tile != null) {
                            replaceTile(pos, tile.writeToNBT(new NBTTagCompound()));
                        }
                    }
                }
            }
        }
    }

    public void formMultiblock(MultiblockControllerBase controller) {
        controller.checkStructurePattern();
        assertTrue(controller.isStructureFormed(), "Multiblock did not form at " + controller.getPos());
    }

    public TileEntity tile(BlockPos relative) {
        TileEntity tile = world.getTileEntity(absolute(relative));
        assertTrue(tile != null, "No tile entity at " + absolute(relative));
        return tile;
    }

    public void insertItem(BlockPos relative, EnumFacing side, int slot, ItemStack stack) {
        IItemHandler inventory = tile(relative).getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side);
        assertTrue(inventory != null, "No item handler at " + absolute(relative));
        assertTrue(inventory.insertItem(slot, stack, false).isEmpty(), "Item rejected at " + absolute(relative));
    }

    public void fillFluid(BlockPos relative, EnumFacing side, FluidStack stack) {
        IFluidHandler handler = tile(relative).getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side);
        assertTrue(handler != null, "No fluid handler at " + absolute(relative));
        assertEquals(stack.amount, handler.fill(stack, true), "Fluid rejected at " + absolute(relative));
    }

    public void unloadChunk(BlockPos relative) {
        BlockPos pos = absolute(relative);
        Chunk chunk = world.getChunkProvider().getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
        assertTrue(chunk != null, "Chunk already unloaded at " + pos);
        world.getChunkProvider().queueUnload(chunk);
    }

    public TileEntity saveAndReloadTile(BlockPos relative) {
        return replaceTile(relative, tile(relative).writeToNBT(new NBTTagCompound()));
    }

    public TileEntity replaceTile(BlockPos relative, NBTTagCompound data) {
        BlockPos pos = absolute(relative);
        data.setInteger("x", pos.getX());
        data.setInteger("y", pos.getY());
        data.setInteger("z", pos.getZ());
        TileEntity reloaded = TileEntity.create(world, data);
        assertTrue(reloaded != null, "Could not load tile NBT at " + pos);
        world.removeTileEntity(pos);
        world.setTileEntity(pos, reloaded);
        return reloaded;
    }

    public void runAtTick(int at, Runnable action) {
        if (at < tick) throw new IllegalArgumentException("Cannot schedule a past GameTest tick: " + at);
        scheduled.computeIfAbsent(at, ignored -> new ArrayList<>()).add(action);
    }

    public void succeedWhen(BooleanSupplier condition) {
        if (completion != null) throw new IllegalStateException("GameTest success condition is already registered");
        completion = Objects.requireNonNull(condition);
    }

    void advance() {
        while (!scheduled.isEmpty() && scheduled.firstKey() == tick) {
            for (Runnable action : scheduled.pollFirstEntry().getValue()) {
                action.run();
            }
        }
        complete = completion != null && scheduled.isEmpty() && completion.getAsBoolean();
        if (!complete) tick++;
    }

    boolean isComplete() {
        return complete;
    }

    public void assertTrue(boolean condition, String message) {
        if (!condition) fail(message);
    }

    public void assertEquals(Object expected, Object actual, String message) {
        assertTrue(Objects.equals(expected, actual), message + " (expected " + expected + ", got " + actual + ")");
    }

    public void fail(String message) {
        throw new AssertionError(message);
    }
}
