package gregtech.api.pattern;

import gregtech.api.capability.IMultipleTankHandler;
import gregtech.api.capability.impl.AbstractRecipeLogic;
import gregtech.api.metatileentity.multiblock.MultiblockControllerBase;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.ITypedStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.util.BlockInfo;
import gregtech.common.ConfigHolder;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;

import java.util.List;
import java.util.Set;

public final class FluidStructureElements {

    public static final StructureContributionKey<BlockPos, List<BlockPos>> FLUID_BLOCK_POSITIONS =
            StructureContributionKey.orderedList("gregtech:fluid_block_positions");

    private FluidStructureElements() {}

    public static IStructureElement<Object> fluidElement(net.minecraftforge.fluids.Fluid fluid) {
        Block fluidBlock = fluid.getBlock();
        String fluidName = fluid.getName();
        if (fluidBlock == null) {
            throw new IllegalArgumentException("Fluid \"" + fluidName + "\" has no associated block!");
        }
        IBlockState stillState = fluidBlock.getDefaultState();

        return new ITypedStructureElement<Object>() {

            @Override
            public boolean check(StructureEvaluationContext<Object> context) {
                IBlockState blockState = context.getBlockState();
                int kind = FluidStructureFillHelper.classifyFluidCell(
                        blockState.equals(stillState),
                        blockState.getBlock().isAir(blockState, context.getBlockAccess(), context.getPos()),
                        blockState.getBlock() == fluidBlock);
                if (kind == FluidStructureFillHelper.CELL_STILL_MATCH) {
                    return true;
                }
                if (kind == FluidStructureFillHelper.CELL_NEEDS_FILL) {
                    context.getCollector().emit(FLUID_BLOCK_POSITIONS, context.getPos().toImmutable());
                    return true;
                }
                return false;
            }

            @Override
            public Set<StructureElementCapability> getCapabilities() {
                return StructureElementCapability.snapshotSafe();
            }

            @Override
            public BlockInfo[] getCandidates() {
                IBlockState state = ConfigHolder.misc.showFluidsForAutoFillingMultiblocks ?
                        stillState : Blocks.AIR.getDefaultState();
                return new BlockInfo[]{new BlockInfo(state)};
            }

            @Override
            public boolean placeBlock(StructureEvaluationContext<Object> context,
                                      EntityPlayer player) {
                World world = context.getWorld();
                if (world == null || !world.isBlockLoaded(context.getPos(), false)) return false;
                IBlockState state = ConfigHolder.misc.showFluidsForAutoFillingMultiblocks ?
                        stillState : Blocks.AIR.getDefaultState();
                return world.setBlockState(context.getPos(), state);
            }
        };
    }

    public static void fillFluid(MultiblockControllerBase multi, List<BlockPos> toFill, FluidStack fluidStack) {
        if (fluidStack == null || fluidStack.getFluid() == null) {
            return;
        }
        fillFluid(multi, toFill, fluidStack.getFluid());
    }

    public static void fillFluid(MultiblockControllerBase multi, List<BlockPos> toFill,
                                 net.minecraftforge.fluids.Fluid fluid) {
        if (multi == null || toFill == null || toFill.isEmpty() || fluid == null || fluid.getBlock() == null) {
            return;
        }

        World world = multi.getWorld();
        if (world == null) {
            return;
        }

        AbstractRecipeLogic recipeLogic = multi.getRecipeLogic();
        if (recipeLogic == null) return;

        IMultipleTankHandler fluidInputs = recipeLogic.inputTank();
        if (fluidInputs == null) return;

        int bucketVolume = net.minecraftforge.fluids.Fluid.BUCKET_VOLUME;
        FluidStack toDrain = new FluidStack(fluid, bucketVolume);
        FluidStack drained = fluidInputs.drain(toDrain, false);
        if (drained == null || !FluidStructureFillHelper.hasFullBucket(drained.amount, bucketVolume)) {
            return;
        }

        IBlockState stillState = fluid.getBlock().getDefaultState();
        for (int i = 0; i < toFill.size(); ) {
            BlockPos pos = toFill.get(i);
            if (pos == null) {
                toFill.remove(i);
                continue;
            }
            boolean loaded = world.isBlockLoaded(pos, false);
            IBlockState current = loaded ? world.getBlockState(pos) : null;
            int action = FluidStructureFillHelper.classifyFillTarget(
                    loaded,
                    loaded && stillState.equals(current),
                    loaded && world.isAirBlock(pos),
                    loaded && current.getBlock() == fluid.getBlock());
            if (action == FluidStructureFillHelper.FILL_WAIT_RETRY) {
                i++;
                continue;
            }
            if (action == FluidStructureFillHelper.FILL_SKIP_ALREADY_STILL
                    || action == FluidStructureFillHelper.FILL_DROP_INVALID) {
                toFill.remove(i);
                continue;
            }
            boolean placed = world.setBlockState(pos, stillState, Constants.BlockFlags.SEND_TO_CLIENTS);
            FluidStack actuallyDrained = placed ? fluidInputs.drain(drained, true) : null;
            boolean drainedFull = actuallyDrained != null
                    && FluidStructureFillHelper.hasFullBucket(actuallyDrained.amount, bucketVolume);
            if (FluidStructureFillHelper.shouldCommitRemoval(placed, drainedFull)) {
                toFill.remove(i);
            } else if (placed) {
                world.setBlockState(pos, current, Constants.BlockFlags.SEND_TO_CLIENTS);
            }
            return;
        }
    }
}
