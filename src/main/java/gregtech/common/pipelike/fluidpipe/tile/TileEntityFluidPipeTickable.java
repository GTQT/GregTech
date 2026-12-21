package gregtech.common.pipelike.fluidpipe.tile;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.Cover;
import gregtech.api.cover.CoverableView;
import gregtech.api.metatileentity.IDataInfoProvider;
import gregtech.api.metatileentity.interfaces.NeighborCacheExtension;
import gregtech.api.util.EntityDamageUtil;
import gregtech.api.util.TextFormattingUtil;
import gregtech.common.covers.CoverPump;
import gregtech.common.pipelike.fluidpipe.net.PipeTankList;

import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.Style;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

public class TileEntityFluidPipeTickable extends TileEntityFluidPipe implements ITickable, IDataInfoProvider {

    public byte lastReceivedFrom = 0, oldLastReceivedFrom = 0;
    private PipeTankList pipeTankList;
    private final EnumMap<EnumFacing, PipeTankList> tankLists = new EnumMap<>(EnumFacing.class);
    private FluidTank[] fluidTanks;
    private long timer = 0L;
    private final int offset = GTValues.RNG.nextInt(20);
    private final FluidPipeDirtyTracker<Chunk> dirtyTracker = new FluidPipeDirtyTracker<>();
    private final FluidPipeDirtyTracker.ChunkSink<Chunk> chunkSink = new PipeChunkSink();

    public long getOffsetTimer() {
        return timer + offset;
    }

    @Nullable
    @Override
    public <T> T getCapabilityInternal(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
            PipeTankList tankList = getTankList(facing);
            if (tankList == null)
                return null;
            return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(tankList);
        }
        return super.getCapabilityInternal(capability, facing);
    }

    @Override
    public void update() {
        timer++;
        getCoverableImplementation().update();
        if (!world.isRemote && getOffsetTimer() % FREQUENCY == 0) {
            lastReceivedFrom &= 63;
            if (lastReceivedFrom == 63) {
                lastReceivedFrom = 0;
            }

            boolean shouldDistribute = (oldLastReceivedFrom == lastReceivedFrom);
            int tanks = getNodeData().getTanks();
            boolean fluidDistributed = false;
            if (shouldDistribute) {
                dirtyTracker.beginBatch();
            }
            try {
                for (int i = 0, j = GTValues.RNG.nextInt(tanks); i < tanks; i++) {
                    int index = (i + j) % tanks;
                    FluidTank tank = getFluidTanks()[index];
                    FluidStack fluid = tank.getFluid();
                    if (fluid == null)
                        continue;
                    if (fluid.amount <= 0) {
                        tank.setFluid(null);
                        continue;
                    }

                    if (shouldDistribute) {
                        if (distributeFluid(tank, fluid) > 0) {
                            fluidDistributed = true;
                        }
                        lastReceivedFrom = 0;
                    }
                }
            } finally {
                if (fluidDistributed) {
                    markFluidDirty();
                }
                if (shouldDistribute) {
                    flushFluidDirtyBatch();
                }
            }
            oldLastReceivedFrom = lastReceivedFrom;
        }
    }

    @Override
    public boolean supportsTicking() {
        return true;
    }

    private int distributeFluid(FluidTank tank, FluidStack fluid) {
        // Tank, From, Amount to receive
        List<FluidTransaction> tanks = new ArrayList<>();
        int budget = Math.min(getCapacityPerTank() / 2, fluid.amount);
        if (budget <= 0) return 0;
        long availableCapacity = 0;

        for (byte i = 0, j = (byte) GTValues.RNG.nextInt(6); i < 6; i++) {
            // Get a list of tanks accepting fluids, and what side they're on
            byte side = (byte) ((i + j) % 6);
            EnumFacing facing = EnumFacing.VALUES[side];

            if (!isConnected(facing) || (lastReceivedFrom & (1 << side)) != 0 ||
                    !isNeighborLoaded(facing)) {
                continue;
            }

            TileEntity neighbor = getNeighbor(facing);
            if (neighbor == null) continue;
            IFluidHandler fluidHandler = neighbor.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,
                    facing.getOpposite());
            if (fluidHandler == null) continue;

            IFluidHandler pipeTank = tank;
            Cover cover = getCoverableImplementation().getCoverAtSide(facing);

            // pipeTank should only be determined by the cover attached to the actual pipe
            if (cover != null) {
                pipeTank = cover.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, pipeTank);
                // Shutter covers return null capability when active, so check here to prevent NPE
                if (pipeTank == null || checkForPumpCover(cover)) continue;
            } else {
                CoverableView coverable = neighbor.getCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER,
                        facing.getOpposite());
                if (coverable != null) {
                    cover = coverable.getCoverAtSide(facing.getOpposite());
                    if (checkForPumpCover(cover)) continue;
                }
            }

            FluidStack drainable = pipeTank.drain(new FluidStack(fluid, budget), false);
            if (drainable == null || drainable.amount <= 0) {
                continue;
            }

            int offered = Math.min(budget, drainable.amount);
            int filled = Math.min(fluidHandler.fill(new FluidStack(fluid, offered), false), offered);

            if (filled > 0) {
                tanks.add(new FluidTransaction(fluidHandler, pipeTank, filled));
                availableCapacity += filled;
            }
        }

        int remaining = budget;
        PipeFluidTank pipeTank = tank instanceof PipeFluidTank ? (PipeFluidTank) tank : null;
        boolean prevSuppress = pipeTank != null && pipeTank.setSuppressNotification(true);
        boolean completedNormally = false;
        try {
            for (FluidTransaction transaction : tanks) {
                int share = FluidPipeTransfer.share(transaction.amount, availableCapacity, budget, remaining);
                remaining -= FluidPipeTransfer.move(transaction.pipeTank, transaction.target, tank, fluid, share, pos);
                if (remaining <= 0) break;
            }
            completedNormally = true;
            return budget - remaining;
        } finally {
            if (pipeTank != null) {
                pipeTank.setSuppressNotification(prevSuppress);
            }
            if (!completedNormally && FluidPipeDirtyTracker.shouldMarkDirtyForDrain(true, budget - remaining)) {
                markFluidDirty();
            }
        }
    }

    private boolean checkForPumpCover(@Nullable Cover cover) {
        if (cover instanceof CoverPump coverPump) {
            int pipeThroughput = getNodeData().getThroughput() * 20;
            if (coverPump.getTransferRate() > pipeThroughput) {
                coverPump.setTransferRate(pipeThroughput);
            }
            return true; // disable pushing completely if there's a pump
        }
        return false;
    }

    public void checkAndDestroy(@NotNull FluidStack stack) {
        FluidPipeHazard hazard = FluidPipeHazard.evaluate(getNodeData(), stack);
        if (hazard.hasHazard()) {
            destroyPipe(stack, hazard.burning, hazard.leaking, hazard.corroding, hazard.shattering, hazard.melting);
        }
    }

    public void destroyPipe(FluidStack stack, boolean isBurning, boolean isLeaking, boolean isCorroding,
                            boolean isShattering, boolean isMelting) {
        int beforeAmount = stack == null ? 0 : stack.amount;
        // prevent the sound from spamming when filled from anything not a pipe
        if (getOffsetTimer() % 10 == 0) {
            world.playSound(null, pos, SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }

        if (isLeaking) {
            TileEntityFluidPipe.spawnParticles(world, pos, EnumFacing.UP, EnumParticleTypes.SMOKE_NORMAL,
                    7 + GTValues.RNG.nextInt(2));

            // voids 10%
            stack.amount = FluidPipeHazard.retainFraction(stack.amount, 9, 10);

            // apply heat damage in area surrounding the pipe
            if (getOffsetTimer() % 20 == 0) {
                EntityDamageUtil.applyTemperatureDamageNearby(getPipeWorld(),
                        new AxisAlignedBB(getPipePos()).grow(2), stack.getFluid().getTemperature(stack), 2.0F, 10);
            }

            // chance to do a small explosion
            if (GTValues.RNG.nextInt(isBurning ? 3 : 7) == 0) {
                this.doExplosion(1.0f + GTValues.RNG.nextFloat());
            }
        }

        if (isCorroding) {
            TileEntityFluidPipe.spawnParticles(world, pos, EnumFacing.UP, EnumParticleTypes.CRIT_MAGIC,
                    3 + GTValues.RNG.nextInt(2));

            // voids 25%
            stack.amount = FluidPipeHazard.retainFraction(stack.amount, 3, 4);

            // apply chemical damage in area surrounding the pipe
            if (getOffsetTimer() % 20 == 0) {
                EntityDamageUtil.applyChemicalDamageNearby(getPipeWorld(),
                        new AxisAlignedBB(getPipePos()).grow(1), 2);
            }

            // 1/10 chance to void everything and destroy the pipe
            if (GTValues.RNG.nextInt(10) == 0) {
                stack.amount = 0;
                world.setBlockToAir(pos);
            }
        }

        if (isBurning || isMelting) {
            TileEntityFluidPipe.spawnParticles(world, pos, EnumFacing.UP, EnumParticleTypes.FLAME,
                    (isMelting ? 7 : 3) + GTValues.RNG.nextInt(2));

            // voids 75%
            stack.amount = FluidPipeHazard.retainFraction(stack.amount, 1, 4);

            // 1/4 chance to burn everything around it
            if (GTValues.RNG.nextInt(4) == 0) {
                TileEntityFluidPipe.setNeighboursToFire(world, pos);
            }

            // apply heat damage in area surrounding the pipe
            if (isMelting && getOffsetTimer() % 20 == 0) {
                EntityDamageUtil.applyTemperatureDamageNearby(getPipeWorld(),
                        new AxisAlignedBB(getPipePos()).grow(2), stack.getFluid().getTemperature(stack), 2.0F, 10);
            }

            // 1/10 chance to void everything and burn the pipe
            if (GTValues.RNG.nextInt(10) == 0) {
                stack.amount = 0;
                world.setBlockState(pos, Blocks.FIRE.getDefaultState());
            }
        }

        if (isShattering) {
            TileEntityFluidPipe.spawnParticles(world, pos, EnumFacing.UP, EnumParticleTypes.CLOUD,
                    3 + GTValues.RNG.nextInt(2));

            // voids 75%
            stack.amount = FluidPipeHazard.retainFraction(stack.amount, 1, 4);

            // apply frost damage in area surrounding the pipe
            if (getOffsetTimer() % 20 == 0) {
                EntityDamageUtil.applyTemperatureDamageNearby(getPipeWorld(),
                        new AxisAlignedBB(getPipePos()).grow(2), stack.getFluid().getTemperature(stack), 2.0F, 10);
            }

            // 1/10 chance to void everything and freeze the pipe
            if (GTValues.RNG.nextInt(10) == 0) {
                stack.amount = 0;
                world.setBlockToAir(pos);
            }
        }

        if (stack != null && FluidPipeDirtyTracker.hasAmountChanged(beforeAmount, stack.amount)) {
            markFluidDirty();
        }
    }

    public void markFluidDirty() {
        World currentWorld = world;
        BlockPos currentPos = pos;
        dirtyTracker.markDirty(
                currentWorld != null,
                currentWorld != null && currentWorld.isRemote,
                currentPos != null,
                isInvalid(),
                currentPos == null ? 0 : currentPos.getX(),
                currentPos == null ? 0 : currentPos.getZ(),
                currentWorld != null && currentWorld.getChunkProvider() != null,
                chunkSink);
    }

    private void flushFluidDirtyBatch() {
        World currentWorld = world;
        BlockPos currentPos = pos;
        dirtyTracker.endBatch(
                currentWorld != null,
                currentWorld != null && currentWorld.isRemote,
                currentPos != null,
                isInvalid(),
                currentPos == null ? 0 : currentPos.getX(),
                currentPos == null ? 0 : currentPos.getZ(),
                currentWorld != null && currentWorld.getChunkProvider() != null,
                chunkSink);
    }

    @Override
    public void setWorld(@NotNull World worldIn) {
        super.setWorld(worldIn);
        dirtyTracker.clearCache();
    }

    @Override
    public void setPos(@NotNull BlockPos posIn) {
        super.setPos(posIn);
        dirtyTracker.clearCache();
    }

    @Override
    public void invalidate() {
        super.invalidate();
        dirtyTracker.clearCache();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        dirtyTracker.clearCache();
    }

    private IFluidHandler getFluidHandlerAt(EnumFacing facing, EnumFacing oppositeSide) {
        if (!isNeighborLoaded(facing)) {
            return null;
        }
        TileEntity tile = getNeighbor(facing);
        if (tile == null) {
            return null;
        }
        return tile.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, oppositeSide);
    }

    public void receivedFrom(EnumFacing facing) {
        if (facing != null) {
            lastReceivedFrom |= (1 << facing.getIndex());
        }
    }

    public FluidStack getContainedFluid(int channel) {
        if (channel < 0 || channel >= getFluidTanks().length) return null;
        return getFluidTanks()[channel].getFluid();
    }

    private void createTanksList() {
        fluidTanks = new FluidTank[getNodeData().getTanks()];
        for (int i = 0; i < getNodeData().getTanks(); i++) {
            fluidTanks[i] = new PipeFluidTank(getCapacityPerTank(), this::markFluidDirty);
        }
        pipeTankList = new PipeTankList(this, null, fluidTanks);
        for (EnumFacing facing : EnumFacing.VALUES) {
            tankLists.put(facing, new PipeTankList(this, facing, fluidTanks));
        }
    }

    public PipeTankList getTankList() {
        if (pipeTankList == null || fluidTanks == null) {
            createTanksList();
        }
        return pipeTankList;
    }

    public PipeTankList getTankList(EnumFacing facing) {
        if (tankLists.isEmpty() || fluidTanks == null) {
            createTanksList();
        }
        return tankLists.getOrDefault(facing, pipeTankList);
    }

    public FluidTank[] getFluidTanks() {
        if (pipeTankList == null || fluidTanks == null) {
            createTanksList();
        }
        return fluidTanks;
    }

    public FluidStack[] getContainedFluids() {
        FluidStack[] fluids = new FluidStack[getFluidTanks().length];
        for (int i = 0; i < fluids.length; i++) {
            fluids[i] = fluidTanks[i].getFluid();
        }
        return fluids;
    }

    @NotNull
    @Override
    public NBTTagCompound writeToNBT(@NotNull NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < getFluidTanks().length; i++) {
            FluidStack stack1 = getContainedFluid(i);
            NBTTagCompound fluidTag = new NBTTagCompound();
            if (stack1 == null || stack1.amount <= 0)
                fluidTag.setBoolean("isNull", true);
            else
                stack1.writeToNBT(fluidTag);
            list.appendTag(fluidTag);
        }
        nbt.setTag("Fluids", list);
        return nbt;
    }

    @Override
    public void readFromNBT(@NotNull NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        readFluidsFromNBT(nbt);
    }

    void readFluidsFromNBT(@NotNull NBTTagCompound nbt) {
        NBTTagList list = (NBTTagList) nbt.getTag("Fluids");
        createTanksList();
        if (list == null) {
            return;
        }
        for (int i = 0; i < list.tagCount() && i < fluidTanks.length; i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            if (!tag.getBoolean("isNull")) {
                ((PipeFluidTank) fluidTanks[i]).setFluidSilent(FluidStack.loadFluidStackFromNBT(tag));
            }
        }
    }

    @NotNull
    @Override
    public List<ITextComponent> getDataInfo() {
        List<ITextComponent> list = new ArrayList<>();

        FluidStack[] fluids = this.getContainedFluids();
        if (fluids != null) {
            boolean allTanksEmpty = true;
            for (int i = 0; i < fluids.length; i++) {
                if (fluids[i] != null) {
                    if (fluids[i].getFluid() == null)
                        continue;

                    allTanksEmpty = false;
                    list.add(new TextComponentTranslation("behavior.tricorder.tank", i,
                            new TextComponentTranslation(TextFormattingUtil.formatNumbers(fluids[i].amount))
                                    .setStyle(new Style().setColor(TextFormatting.GREEN)),
                            new TextComponentTranslation(TextFormattingUtil.formatNumbers(this.getCapacityPerTank()))
                                    .setStyle(new Style().setColor(TextFormatting.YELLOW)),
                            new TextComponentTranslation(fluids[i].getFluid().getLocalizedName(fluids[i]))
                                    .setStyle(new Style().setColor(TextFormatting.GOLD))));
                }
            }

            if (allTanksEmpty)
                list.add(new TextComponentTranslation("behavior.tricorder.tanks_empty"));
        }
        return list;
    }

    private final class PipeChunkSink implements FluidPipeDirtyTracker.ChunkSink<Chunk> {

        @Nullable
        @Override
        public Chunk getLoadedChunk(int chunkX, int chunkZ) {
            return NeighborCacheExtension.getLoadedChunk(world, chunkX, chunkZ);
        }

        @Override
        public boolean isChunkValid(@NotNull Chunk chunk, int chunkX, int chunkZ) {
            return chunk.isLoaded() && chunk.getWorld() == world && chunk.x == chunkX && chunk.z == chunkZ;
        }

        @Override
        public void markChunkDirty(@NotNull Chunk chunk) {
            chunk.markDirty();
        }

        @Override
        public void markFallbackDirty() {
            world.markChunkDirty(pos, TileEntityFluidPipeTickable.this);
        }
    }

    private static class FluidTransaction {

        public final IFluidHandler target;
        public final IFluidHandler pipeTank;
        public final int amount;

        private FluidTransaction(IFluidHandler target, IFluidHandler pipeTank, int amount) {
            this.target = target;
            this.pipeTank = pipeTank;
            this.amount = amount;
        }
    }
}
