package gregtech.api.worldgen.populator;

import gregtech.api.unification.FluidUnifier;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.stack.UnificationEntry;
import gregtech.api.util.GTLog;
import gregtech.api.worldgen.config.OreDepositDefinition;
import gregtech.api.worldgen.generator.GridEntryInfo;
import gregtech.common.blocks.MetaBlocks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.IFluidBlock;

import java.util.Collection;
import java.util.Random;

public class SurfaceRockPopulator implements VeinChunkPopulator {

    private final Material material;

    public SurfaceRockPopulator(Material material) {
        this.material = material;
    }

    private static boolean hasUndergroundMaterials(Collection<IBlockState> generatedBlocks) {
        for (IBlockState blockState : generatedBlocks) {
            if (blockState.getBlock() instanceof IFluidBlock || blockState.getBlock() instanceof BlockLiquid) {
                Fluid fluid = FluidRegistry.lookupFluidForBlock(blockState.getBlock());
                if (fluid != null && FluidUnifier.getMaterialFromFluid(fluid) != null) {
                    return true;
                }
            } else {
                ItemStack itemStack = new ItemStack(blockState.getBlock(), 1,
                        blockState.getBlock().getMetaFromState(blockState));
                UnificationEntry entry = OreDictUnifier.getUnificationEntry(itemStack);
                if (entry != null && entry.material != null && entry.material.hasProperty(PropertyKey.ORE)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean setStoneBlock(World world, BlockPos blockPos) {
        return world.setBlockState(blockPos,
                MetaBlocks.SURFACE_ROCK.get(this.material).getBlock(this.material));
    }

    /**
     * Generates the Surface Rock for an underground vein. Replaces the applicable topmost block in the chunk with a
     * Surface Rock, at a random position in the chunk. Does not run on a Flat world type
     *
     * @param world         - The Minecraft world. Used for finding the top most block and its state
     * @param chunkX        - The X chunk coordinate
     * @param chunkZ        - The Z chunk coordinate
     * @param random        - A Random parameter. Used for determining the number of spawned Surface Blocks and their
     *                      position
     * @param definition    - The Ore Vein definition
     * @param gridEntryInfo - Information about the ore generation grid for the current generation section
     */
    @Override
    public void populateChunk(World world, int chunkX, int chunkZ, Random random, OreDepositDefinition definition,
                              GridEntryInfo gridEntryInfo) {
        int stonesCount = random.nextInt(2) + 1;
        int failedGenerationCounter = 0;
        if (world.getWorldType() != WorldType.FLAT) {
            if (!hasUndergroundMaterials(gridEntryInfo.getGeneratedBlocks(definition, chunkX, chunkZ))) {
                return;
            }

            int baseX = chunkX * 16 + 8;
            int baseZ = chunkZ * 16 + 8;

            for (int i = 0; i < stonesCount; i++) {
                int randomX = baseX + random.nextInt(16);
                int randomZ = baseZ + random.nextInt(16);

                if (!tryGenerateSurfaceRock(world, new BlockPos(randomX, 0, randomZ))) {
                    failedGenerationCounter++;
                }

            }
            // guarantee a surface rock in the center of the vein
            tryGenerateSurfaceRock(world, gridEntryInfo.getCenterPos(definition));
        }

        // Log if all Surface Rock generation attempts were failed
        if (failedGenerationCounter == stonesCount && world.getWorldType() != WorldType.FLAT) {
            GTLog.logger.debug("Failed to generate surface rocks for vein {} at chunk with position: x: {}, z: {}",
                    definition.getDepositName(), chunkX, chunkZ);
        }
    }

    public void generateSurfaceRock(World world, BlockPos pos) {
        tryGenerateSurfaceRock(world, pos);
    }

    private boolean tryGenerateSurfaceRock(World world, BlockPos pos) {
        BlockPos topBlockPos = findSpawnHeight(world, pos);
        if (topBlockPos.getY() <= 20) { // don't generate below y20
            return false;
        }
        IBlockState targetState = world.getBlockState(topBlockPos);
        Block blockAtPos = targetState.getBlock();

        if (topBlockPos.getY() >= world.provider.getActualHeight()) {
            return false;
        }
        // Checks if the block is a replaceable feature like grass, snow layers, or Air. Liquids are replaceable, so
        // exclude one deep liquid blocks, for looks
        if (!blockAtPos.isReplaceable(world, topBlockPos) || targetState.getMaterial().isLiquid()) {
            return false;
        }

        return setStoneBlock(world, topBlockPos);
    }

    public Material getMaterial() {
        return material;
    }

    public static BlockPos findSpawnHeight(World world, BlockPos pos) {
        Chunk chunk = world.getChunk(pos);
        BlockPos.PooledMutableBlockPos blockpos = BlockPos.PooledMutableBlockPos.retain();
        try {
            blockpos.setPos(pos.getX(), chunk.getTopFilledSegment() + 16, pos.getZ());
            int airBlocks = 0;
            while (blockpos.getY() > 20) {
                blockpos.move(EnumFacing.DOWN);
                IBlockState state = chunk.getBlockState(blockpos);
                if (state.getMaterial() == net.minecraft.block.material.Material.AIR ||
                        state.getMaterial() == net.minecraft.block.material.Material.LEAVES ||
                        state.getMaterial() == net.minecraft.block.material.Material.VINE ||
                        state.getBlock().isFoliage(world, blockpos)) {
                    airBlocks++;
                } else {
                    if (airBlocks >= 10 && state.isSideSolid(world, blockpos, EnumFacing.UP)) {
                        blockpos.move(EnumFacing.UP);
                        break;
                    }
                    airBlocks = 0;
                }
            }
            return blockpos.toImmutable();
        } finally {
            blockpos.release();
        }
    }
}
