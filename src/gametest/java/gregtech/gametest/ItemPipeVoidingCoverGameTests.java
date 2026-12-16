package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityBuffer;
import gregtech.common.pipelike.itempipe.BlockItemPipe;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
import gregtech.common.pipelike.itempipe.net.ItemPipeNet;
import gregtech.common.pipelike.itempipe.net.ItemRoutePath;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.block.BlockHopper;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.List;

public final class ItemPipeVoidingCoverGameTests {

    private static final int PIPE_CHAIN_LENGTH = 7;
    private static final int LD_SHAFT_HEIGHT = 52;

    private ItemPipeVoidingCoverGameTests() {}

    @GTGameTest(batch = "world.item_pipe_voiding", timeoutTicks = 200)
    public static void vanillaHopperVoidsThroughOrdinaryItemPipe(GTGameTestHelper test) {
        BlockPos hopperBase = new BlockPos(3, 1, 5);
        test.setBlock(hopperBase, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.EAST));
        BlockPos remotePos = hopperBase.east(PIPE_CHAIN_LENGTH + 1);
        MetaTileEntityBuffer remoteBuffer = placeVoidingBuffer(test, remotePos, EnumFacing.WEST);
        TileEntityItemPipe entryPipe = placePipeChain(test, hopperBase, EnumFacing.EAST);
        TileEntityHopper hopper = (TileEntityHopper) test.tile(hopperBase);
        int groundBefore = countGroundEntities(test, 32);
        boolean[] seeded = new boolean[1];

        test.runAtTick(2, () -> {
            verifyPipeRoute(test, entryPipe, EnumFacing.WEST, remotePos);
            hopper.setInventorySlotContents(0, new ItemStack(Items.GOLD_INGOT, 1));
            seeded[0] = true;
        });

        test.succeedWhen(() -> {
            if (!seeded[0] || !hopper.getStackInSlot(0).isEmpty()) return false;
            test.assertEquals(0, countByItem(remoteBuffer.getExportItems(), Items.GOLD_INGOT),
                    "Vanilla hopper push through ordinary item pipe into remote CoverItemVoiding must void without storing");
            test.assertEquals(groundBefore, countGroundEntities(test, 32),
                    "Unexpected ground drop during ordinary item pipe voiding");
            return true;
        });
    }

    @GTGameTest(batch = "world.item_pipe_voiding", timeoutTicks = 200)
    public static void vanillaHopperVoidsThroughLongDistanceItemPipe(GTGameTestHelper test) {
        BlockPos hopperPos = new BlockPos(10, 1, 10);
        MetaTileEntityBuffer sink = placeLongDistanceVoidingSink(test, hopperPos);
        test.setBlock(hopperPos, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.EAST));
        TileEntityHopper hopper = (TileEntityHopper) test.tile(hopperPos);
        int groundBefore = countGroundEntities(test, 80);
        hopper.setInventorySlotContents(0, new ItemStack(Items.GOLD_INGOT, 1));

        test.succeedWhen(() -> {
            if (!hopper.getStackInSlot(0).isEmpty()) return false;
            test.assertEquals(0, countByItem(sink.getExportItems(), Items.GOLD_INGOT),
                    "Hopper push into LD void sink must void without storing in remote buffer");
            test.assertEquals(groundBefore, countGroundEntities(test, 80),
                    "Unexpected ground drop during long-distance pipe voiding");
            return true;
        });
    }

    private static MetaTileEntityBuffer placeVoidingBuffer(GTGameTestHelper test, BlockPos pos, EnumFacing coverSide) {
        MetaTileEntityBuffer buffer = test.placeMTE(pos, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        attachVoidCover(buffer, coverSide);
        return buffer;
    }

    private static void attachVoidCover(MetaTileEntity target, EnumFacing side) {
        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_voiding"));
        CoverItemVoiding cover = (CoverItemVoiding) def.createCover(target, side);
        target.addCover(side, cover);
    }

    private static TileEntityItemPipe placePipeChain(GTGameTestHelper test, BlockPos origin, EnumFacing direction) {
        BlockItemPipe pipeBlock = MetaBlocks.ITEM_PIPES.get(GTValues.MODID)[ItemPipeType.HUGE.ordinal()];
        Material material = pipeBlock.getEnabledMaterials().contains(Materials.Platinum)
                ? Materials.Platinum
                : pipeBlock.getEnabledMaterials().iterator().next();
        EnumFacing back = direction.getOpposite();
        TileEntityItemPipe[] chain = new TileEntityItemPipe[PIPE_CHAIN_LENGTH];
        for (int i = 0; i < PIPE_CHAIN_LENGTH; i++) {
            BlockPos pos = origin.offset(direction, i + 1);
            test.setBlock(pos, pipeBlock.getDefaultState());
            TileEntityItemPipe pipe = (TileEntityItemPipe) test.tile(pos);
            pipe.setPipeData(pipeBlock, ItemPipeType.HUGE, material);
            chain[i] = pipe;
        }
        for (TileEntityItemPipe pipe : chain) {
            pipe.setConnection(back, true, false);
            pipe.setConnection(direction, true, false);
        }
        return chain[0];
    }

    private static void verifyPipeRoute(GTGameTestHelper test, TileEntityItemPipe entryPipe, EnumFacing entryFace,
                                        BlockPos expectedRemoteRelPos) {
        test.assertTrue(entryPipe.isConnected(entryFace), "Entry pipe face must be connected");
        test.assertTrue(!entryPipe.isFaceBlocked(entryFace), "Entry pipe face must not be blocked");
        test.assertTrue(entryPipe.getNodeData().getTransferRate() >= 1.0f, "Pipe transfer rate too low");
        IItemHandler cap = entryPipe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, entryFace);
        test.assertTrue(cap instanceof ItemNetHandler, "Entry pipe capability must be ItemNetHandler");
        ItemPipeNet net = entryPipe.getItemPipeNet();
        test.assertTrue(net != null && ((ItemNetHandler) cap).getNet() == net, "ItemPipeNet not bound");
        List<ItemRoutePath> routes = net.getNetData(entryPipe.getPipePos(), entryFace);
        test.assertEquals(1, routes.size(), "Unexpected ItemPipeNet route count");
        BlockPos dest = routes.get(0).getTargetPipePos().offset(routes.get(0).getTargetFacing());
        test.assertEquals(test.absolute(expectedRemoteRelPos), dest, "ItemRoutePath destination mismatch");
    }

    private static MetaTileEntityBuffer placeLongDistanceVoidingSink(GTGameTestHelper test, BlockPos originPos) {
        BlockPos inputRel = originPos.east();
        BlockPos localPipeRel = originPos.east(2);
        BlockPos shaftBaseRel = originPos.east(3);
        BlockPos outputRel = shaftBaseRel.up(LD_SHAFT_HEIGHT);
        IBlockState pipeState = MetaBlocks.LD_ITEM_PIPE.getDefaultState();
        placeLdPipeBlock(test, localPipeRel, pipeState);
        for (int dy = 0; dy < LD_SHAFT_HEIGHT; dy++) {
            placeLdPipeBlock(test, shaftBaseRel.up(dy), pipeState);
        }
        MetaTileEntityLDItemEndpoint input = test.placeMTE(inputRel, MetaTileEntities.LONG_DIST_ITEM_ENDPOINT,
                EnumFacing.WEST);
        MetaTileEntityLDItemEndpoint output = test.placeMTE(outputRel, MetaTileEntities.LONG_DIST_ITEM_ENDPOINT,
                EnumFacing.DOWN);
        MetaTileEntityBuffer sink = placeVoidingBuffer(test, outputRel.up(), EnumFacing.DOWN);
        test.assertTrue(input.isEndpointOnline() && input.getLink() == output,
                "Long-distance item pipe endpoints failed to link");
        return sink;
    }

    private static void placeLdPipeBlock(GTGameTestHelper test, BlockPos relative, IBlockState pipeState) {
        test.setBlock(relative, pipeState);
        MetaBlocks.LD_ITEM_PIPE.onBlockPlacedBy(test.world(), test.absolute(relative), pipeState,
                FakePlayerFactory.getMinecraft(test.world()), new ItemStack(MetaBlocks.LD_ITEM_PIPE));
    }

    private static int countByItem(IItemHandler handler, Item target) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty() && s.getItem() == target) total += s.getCount();
        }
        return total;
    }

    private static int countGroundEntities(GTGameTestHelper test, int height) {
        AxisAlignedBB box = new AxisAlignedBB(test.origin(), test.origin().add(32, height, 32));
        int total = 0;
        for (EntityItem entity : test.world().getEntitiesWithinAABB(EntityItem.class, box)) {
            if (!entity.isDead && !entity.getItem().isEmpty()) total += entity.getItem().getCount();
        }
        return total;
    }
}
