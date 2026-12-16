package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.util.ItemContainerSwitchShim;
import gregtech.api.util.virtualregistry.EntryTypes;
import gregtech.api.util.virtualregistry.VirtualEnderRegistry;
import gregtech.api.util.virtualregistry.VirtualEntry;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverConveyor;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.covers.ender.CoverEnderItemLink;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityBuffer;
import gregtech.common.pipelike.itempipe.BlockItemPipe;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
import gregtech.common.pipelike.itempipe.net.ItemPipeNet;
import gregtech.common.pipelike.itempipe.net.ItemRoutePath;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class EnderItemLinkConservationGameTests {

    private static final int PIPE_LEN = 3;
    private static final BlockPos BASE = new BlockPos(4, 1, 5);
    private static final ResourceLocation LINK_ID = new ResourceLocation("gregtech", "ender_item_link");
    private static final UUID PLACER = new UUID(0L, 9200L);

    private EnderItemLinkConservationGameTests() {}

    @GTGameTest(batch = "world.ender_item_link_conservation", timeoutTicks = 120)
    public static void dualFacedSameChestExportConservesRemainder(GTGameTestHelper test) {
        runSingleChestCase(test, 0x9B000001, true, 4, 4, true, "DualFaceEnderExport");
    }

    @GTGameTest(batch = "world.ender_item_link_conservation", timeoutTicks = 100)
    public static void singleFaceRoomForFourControl(GTGameTestHelper test) {
        runSingleChestCase(test, 0x9B000002, false, 4, 4, false, "SingleFaceEnderControl");
    }

    @GTGameTest(batch = "world.ender_item_link_conservation", timeoutTicks = 100)
    public static void twoDistinctChestsControlReceivesAllEight(GTGameTestHelper test) {
        int freq = 0x9B000003;
        TileEntityChest chestA = placeChestWithStickRoom(test, BASE.east(PIPE_LEN + 1), 4);
        TileEntityChest chestB = placeChestWithStickRoom(test, BASE.east(PIPE_LEN).south(), 4);
        Rig rig = placePipeWithEnderLink(test, BASE, freq, false, true);
        int groundBefore = countGroundEntities(test);
        boolean[] done = new boolean[1];
        test.runAtTick(2, () -> {
            verifyRoutes(test, rig.entryPipe, 2, false, null, "TwoChestsEnderControl");
            rig.channel.insertItem(0, new ItemStack(Items.STICK, 8), false);
            rig.cover.setWorkingEnabled(true);
        });
        test.runAtTick(30, () -> {
            test.assertEquals(64, chestA.getStackInSlot(0).getCount(), "TwoChests: chest A accepts 4");
            test.assertEquals(64, chestB.getStackInSlot(0).getCount(), "TwoChests: chest B accepts 4");
            test.assertEquals(0, countItem(rig.channel, Items.STICK), "TwoChests: channel empties 8");
            test.assertEquals(groundBefore, countGroundEntities(test), "TwoChests: no ground drops");
            finishRig(rig, freq, done);
        });
        test.succeedWhen(() -> done[0]);
    }

    @GTGameTest(batch = "world.ender_item_link_conservation", timeoutTicks = 100)
    public static void fullChestRefusalConservesAllEight(GTGameTestHelper test) {
        runSingleChestCase(test, 0x9B000004, true, 0, 8, false, "FullChestEnderControl");
    }

    @GTGameTest(batch = "world.ender_item_link_conservation", timeoutTicks = 100)
    public static void activeVoidingCoverControlVoidsAllEight(GTGameTestHelper test) {
        int freq = 0x9B000005;
        BlockPos bufferPos = BASE.east(PIPE_LEN + 1);
        MetaTileEntityBuffer buffer = test.placeMTE(bufferPos, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        CoverDefinition voidDef = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_voiding"));
        buffer.addCover(EnumFacing.WEST, (CoverItemVoiding) voidDef.createCover(buffer, EnumFacing.WEST));
        Rig rig = placePipeWithEnderLink(test, BASE, freq, false, false);
        int groundBefore = countGroundEntities(test);
        boolean[] done = new boolean[1];
        test.runAtTick(2, () -> {
            verifyRoutes(test, rig.entryPipe, 1, true, bufferPos, "VoidingEnderControl");
            rig.channel.insertItem(0, new ItemStack(Items.STICK, 8), false);
            rig.cover.setWorkingEnabled(true);
        });
        test.runAtTick(30, () -> {
            test.assertEquals(0, countItem(rig.channel, Items.STICK), "Voiding: channel voids all 8");
            test.assertEquals(0, countItem(buffer.getItemInventory(), Items.STICK), "Voiding: 0 stored");
            test.assertEquals(groundBefore, countGroundEntities(test), "Voiding: no ground drops");
            finishRig(rig, freq, done);
        });
        test.succeedWhen(() -> done[0]);
    }

    private static void runSingleChestCase(GTGameTestHelper test, int freq, boolean dualFace, int freeSticks,
                                           int expectedChannel, boolean verifyPersistence, String label) {
        BlockPos chestPos = BASE.east(PIPE_LEN + 1);
        TileEntityChest chest = placeChestWithStickRoom(test, chestPos, freeSticks);
        Rig rig = placePipeWithEnderLink(test, BASE, freq, dualFace, false);
        int groundBefore = countGroundEntities(test);
        boolean[] done = new boolean[1];
        test.runAtTick(2, () -> {
            verifyRoutes(test, rig.entryPipe, dualFace ? 2 : 1, true, chestPos, label);
            rig.channel.insertItem(0, new ItemStack(Items.STICK, 8), false);
            rig.cover.setWorkingEnabled(true);
        });
        test.runAtTick(30, () -> {
            test.assertEquals(64, chest.getStackInSlot(0).getCount(), label + ": chest must hold 64");
            test.assertEquals(expectedChannel, countItem(rig.channel, Items.STICK), label + ": channel count");
            test.assertEquals(groundBefore, countGroundEntities(test), label + ": no ground drops");
            if (!verifyPersistence) finishRig(rig, freq, done);
        });
        if (verifyPersistence) {
            test.runAtTick(60, () -> {
                IItemHandler persisted = VirtualEnderRegistry.getEntry(null, EntryTypes.ENDER_ITEM, channelKey(freq));
                test.assertEquals(64, chest.getStackInSlot(0).getCount(), label + ": chest stays 64");
                test.assertEquals(expectedChannel, countItem(persisted, Items.STICK), label + ": channel persists");
                test.assertEquals(groundBefore, countGroundEntities(test), label + ": no late drops");
                finishRig(rig, freq, done);
            });
        }
        test.succeedWhen(() -> done[0]);
    }

    private static Rig placePipeWithEnderLink(GTGameTestHelper test, BlockPos origin, int freq, boolean dualFace,
                                              boolean secondSouthChest) {
        removeChannel(freq);
        BlockItemPipe blk = MetaBlocks.ITEM_PIPES.get(GTValues.MODID)[ItemPipeType.HUGE.ordinal()];
        Material mat = blk.getEnabledMaterials().contains(Materials.Platinum)
                ? Materials.Platinum : blk.getEnabledMaterials().iterator().next();
        TileEntityItemPipe[] chain = new TileEntityItemPipe[PIPE_LEN];
        for (int i = 0; i < PIPE_LEN; i++) chain[i] = placePipe(test, origin.east(i + 1), blk, mat);
        TileEntityItemPipe up = dualFace ? placePipe(test, origin.east(PIPE_LEN).up(), blk, mat) : null;
        TileEntityItemPipe top = dualFace ? placePipe(test, origin.east(PIPE_LEN + 1).up(), blk, mat) : null;
        for (int i = 0; i < PIPE_LEN; i++) {
            chain[i].setConnection(EnumFacing.WEST, true, false);
            chain[i].setConnection(EnumFacing.EAST, true, false);
        }
        if (dualFace) {
            connect(chain[PIPE_LEN - 1], EnumFacing.UP);
            connect(up, EnumFacing.DOWN); connect(up, EnumFacing.EAST);
            connect(top, EnumFacing.WEST); connect(top, EnumFacing.DOWN);
        }
        if (secondSouthChest) connect(chain[PIPE_LEN - 1], EnumFacing.SOUTH);
        chain[0].getUpdatePacket();
        CoverDefinition def = CoverDefinition.getCoverById(LINK_ID);
        chain[0].getCoverableImplementation().addCover(EnumFacing.WEST,
                def.createCover(chain[0].getCoverableImplementation(), EnumFacing.WEST));
        TileEntityItemPipe tickingPipe = (TileEntityItemPipe) test.tile(origin.east(1));
        CoverEnderItemLink active = (CoverEnderItemLink) tickingPipe.getCoverableImplementation()
                .getCoverAtSide(EnumFacing.WEST);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("ConveyorMode", CoverConveyor.ConveyorMode.EXPORT.ordinal());
        tag.setTag("Filter", new NBTTagCompound());
        tag.setBoolean("WorkingAllowed", false); tag.setBoolean("IOAllowed", true); tag.setBoolean("Private", false);
        tag.setString("PlacedUUID", PLACER.toString()); tag.setInteger("Frequency", freq);
        active.readFromNBT(tag);
        return new Rig(tickingPipe, active,
                VirtualEnderRegistry.getOrCreateEntry(null, EntryTypes.ENDER_ITEM, channelKey(freq)));
    }

    private static void connect(TileEntityItemPipe pipe, EnumFacing side) { pipe.setConnection(side, true, false); }

    private static TileEntityItemPipe placePipe(GTGameTestHelper test, BlockPos pos, BlockItemPipe blk, Material mat) {
        test.setBlock(pos, blk.getDefaultState());
        TileEntityItemPipe pipe = (TileEntityItemPipe) test.tile(pos);
        pipe.setPipeData(blk, ItemPipeType.HUGE, mat);
        return pipe;
    }

    private static TileEntityChest placeChestWithStickRoom(GTGameTestHelper test, BlockPos pos, int freeSticks) {
        test.setBlock(pos, Blocks.CHEST.getDefaultState());
        TileEntityChest chest = (TileEntityChest) test.tile(pos);
        for (int i = 1; i < 27; i++) chest.setInventorySlotContents(i, new ItemStack(Blocks.COBBLESTONE, 64));
        chest.setInventorySlotContents(0, new ItemStack(Items.STICK, 64 - freeSticks));
        return chest;
    }

    private static void verifyRoutes(GTGameTestHelper test, TileEntityItemPipe pipe, int expectedRoutes,
                                     boolean sameTarget, BlockPos expectedRel, String label) {
        test.assertTrue(pipe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST)
                instanceof ItemContainerSwitchShim, label + ": expected linkedShim");
        test.assertTrue(pipe.getCapabilityInternal(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST)
                instanceof ItemNetHandler, label + ": expected ItemNetHandler");
        ItemPipeNet net = pipe.getItemPipeNet();
        test.assertTrue(net != null, label + ": missing ItemPipeNet");
        List<ItemRoutePath> routes = net.getNetData(pipe.getPipePos(), EnumFacing.WEST);
        test.assertEquals(expectedRoutes, routes.size(), label + ": route count mismatch");
        Set<BlockPos> dests = new HashSet<>();
        BlockPos expectedAbs = expectedRel == null ? null : test.absolute(expectedRel);
        for (ItemRoutePath r : routes) {
            BlockPos dest = r.getTargetPipePos().offset(r.getTargetFacing());
            dests.add(dest);
            if (expectedAbs != null) test.assertEquals(expectedAbs, dest, label + ": destination mismatch");
        }
        test.assertEquals(sameTarget ? 1 : expectedRoutes, dests.size(), label + ": distinct destination mismatch");
    }

    private static void finishRig(Rig rig, int freq, boolean[] done) { rig.cover.setWorkingEnabled(false); removeChannel(freq); done[0] = true; }
    private static String channelKey(int freq) { return "EILink#" + VirtualEntry.formatColor(freq); }
    private static void removeChannel(int freq) {
        VirtualEnderRegistry.tryDeleteEntry(null, EntryTypes.ENDER_ITEM, channelKey(freq), e -> true);
    }

    private static int countItem(IItemHandler h, Item item) {
        int total = 0;
        for (int i = 0; i < h.getSlots(); i++) {
            ItemStack s = h.getStackInSlot(i);
            if (!s.isEmpty() && s.getItem() == item) total += s.getCount();
        }
        return total;
    }

    private static int countGroundEntities(GTGameTestHelper test) {
        AxisAlignedBB box = new AxisAlignedBB(test.origin(), test.origin().add(32, 32, 32));
        int total = 0;
        for (EntityItem e : test.world().getEntitiesWithinAABB(EntityItem.class, box)) {
            if (!e.isDead && !e.getItem().isEmpty()) total += e.getItem().getCount();
        }
        return total;
    }

    private static final class Rig {
        final TileEntityItemPipe entryPipe; final CoverEnderItemLink cover; final IItemHandler channel;
        Rig(TileEntityItemPipe p, CoverEnderItemLink c, IItemHandler ch) { entryPipe = p; cover = c; channel = ch; }
    }
}
