package gregtech.common.villager;

import gregtech.api.util.GTLog;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockStoneSlab;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureVillagePieces;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraftforge.fml.common.registry.VillagerRegistry;

import java.util.List;
import java.util.Random;

import static gregtech.common.items.MetaItems.CREDIT_COPPER;

public class VillageEngineersHouse extends StructureVillagePieces.Village {

    public VillageEngineersHouse() {}

    public VillageEngineersHouse(StructureVillagePieces.Start villagePiece, int par2, Random par3Random,
                                 StructureBoundingBox par4StructureBoundingBox, EnumFacing facing) {
        super(villagePiece, par2);
        this.setCoordBaseMode(facing);
        this.boundingBox = par4StructureBoundingBox;
    }

    private int groundLevel = -1;

    @Override
    public boolean addComponentParts(World world, Random rand, StructureBoundingBox box) {
        if (VillageEngineersHouseHelper.shouldAbortOnGroundLevel(groundLevel)) {
            groundLevel = this.getAverageGroundLevel(world, box);
            if (VillageEngineersHouseHelper.shouldAbortOnGroundLevel(groundLevel)) {
                return true;
            }
            boundingBox.offset(0, VillageEngineersHouseHelper.computeVerticalOffset(groundLevel, boundingBox.maxY), 0);
        }

        //Clear Space
        this.fillWithBlocks(world, box, 0, 0, 0, 10, 9, 8, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
        //Cobble
        this.fillWithBlocks(world, box, 1, 0, 1, 9, 0, 8, Blocks.COBBLESTONE.getDefaultState(), Blocks.COBBLESTONE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 6, 0, 1, 9, 0, 2, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);
        //Stair
        this.setBlockState(world, Blocks.STONE_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.NORTH), 4, 0, 0, box);

        //Pillars
        this.fillWithBlocks(world, box, 1, 1, 3, 1, 4, 3, Blocks.LOG.getDefaultState(), Blocks.LOG.getDefaultState(), false);
        this.fillWithBlocks(world, box, 1, 1, 8, 1, 6, 8, Blocks.LOG.getDefaultState(), Blocks.LOG.getDefaultState(), false);
        this.fillWithBlocks(world, box, 9, 1, 3, 9, 6, 3, Blocks.LOG.getDefaultState(), Blocks.LOG.getDefaultState(), false);
        this.fillWithBlocks(world, box, 9, 1, 8, 9, 6, 8, Blocks.LOG.getDefaultState(), Blocks.LOG.getDefaultState(), false);
        this.fillWithBlocks(world, box, 1, 4, 3, 9, 4, 8, Blocks.LOG.getDefaultState(), Blocks.LOG.getDefaultState(), false);
        this.fillWithBlocks(world, box, 6, 5, 3, 6, 7, 3, Blocks.LOG.getDefaultState(), Blocks.LOG.getDefaultState(), false);
        this.fillWithBlocks(world, box, 1, 5, 5, 1, 6, 5, Blocks.LOG.getDefaultState(), Blocks.LOG.getDefaultState(), false);

        this.fillWithBlocks(world, box, 2, 4, 5, 8, 4, 7, Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState(), false);

        //Wool
        this.fillWithBlocks(world, box, 2, 0, 3, 5, 0, 4, Blocks.WOOL.getStateFromMeta(13), Blocks.WOOL.getStateFromMeta(13), false);
        this.fillWithBlocks(world, box, 2, 0, 4, 8, 0, 7, Blocks.WOOL.getStateFromMeta(13), Blocks.WOOL.getStateFromMeta(13), false);
        this.fillWithBlocks(world, box, 6, 4, 4, 8, 4, 4, Blocks.WOOL.getStateFromMeta(13), Blocks.WOOL.getStateFromMeta(13), false);
        this.fillWithBlocks(world, box, 2, 4, 5, 7, 4, 5, Blocks.WOOL.getStateFromMeta(13), Blocks.WOOL.getStateFromMeta(13), false);
        this.fillWithBlocks(world, box, 2, 4, 6, 6, 4, 6, Blocks.WOOL.getStateFromMeta(13), Blocks.WOOL.getStateFromMeta(13), false);
        this.fillWithBlocks(world, box, 2, 4, 7, 4, 4, 7, Blocks.WOOL.getStateFromMeta(13), Blocks.WOOL.getStateFromMeta(13), false);

        //Walls
        //Front
        this.fillWithBlocks(world, box, 2, 1, 3, 8, 3, 3, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.fillWithBlocks(world, box, 7, 5, 3, 8, 6, 3, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.setBlockState(world, Blocks.PLANKS.getDefaultState(), 7, 7, 3, box);
        this.fillWithBlocks(world, box, 6, 5, 4, 6, 7, 4, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.fillWithBlocks(world, box, 2, 5, 5, 5, 6, 5, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.fillWithBlocks(world, box, 3, 7, 5, 5, 7, 5, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.setBlockState(world, Blocks.PLANKS.getDefaultState(), 5, 8, 5, box);
        //Back
        this.fillWithBlocks(world, box, 2, 1, 8, 8, 3, 8, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.fillWithBlocks(world, box, 2, 5, 8, 8, 6, 8, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.fillWithBlocks(world, box, 3, 7, 8, 7, 7, 8, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.setBlockState(world, Blocks.PLANKS.getDefaultState(), 5, 8, 8, box);
        //Left
        this.fillWithBlocks(world, box, 1, 1, 4, 1, 3, 7, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.fillWithBlocks(world, box, 1, 5, 6, 1, 5, 7, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        //Right
        this.fillWithBlocks(world, box, 9, 1, 4, 9, 3, 7, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);
        this.fillWithBlocks(world, box, 9, 5, 4, 9, 6, 7, Blocks.PLANKS.getDefaultState(), Blocks.PLANKS.getDefaultState(), false);

        //Windows
        //Front
        this.setBlockState(world, Blocks.GLASS_PANE.getDefaultState(), 2, 2, 3, box);
        this.setBlockState(world, Blocks.GLASS_PANE.getDefaultState(), 6, 2, 3, box);
        this.setBlockState(world, Blocks.GLASS_PANE.getDefaultState(), 8, 2, 3, box);
        this.fillWithBlocks(world, box, 7, 6, 3, 8, 6, 3, Blocks.GLASS_PANE.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(), false);
        //Back
        this.fillWithBlocks(world, box, 3, 2, 8, 5, 2, 8, Blocks.GLASS_PANE.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 3, 6, 8, 4, 6, 8, Blocks.GLASS_PANE.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 6, 6, 8, 7, 6, 8, Blocks.GLASS_PANE.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(), false);
        //Left
        this.fillWithBlocks(world, box, 1, 2, 5, 1, 2, 6, Blocks.GLASS_PANE.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 1, 6, 6, 1, 6, 7, Blocks.GLASS_PANE.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(), false);
        //Right
        this.fillWithBlocks(world, box, 9, 2, 5, 9, 2, 6, Blocks.GLASS_PANE.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 9, 6, 5, 9, 6, 6, Blocks.GLASS_PANE.getDefaultState(), Blocks.GLASS_PANE.getDefaultState(), false);

        //Fences
        this.fillWithBlocks(world, box, 1, 1, 1, 1, 1, 2, Blocks.OAK_FENCE.getDefaultState(), Blocks.OAK_FENCE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 2, 1, 1, 3, 1, 1, Blocks.OAK_FENCE.getDefaultState(), Blocks.OAK_FENCE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 5, 1, 1, 5, 1, 2, Blocks.OAK_FENCE.getDefaultState(), Blocks.OAK_FENCE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 1, 5, 3, 1, 5, 4, Blocks.OAK_FENCE.getDefaultState(), Blocks.OAK_FENCE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 2, 5, 3, 5, 5, 3, Blocks.OAK_FENCE.getDefaultState(), Blocks.OAK_FENCE.getDefaultState(), false);
        this.fillWithBlocks(world, box, 7, 1, 6, 7, 5, 6, Blocks.OAK_FENCE.getDefaultState(), Blocks.OAK_FENCE.getDefaultState(), false);

        //Doors
        this.generateDoor(world, box, rand, 4, 1, 3, EnumFacing.NORTH, Blocks.OAK_DOOR);
        this.placeDoor(world, box, rand, 3, 5, 5, EnumFacing.NORTH, BlockDoor.EnumHingePosition.LEFT);
        this.placeDoor(world, box, rand, 4, 5, 5, EnumFacing.NORTH, BlockDoor.EnumHingePosition.RIGHT);

        //Lanterns
        this.placeLantern(world, box, 5, 3, 6, 0);
        this.placeLantern(world, box, 5, 7, 6, 0);

        //Stairs
        IBlockState stairs = Blocks.OAK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.NORTH);
        setBlockState(world, stairs, 8, 1, 6, box);
        stairs = stairs.withRotation(Rotation.COUNTERCLOCKWISE_90);
        //		stairMeta = this.getMetadataWithOffset(Blocks.OAK_STAIRS, 1);
        setBlockState(world, Blocks.PLANKS.getDefaultState(), 8, 1, 7, box);
        setBlockState(world, stairs, 7, 2, 7, box);
        setBlockState(world, stairs, 6, 3, 7, box);
        setBlockState(world, stairs, 5, 4, 7, box);

        //Roof
        IBlockState brickSlab = Blocks.STONE_SLAB.getDefaultState().withProperty(BlockStoneSlab.VARIANT, BlockStoneSlab.EnumType.BRICK);
        IBlockState brickSlabInverted = brickSlab.withProperty(BlockSlab.HALF, BlockSlab.EnumBlockHalf.TOP);
        this.fillWithBlocks(world, box, 0, 6, 4, 0, 6, 8, brickSlabInverted, brickSlabInverted, false);
        this.fillWithBlocks(world, box, 1, 7, 4, 1, 7, 8, brickSlab, brickSlab, false);
        this.fillWithBlocks(world, box, 3, 8, 4, 3, 8, 8, brickSlab, brickSlab, false);
        this.fillWithBlocks(world, box, 5, 9, 2, 5, 9, 8, brickSlab, brickSlab, false);
        this.fillWithBlocks(world, box, 7, 8, 2, 7, 8, 8, brickSlab, brickSlab, false);
        this.fillWithBlocks(world, box, 9, 7, 2, 9, 7, 8, brickSlab, brickSlab, false);
        this.fillWithBlocks(world, box, 10, 6, 2, 10, 6, 8, brickSlabInverted, brickSlabInverted, false);

        IBlockState brickStairs = Blocks.BRICK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.EAST);
        this.fillWithBlocks(world, box, 2, 7, 4, 2, 7, 8, brickStairs, brickStairs, false);
        this.fillWithBlocks(world, box, 4, 8, 4, 4, 8, 8, brickStairs, brickStairs, false);
        brickStairs = brickStairs.withRotation(Rotation.CLOCKWISE_180);
        this.fillWithBlocks(world, box, 6, 8, 2, 6, 8, 8, brickStairs, brickStairs, false);
        this.fillWithBlocks(world, box, 8, 7, 2, 8, 7, 8, brickStairs, brickStairs, false);

        this.fillWithBlocks(world, box, 2, 7, 5, 2, 8, 5, Blocks.BRICK_BLOCK.getDefaultState(), Blocks.BRICK_BLOCK.getDefaultState(), false);
        this.fillWithBlocks(world, box, 7, 8, 4, 7, 9, 4, Blocks.BRICK_BLOCK.getDefaultState(), Blocks.BRICK_BLOCK.getDefaultState(), false);


        //Details
        this.placeCrate(world, box, rand, VillageEngineersHouseHelper.CRATE_1_X, VillageEngineersHouseHelper.CRATE_1_Y,
                VillageEngineersHouseHelper.CRATE_1_Z);
        this.placeCrate(world, box, rand, VillageEngineersHouseHelper.CRATE_2_X, VillageEngineersHouseHelper.CRATE_2_Y,
                VillageEngineersHouseHelper.CRATE_2_Z);
        this.placeCrate(world, box, rand, VillageEngineersHouseHelper.CRATE_3_X, VillageEngineersHouseHelper.CRATE_3_Y,
                VillageEngineersHouseHelper.CRATE_3_Z);
        EnumFacing itemFrameFacing = VillageEngineersHouseHelper.resolveItemFrameFacing(getCoordBaseMode());
        if (itemFrameFacing != null) {
            this.placeItemframe(rand, world, VillageEngineersHouseHelper.ITEM_FRAME_X,
                    VillageEngineersHouseHelper.ITEM_FRAME_Y, VillageEngineersHouseHelper.ITEM_FRAME_Z,
                    itemFrameFacing, CREDIT_COPPER.getStackForm());
        } else {
            GTLog.logger.error("Skipping village engineer's house item frame placement due to null coordBaseMode");
        }

        for (int zz = 0; zz <= VillageEngineersHouseHelper.CLEAR_MAX_Z; zz++) {
            for (int xx = 0; xx <= VillageEngineersHouseHelper.CLEAR_MAX_X; xx++) {
                this.clearCurrentPositionBlocksUpwards(world, xx, VillageEngineersHouseHelper.HOUSE_HEIGHT, zz, box);
                this.replaceAirAndLiquidDownwards(world, Blocks.COBBLESTONE.getDefaultState(), xx, -1, zz, box);
            }
        }

        this.spawnVillagers(world, box, VillageEngineersHouseHelper.VILLAGER_SPAWN_X,
                VillageEngineersHouseHelper.VILLAGER_SPAWN_Y, VillageEngineersHouseHelper.VILLAGER_SPAWN_Z,
                VillageEngineersHouseHelper.VILLAGER_COUNT);
        return true;
    }

    protected boolean placeCrate(World world, StructureBoundingBox box, Random rand, int x, int y, int z) {
        int i1 = this.getXWithOffset(x, z);
        int j1 = this.getYWithOffset(y);
        int k1 = this.getZWithOffset(x, z);
        BlockPos pos = new BlockPos(i1, j1, k1);
        boolean insideBox = box.isVecInside(pos);
        if (insideBox && VillageEngineersHouseHelper.shouldPlaceCrate(true,
                world.getBlockState(pos) == Blocks.CHEST.getStateFromMeta(0))) {
            world.setBlockState(pos, Blocks.CHEST.getDefaultState(), 2);
            TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof TileEntityChest) {
                ((TileEntityChest) tile).setLootTable(LootTableList.CHESTS_VILLAGE_BLACKSMITH, rand.nextLong());
            }
            return true;
        }
        return false;
    }

    protected void placeDoor(World worldIn, StructureBoundingBox boundingBoxIn, Random rand, int x, int y, int z,
                             EnumFacing facing, BlockDoor.EnumHingePosition hinge) {
        this.setBlockState(worldIn, Blocks.OAK_DOOR.getDefaultState().withProperty(BlockDoor.FACING, facing)
                .withProperty(BlockDoor.HINGE, hinge), x, y, z, boundingBoxIn);
        this.setBlockState(worldIn, Blocks.OAK_DOOR.getDefaultState().withProperty(BlockDoor.FACING, facing)
                .withProperty(BlockDoor.HALF, BlockDoor.EnumDoorHalf.UPPER).withProperty(BlockDoor.HINGE, hinge),
                x, y + 1, z, boundingBoxIn);
    }

    protected boolean placeLantern(World world, StructureBoundingBox box, int x, int y, int z, int facing) {
        int i1 = this.getXWithOffset(x, z);
        int j1 = this.getYWithOffset(y);
        int k1 = this.getZWithOffset(x, z);
        BlockPos pos = new BlockPos(i1, j1, k1);
        return box.isVecInside(pos);
    }

    public void placeItemframe(Random random, World world, int x, int y, int z, EnumFacing side, ItemStack stack) {
        int i1 = this.getXWithOffset(x, z);
        int j1 = this.getYWithOffset(y);
        int k1 = this.getZWithOffset(x, z);

        EntityItemFrame e = new EntityItemFrame(world, new BlockPos(i1, j1, k1), side);
        e.setDisplayedItem(stack);
        if (e.onValidSurface()) {
            boolean noExisting = world.getEntitiesWithinAABB(EntityHanging.class,
                    VillageEngineersHouseHelper.createItemFrameCheckBox(i1, j1, k1)).isEmpty();
            if (VillageEngineersHouseHelper.shouldSpawnItemFrame(true, noExisting, world.isRemote)) {
                world.spawnEntity(e);
            }
        }
    }

    @Override
    protected VillagerRegistry.VillagerProfession chooseForgeProfession(int count,
                                                                        VillagerRegistry.VillagerProfession prof) {
        return VillagerHandler.FOLK_SCIENTIST_PROFESSION;
    }

    public static class VillageManager implements VillagerRegistry.IVillageCreationHandler {

        @Override
        public StructureVillagePieces.Village buildComponent(StructureVillagePieces.PieceWeight villagePiece,
                                                             StructureVillagePieces.Start startPiece,
                                                             List<StructureComponent> pieces, Random random, int p1,
                                                             int p2, int p3, EnumFacing facing, int p5) {
            StructureBoundingBox box = VillageEngineersHouseHelper.createComponentBoundingBox(p1, p2, p3, facing);
            boolean deepEnough = canVillageGoDeeper(box);
            boolean intersects = deepEnough && StructureComponent.findIntersecting(pieces, box) != null;
            return VillageEngineersHouseHelper.canBuildComponent(deepEnough, intersects) ?
                    new VillageEngineersHouse(startPiece, p5, random, box, facing) : null;
        }

        @Override
        public StructureVillagePieces.PieceWeight getVillagePieceWeight(Random random, int i) {
            return new StructureVillagePieces.PieceWeight(VillageEngineersHouse.class,
                    VillageEngineersHouseHelper.PIECE_WEIGHT, VillageEngineersHouseHelper.rollPieceLimit(random, i));
        }

        @Override
        public Class<?> getComponentClass() {
            return VillageEngineersHouse.class;
        }
    }
}
