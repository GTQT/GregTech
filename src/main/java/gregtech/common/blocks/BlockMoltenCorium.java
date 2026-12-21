package gregtech.common.blocks;

import gregtech.api.GTValues;
import gregtech.api.fluids.GTFluidBlock;
import gregtech.api.fluids.GTFluidMaterial;
import gregtech.api.fluids.GTFluidRegistration;
import gregtech.api.unification.material.Material;
import gregtech.api.util.GTUtility;

import net.minecraft.block.material.MaterialLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fluids.Fluid;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Random;

import static gregtech.api.unification.material.Materials.Corium;

public class BlockMoltenCorium extends GTFluidBlock {

    public BlockMoltenCorium(@NotNull Fluid fluid, @NotNull MaterialLiquid material, @NotNull Material gtMaterial) {
        super(fluid, material, gtMaterial);
    }

    @Nullable
    public static BlockMoltenCorium register() {
        if (Corium == null || Corium.getFluid() == null) {
            return null; // Material not yet initialized, skip
        }
        Fluid fluid = Corium.getFluid();
        MaterialLiquid liquidMaterial = new GTFluidMaterial(GTUtility.getMapColor(fluid.getColor()), false);
        BlockMoltenCorium block = new BlockMoltenCorium(fluid, liquidMaterial, Corium);

        block.setDensity(fluid.getDensity());
        block.setTemperature(fluid.getTemperature());
        block.setMaxScaledLight(fluid.getLuminosity());
        block.setTickRate(BlockMoltenCoriumHelper.computeTickRate(fluid.getViscosity()));

        block.setRenderLayer(BlockRenderLayer.SOLID);
        block.setLightOpacity(255);
        block.setRegistryName(GTValues.MODID, BlockMoltenCoriumHelper.buildFluidRegistryPath(fluid.getName()));

        GTFluidRegistration.INSTANCE.registerFluidBlock(block);
        fluid.setBlock(block);
        return block;
    }

    @Nullable
    @Override
    public Boolean isEntityInsideMaterial(@NotNull IBlockAccess world,
                                          @NotNull BlockPos blockpos,
                                          @NotNull IBlockState iblockstate,
                                          @NotNull Entity entity,
                                          double yToTest,
                                          @NotNull net.minecraft.block.material.Material materialIn,
                                          boolean testingHead) {
        return BlockMoltenCoriumHelper.isEntityInsideLava(materialIn == net.minecraft.block.material.Material.LAVA);
    }

    @Override
    public boolean isBurning(@NotNull IBlockAccess world, @NotNull BlockPos pos) {
        return true;
    }

    // Copied from BlockStaticLiquid.
    @Override
    public void updateTick(@NotNull World worldIn, @NotNull BlockPos pos, @NotNull IBlockState state,
                           @NotNull Random rand) {
        super.updateTick(worldIn, pos, state, rand);
        if (worldIn.getGameRules().getBoolean("doFireTick")) {
            BlockMoltenCoriumHelper.spreadFire(new WorldFireAdapter(worldIn), pos.getX(), pos.getY(), pos.getZ(), rand);
        }
    }

    protected boolean isSurroundingBlockFlammable(World worldIn, BlockPos pos) {
        return BlockMoltenCoriumHelper.isSurroundingFlammable(
                new WorldFireAdapter(worldIn), pos.getX(), pos.getY(), pos.getZ());
    }

    private static final class WorldFireAdapter implements BlockMoltenCoriumHelper.CoriumFireWorld {

        private final World world;

        private WorldFireAdapter(World world) {
            this.world = world;
        }

        @Override
        public int getWorldHeight() {
            return world.getHeight();
        }

        @Override
        public boolean isBlockLoaded(int x, int y, int z) {
            return world.isBlockLoaded(new BlockPos(x, y, z));
        }

        @Override
        public int classifyBlock(int x, int y, int z) {
            BlockPos pos = new BlockPos(x, y, z);
            IBlockState blockState = world.getBlockState(pos);
            if (blockState.getBlock().isAir(blockState, world, pos)) {
                return BlockMoltenCoriumHelper.BLOCK_AIR;
            }
            return blockState.getMaterial().blocksMovement() ?
                    BlockMoltenCoriumHelper.BLOCK_SOLID : BlockMoltenCoriumHelper.BLOCK_NON_BLOCKING;
        }

        @Override
        public boolean isAirBlock(int x, int y, int z) {
            return world.isAirBlock(new BlockPos(x, y, z));
        }

        @Override
        public boolean isMaterialFlammable(int x, int y, int z) {
            return world.getBlockState(new BlockPos(x, y, z)).getMaterial().getCanBurn();
        }

        @Override
        public void ignite(int targetX, int targetY, int targetZ, int sourceX, int sourceY, int sourceZ) {
            BlockPos target = new BlockPos(targetX, targetY, targetZ);
            BlockPos source = new BlockPos(sourceX, sourceY, sourceZ);
            world.setBlockState(target, ForgeEventFactory.fireFluidPlaceBlockEvent(
                    world, target, source, Blocks.FIRE.getDefaultState()));
        }
    }
}
