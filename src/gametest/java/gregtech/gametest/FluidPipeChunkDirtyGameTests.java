package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumTank;
import gregtech.common.pipelike.fluidpipe.BlockFluidPipe;
import gregtech.common.pipelike.fluidpipe.FluidPipeType;
import gregtech.common.pipelike.fluidpipe.tile.TileEntityFluidPipeTickable;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

public final class FluidPipeChunkDirtyGameTests {

    private FluidPipeChunkDirtyGameTests() {}

    @GTGameTest(batch = "world.fluid_pipe_dirty", timeoutTicks = 80)
    public static void fluidPipeFillDrainAndMidTickSaveMarkRealChunkDirty(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        BlockPos pipeRel = new BlockPos(4, 1, 4);
        TileEntityFluidPipeTickable pipe = placeFluidPipe(test, pipeRel);
        pipe.setConnection(EnumFacing.NORTH, true, false);
        Chunk chunk = test.world().getChunk(test.absolute(pipeRel));
        boolean[] done = new boolean[1];
        test.runAtTick(2, () -> {
            IFluidHandler handler = pipe.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY,
                    EnumFacing.NORTH);
            test.assertTrue(handler != null, "Connected fluid pipe must expose fluid handler");
            chunk.setModified(false);
            test.assertEquals(500, handler.fill(new FluidStack(FluidRegistry.WATER, 500), false), "Sim fill");
            test.assertTrue(!chunk.needsSaving(true), "Simulated fill must not dirty chunk");
            test.assertEquals(500, handler.fill(new FluidStack(FluidRegistry.WATER, 500), true), "Real fill");
            test.assertTrue(chunk.needsSaving(true), "Executed fill > 0 must dirty real chunk");
            chunk.setModified(false);
            test.assertEquals(200, handler.drain(200, false).amount, "Sim drain");
            test.assertTrue(!chunk.needsSaving(true), "Simulated drain must not dirty chunk");
            test.assertEquals(200, handler.drain(200, true).amount, "Real drain");
            test.assertTrue(chunk.needsSaving(true), "Executed drain > 0 after save must re-dirty cached chunk");
            done[0] = true;
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.fluid_pipe_dirty", timeoutTicks = 80)
    public static void fluidPipeDistributionMarksSourceChunkDirty(GTGameTestHelper test) {
        test.world().resetUpdateEntityTick();
        BlockPos pipeRel = new BlockPos(15, 1, 4);
        BlockPos tankRel = pipeRel.east();
        TileEntityFluidPipeTickable pipe = placeFluidPipe(test, pipeRel);
        MetaTileEntityQuantumTank sink = test.placeMTE(tankRel, MetaTileEntities.QUANTUM_TANK[0], EnumFacing.WEST);
        pipe.setConnection(EnumFacing.EAST, true, false);
        Chunk pipeChunk = test.world().getChunk(test.absolute(pipeRel));
        boolean[] armed = new boolean[1];

        test.runAtTick(2, () -> {
            IFluidHandler handler = pipe.getTankList(EnumFacing.WEST);
            test.assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), true), "Seed pipe");
            pipeChunk.setModified(false);
            test.assertTrue(!pipeChunk.needsSaving(true), "Chunk should be clean before distribution");
            armed[0] = true;
        });

        test.succeedWhen(() -> {
            if (!armed[0] || sink.getTypeValue().getFluidAmount() <= 0) return false;
            test.assertTrue(pipeChunk.needsSaving(true),
                    "Pipe distribution to neighbor must mark source pipe chunk dirty");
            return true;
        });
    }

    private static TileEntityFluidPipeTickable placeFluidPipe(GTGameTestHelper test, BlockPos rel) {
        BlockFluidPipe pipeBlock = MetaBlocks.FLUID_PIPES.get(GTValues.MODID)[FluidPipeType.NORMAL.ordinal()];
        Material material = pipeBlock.getEnabledMaterials().contains(Materials.Copper)
                ? Materials.Copper
                : pipeBlock.getEnabledMaterials().iterator().next();
        test.setBlock(rel, pipeBlock.getDefaultState());
        TileEntityFluidPipeTickable pipe = (TileEntityFluidPipeTickable) test.tile(rel);
        pipe.setPipeData(pipeBlock, FluidPipeType.NORMAL, material);
        return pipe;
    }
}
