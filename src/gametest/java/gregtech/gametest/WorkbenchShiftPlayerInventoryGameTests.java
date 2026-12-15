package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.mui.factory.CoverGuiFactory;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.util.GTLog;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityBuffer;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.common.mui.widget.workbench.CraftingOutputSlot;
import gregtech.common.pipelike.itempipe.BlockItemPipe;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
import gregtech.common.pipelike.itempipe.net.ItemPipeNet;
import gregtech.common.pipelike.itempipe.net.ItemRoutePath;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.RecipesMapExtending;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapData;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.AbstractUIFactory;
import com.cleanroommc.modularui.factory.GuiManager;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class WorkbenchShiftPlayerInventoryGameTests {

    private static final BlockPos BENCH = new BlockPos(8, 1, 8);
    private static final int OPEN_GUI_PACKET = 3;
    private static final int PIPE_CHAIN_LENGTH = 7;

    private WorkbenchShiftPlayerInventoryGameTests() {}

    @GTGameTest(batch = "world.workbench")
    public static void gt74A_workbenchShiftCraftLandsInPlayerHotbarSlot0WhenInternalFull(GTGameTestHelper test)
            throws IOException {
        run74A(test, false, "74-A-workbench");
    }

    @GTGameTest(batch = "world.workbench")
    public static void gt74A_coverShiftCraftLandsInPlayerHotbarSlot0WhenInternalFull(GTGameTestHelper test)
            throws IOException {
        run74A(test, true, "74-A-cover");
    }

    private static void run74A(GTGameTestHelper test, boolean useCover, String label) throws IOException {
        IWorkbenchHolder holder = placeHolder(test, BENCH, useCover);
        setupStickGrid(holder);
        fillAllWithStone(holder.getInternalInventory());
        holder.getInternalInventory().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 3));

        int groundBefore = countGroundDrops(test);
        withHolderUI(test, BENCH, useCover, (player, output, id, channel) -> {
            fillPlayerMainWithStoneExcept(player, 0);
            player.openContainer.detectAndSendChanges();
            ItemStack preview = output.getIngredient().copy();
            test.assertEquals(Items.STICK, preview.getItem(), label + ": expected stick preview");
            int perCraft = preview.getCount();
            test.assertEquals(2, perCraft, label + ": expected 2 sticks per plank-only craft");

            clickOutput(output, id, player.connection, true);

            ItemStack slot0 = player.inventory.getStackInSlot(0);
            ItemStack planksLeft = holder.getInternalInventory().getStackInSlot(0);
            GTLog.logger.info(
                    "[GT74 {}] crafted={}, planksLeft={}, playerSlot0={}, cursor={}, ground={}",
                    label, holder.getItemsCrafted(), planksLeft, slot0, player.inventory.getItemStack(),
                    countGroundDrops(test) - groundBefore);

            test.assertEquals(perCraft, holder.getItemsCrafted(), label + ": expected 1 stick craft");
            test.assertEquals(Item.getItemFromBlock(Blocks.PLANKS), planksLeft.getItem(),
                    label + ": internal slot 0 must keep remaining plank");
            test.assertEquals(1, planksLeft.getCount(), label + ": internal slot 0 must stay occupied with 1 plank");
            test.assertEquals(Items.STICK, slot0.getItem(), label + ": sticks must land in player hotbar slot 0");
            test.assertEquals(perCraft, slot0.getCount(), label + ": expected sticks in player hotbar slot 0");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), label + ": cursor must remain empty");
            test.assertEquals(groundBefore, countGroundDrops(test), label + ": expected 0 ground drops");
            assertArmorAndOffhandEmpty(test, player, label);

            holder.getInternalInventory().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 3));
            clickOutput(output, id, player.connection, true);

            ItemStack slot0AfterSecond = player.inventory.getStackInSlot(0);
            test.assertEquals(perCraft * 2, holder.getItemsCrafted(),
                    label + ": second shift click in same session must craft");
            test.assertEquals(Items.STICK, slot0AfterSecond.getItem(),
                    label + ": second click must keep sticks in hotbar slot 0");
            test.assertEquals(perCraft * 2, slot0AfterSecond.getCount(),
                    label + ": second click must merge into hotbar slot 0 without duplicating shift slots");
            test.assertEquals(1, holder.getInternalInventory().getStackInSlot(0).getCount(),
                    label + ": second click must leave 1 plank");
            assertArmorAndOffhandEmpty(test, player, label);
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void gt74B_shiftCraftLandsInPlayerMainInvSlot35AheadOfConnectedChest(GTGameTestHelper test)
            throws IOException {
        BlockPos chestPos = BENCH.east();
        test.setBlock(chestPos, Blocks.CHEST.getDefaultState());
        TileEntityChest chest = (TileEntityChest) test.tile(chestPos);

        MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        setupStickGrid(bench);
        fillAllWithStone(bench.getInternalInventory());
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 3));

        int groundBefore = countGroundDrops(test);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            fillPlayerMainWithStoneExcept(player, 35);
            player.openContainer.detectAndSendChanges();

            int perCraft = output.getIngredient().getCount();
            test.assertEquals(2, perCraft, "74-B: expected 2 sticks per craft");

            clickOutput(output, id, player.connection, true);

            ItemStack slot35 = player.inventory.getStackInSlot(35);
            int chestItems = countAllItems(new InvWrapper(chest));
            GTLog.logger.info(
                    "[GT74 74-B] crafted={}, playerSlot35={}, chestItems={}, ground={}",
                    bench.getItemsCrafted(), slot35, chestItems, countGroundDrops(test) - groundBefore);

            test.assertEquals(perCraft, bench.getItemsCrafted(), "74-B: expected 1 stick craft");
            test.assertEquals(1, bench.getInternalInventory().getStackInSlot(0).getCount(),
                    "74-B: internal slot 0 must stay full with 1 plank");
            test.assertEquals(Items.STICK, slot35.getItem(), "74-B: output must land in player main-inv slot 35");
            test.assertEquals(perCraft, slot35.getCount(), "74-B: expected sticks in player slot 35");
            test.assertEquals(0, chestItems, "74-B: connected chest must stay empty when player slot 35 is free");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "74-B: cursor must stay empty");
            test.assertEquals(groundBefore, countGroundDrops(test), "74-B: expected 0 ground drops");
            assertArmorAndOffhandEmpty(test, player, "74-B");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void gt74C_shiftCraftMergesIntoPlayerExistingStackBeforeEmptyInternal(GTGameTestHelper test)
            throws IOException {
        MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        setupStickGrid(bench);
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 2));

        int groundBefore = countGroundDrops(test);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            player.inventory.setInventorySlotContents(5, new ItemStack(Items.STICK, 62));
            player.openContainer.detectAndSendChanges();
            int perCraft = output.getIngredient().getCount();
            test.assertEquals(2, perCraft, "74-C: expected 2 sticks per craft");

            clickOutput(output, id, player.connection, true);

            ItemStack playerSticks = player.inventory.getStackInSlot(5);
            ItemStack internalSlot0 = bench.getInternalInventory().getStackInSlot(0);
            int internalSticks = countByItem(bench.getInternalInventory(), Items.STICK);
            GTLog.logger.info(
                    "[GT74 74-C] crafted={}, playerSlot5={}, internalSlot0={}, internalSticks={}",
                    bench.getItemsCrafted(), playerSticks, internalSlot0, internalSticks);

            test.assertEquals(perCraft, bench.getItemsCrafted(), "74-C: expected 1 stick craft");
            test.assertEquals(Items.STICK, playerSticks.getItem(), "74-C: player slot 5 must hold sticks");
            test.assertEquals(64, playerSticks.getCount(),
                    "74-C: shift craft must merge 2 sticks into player existing stack first");
            test.assertTrue(internalSlot0.isEmpty(),
                    "74-C: internal slot 0 must stay empty when all crafted sticks merge into player stack");
            test.assertEquals(0, internalSticks, "74-C: internal inventory must remain empty");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "74-C: cursor must stay empty");
            test.assertEquals(groundBefore, countGroundDrops(test), "74-C: expected 0 ground drops");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void gt74D_shiftCraftMergesIntoConnectedChestBeforeEmptyPlayer(GTGameTestHelper test)
            throws IOException {
        BlockPos chestPos = BENCH.east();
        test.setBlock(chestPos, Blocks.CHEST.getDefaultState());
        TileEntityChest chest = (TileEntityChest) test.tile(chestPos);
        chest.setInventorySlotContents(0, new ItemStack(Items.STICK, 62));

        MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        setupStickGrid(bench);
        fillAllWithStone(bench.getInternalInventory());
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 3));

        int groundBefore = countGroundDrops(test);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            player.openContainer.detectAndSendChanges();
            int perCraft = output.getIngredient().getCount();
            test.assertEquals(2, perCraft, "74-D: expected 2 sticks per craft");

            clickOutput(output, id, player.connection, true);

            ItemStack chestSlot0 = chest.getStackInSlot(0);
            ItemStack chestSlot1 = chest.getStackInSlot(1);
            ItemStack playerSlot0 = player.inventory.getStackInSlot(0);
            int totalChestSticks = countByItem(new InvWrapper(chest), Items.STICK);
            GTLog.logger.info(
                    "[GT74 74-D] crafted={}, chestSlot0={}, chestSlot1={}, playerSlot0={}, totalChestSticks={}",
                    bench.getItemsCrafted(), chestSlot0, chestSlot1, playerSlot0, totalChestSticks);

            test.assertEquals(perCraft, bench.getItemsCrafted(), "74-D: expected 1 stick craft");
            test.assertEquals(Items.STICK, chestSlot0.getItem(), "74-D: connected chest slot 0 must hold sticks");
            test.assertEquals(64, chestSlot0.getCount(),
                    "74-D: shift craft must merge 2 sticks into connected chest existing stack first");
            test.assertTrue(playerSlot0.isEmpty(),
                    "74-D: player slot 0 must stay empty when all crafted sticks merge into connected chest");
            test.assertTrue(chestSlot1.isEmpty(), "74-D: connected chest slot 1 must remain empty");
            test.assertEquals(64, totalChestSticks, "74-D: connected chest must hold only the merged stack of 64");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "74-D: cursor must stay empty");
            test.assertEquals(groundBefore, countGroundDrops(test), "74-D: expected 0 ground drops");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench", timeoutTicks = 200)
    public static void gt74E_shiftCraftRejectsOrdinaryItemPipeWhenInternalAndPlayerFull(GTGameTestHelper test) {
        BlockPos base = new BlockPos(3, 1, 5);
        MetaTileEntityWorkbench bench = test.placeMTE(base, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        setupStickGrid(bench);
        fillAllWithStone(bench.getInternalInventory());
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Blocks.PLANKS, 3));

        BlockPos remotePos = base.east(PIPE_CHAIN_LENGTH + 1);
        MetaTileEntityBuffer remoteBuffer = test.placeMTE(remotePos, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        TileEntityItemPipe entryPipe = placePipeChain(test, base, EnumFacing.EAST);

        int groundBefore = countGroundDrops(test);
        test.runAtTick(2, () -> {
            verifyPipeReady(test, entryPipe, EnumFacing.WEST, remotePos);
            runIO(() -> withWorkbench(test, base, (player, output, id, channel) -> {
                int connectedSlots = bench.getConnectedInventory().getSlots();
                test.assertTrue(connectedSlots > 0 && connectedSlots < 9,
                        "74-E: expected only pipe in connectedInventory, got slots=" + connectedSlots);

                fillPlayerMainWithStoneExcept(player, -1);
                player.openContainer.detectAndSendChanges();

                clickOutput(output, id, player.connection, true);

                int planksLeft = countByItem(bench.getInternalInventory(), Item.getItemFromBlock(Blocks.PLANKS));
                int remoteItems = countAllItems(remoteBuffer.getExportItems());
                GTLog.logger.info(
                        "[GT74 74-E] crafted={}, planksLeft={}, remoteItems={}, ground={}",
                        bench.getItemsCrafted(), planksLeft, remoteItems, countGroundDrops(test) - groundBefore);

                test.assertEquals(0, bench.getItemsCrafted(), "74-E: ordinary item pipe must reject shift craft");
                test.assertEquals(3, planksLeft, "74-E: planks must be conserved on clean rejection");
                test.assertEquals(0, remoteItems, "74-E: remote buffer behind pipe must stay empty");
                test.assertTrue(player.inventory.getItemStack().isEmpty(), "74-E: cursor must remain empty");
                test.assertEquals(groundBefore, countGroundDrops(test), "74-E: expected 0 ground drops");
                assertArmorAndOffhandEmpty(test, player, "74-E");
            }));
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void gt74F_mapExtendingShiftCraftLandsInPlayerInventoryAheadOfConnectedChest(GTGameTestHelper test)
            throws IOException {
        World world = test.world();
        ItemStack baseMap = ensureScalableBaseMap(test);
        int idBefore = readMapIdCount(world);
        int nextId = idBefore + 1;
        String nextMapName = "map_" + nextId;
        test.assertTrue(idBefore >= 0, "74-F: idcounts map counter must be initialized");
        test.assertTrue(world.loadData(MapData.class, nextMapName) == null,
                "74-F: " + nextMapName + " already existed before test");

        BlockPos chestPos = BENCH.east();
        test.setBlock(chestPos, Blocks.CHEST.getDefaultState());
        TileEntityChest chest = (TileEntityChest) test.tile(chestPos);
        MetaTileEntityBuffer buffer = test.placeMTE(BENCH.north(), MetaTileEntities.BUFFER[0], EnumFacing.NORTH);

        MetaTileEntityWorkbench bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Items.FILLED_MAP, 2, 0));
        bench.getInternalInventory().setStackInSlot(1, new ItemStack(Items.PAPER, 9));
        for (int i = 2; i < bench.getInternalInventory().getSlots(); i++) {
            bench.getInternalInventory().setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
        for (int slot = 0; slot < 9; slot++) {
            bench.getCraftingGrid().setStackInSlot(slot,
                    slot == 4 ? baseMap.copy() : new ItemStack(Items.PAPER));
        }

        int emptyPlayerSlot = 20;
        int groundBefore = countGroundDrops(test);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            fillPlayerMainWithStoneExcept(player, emptyPlayerSlot);
            player.openContainer.detectAndSendChanges();
            test.assertTrue(bench.getCraftingRecipeLogic().getCachedRecipe() instanceof RecipesMapExtending,
                    "74-F: expected RecipesMapExtending");

            clickOutput(output, id, player.connection, true);

            int idAfter = readMapIdCount(world);
            MapData nextData = (MapData) world.loadData(MapData.class, nextMapName);
            ItemStack landed = player.inventory.getStackInSlot(emptyPlayerSlot);
            int mapsLeft = countByItem(bench.getInternalInventory(), Items.FILLED_MAP);
            int papersLeft = countByItem(bench.getInternalInventory(), Items.PAPER);
            int chestItems = countAllItems(new InvWrapper(chest));
            int bufferItems = countAllItems(buffer.getExportItems());
            GTLog.logger.info(
                    "[GT74 74-F] idcounts={}->{}, crafted={}, mapsLeft={}, papersLeft={}, landed={} (meta={}, tag={}), chestItems={}, bufferItems={}",
                    idBefore, idAfter, bench.getItemsCrafted(), mapsLeft, papersLeft, landed,
                    landed.getMetadata(), landed.getTagCompound(), chestItems, bufferItems);

            test.assertEquals(1, bench.getItemsCrafted(), "74-F: expected 1 extended map crafted");
            test.assertEquals(1, mapsLeft, "74-F: 1 base map must remain in internal slot 0");
            test.assertEquals(1, papersLeft, "74-F: 1 paper must remain in internal slot 1");
            test.assertEquals(Items.FILLED_MAP, landed.getItem(),
                    "74-F: extended map must land in player inventory slot " + emptyPlayerSlot);
            test.assertEquals(1, landed.getCount(), "74-F: expected 1 extended map");
            test.assertEquals(nextId, landed.getMetadata(), "74-F: output map metadata mismatch");
            NBTTagCompound outTag = landed.getTagCompound();
            test.assertTrue(outTag == null || !outTag.hasKey("map_scale_direction"),
                    "74-F: extended map must not retain map_scale_direction tag");
            test.assertEquals(idBefore + 1, idAfter, "74-F: idcounts must increment by exactly 1");
            test.assertTrue(nextData != null, "74-F: " + nextMapName + " must exist");
            test.assertEquals((byte) 1, nextData.scale, "74-F: extended map scale must be 1");
            test.assertTrue(world.loadData(MapData.class, "map_" + (nextId + 1)) == null,
                    "74-F: must not allocate extra map ID");
            test.assertEquals(0, chestItems, "74-F: connected chest must stay untouched");
            test.assertEquals(0, bufferItems, "74-F: connected buffer must stay untouched");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "74-F: cursor must stay empty");
            test.assertEquals(groundBefore, countGroundDrops(test), "74-F: expected 0 ground drops");
            assertArmorAndOffhandEmpty(test, player, "74-F");
        });
        test.succeedWhen(() -> true);
    }

    private static IWorkbenchHolder placeHolder(GTGameTestHelper test, BlockPos pos, boolean useCover) {
        if (!useCover) {
            return test.placeMTE(pos, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        }
        MetaTileEntity hull = test.placeMTE(pos, MetaTileEntities.HULL[0], EnumFacing.NORTH);
        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "crafting_table"));
        CoverCraftingTable cover = (CoverCraftingTable) def.createCover(hull, EnumFacing.UP);
        hull.addCover(EnumFacing.UP, cover);
        return cover;
    }

    private static void setupStickGrid(IWorkbenchHolder holder) {
        ItemStackHandler grid = holder.getCraftingGrid();
        for (int i = 0; i < grid.getSlots(); i++) {
            grid.setStackInSlot(i, ItemStack.EMPTY);
        }
        grid.setStackInSlot(0, new ItemStack(Blocks.PLANKS));
        grid.setStackInSlot(3, new ItemStack(Blocks.PLANKS));
    }

    private static void fillAllWithStone(ItemStackHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            handler.setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
    }

    private static void fillPlayerMainWithStoneExcept(EntityPlayer player, int emptySlot) {
        for (int i = 0; i < 36; i++) {
            player.inventory.setInventorySlotContents(i,
                    i == emptySlot ? ItemStack.EMPTY : new ItemStack(Blocks.STONE, 64));
        }
    }

    private static void assertArmorAndOffhandEmpty(GTGameTestHelper test, EntityPlayer player, String label) {
        for (int i = 0; i < player.inventory.armorInventory.size(); i++) {
            test.assertTrue(player.inventory.armorInventory.get(i).isEmpty(),
                    label + ": armor slot " + i + " must remain empty");
        }
        test.assertTrue(player.inventory.offHandInventory.get(0).isEmpty(),
                label + ": offhand slot must remain empty");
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
        for (int i = 0; i < PIPE_CHAIN_LENGTH; i++) {
            chain[i].setConnection(back, true, false);
            chain[i].setConnection(direction, true, false);
        }
        return chain[0];
    }

    private static void verifyPipeReady(GTGameTestHelper test, TileEntityItemPipe entryPipe, EnumFacing entryFace,
                                        BlockPos expectedRemoteRelPos) {
        test.assertTrue(entryPipe.isConnected(entryFace), "74-E: entry pipe must connect to workbench");
        IItemHandler cap = entryPipe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, entryFace);
        test.assertTrue(cap instanceof ItemNetHandler, "74-E: entry pipe capability must be ItemNetHandler");
        ItemPipeNet net = entryPipe.getItemPipeNet();
        test.assertTrue(net != null, "74-E: ItemPipeNet must be initialized");
        List<ItemRoutePath> routes = net.getNetData(entryPipe.getPipePos(), entryFace);
        test.assertEquals(1, routes.size(), "74-E: expected 1 pipe route");
        BlockPos dest = routes.get(0).getTargetPipePos().offset(routes.get(0).getTargetFacing());
        test.assertEquals(test.absolute(expectedRemoteRelPos), dest, "74-E: pipe route destination mismatch");
    }

    private static ItemStack ensureScalableBaseMap(GTGameTestHelper test) throws IOException {
        World world = test.world();
        MapData existing = (MapData) world.loadData(MapData.class, "map_0");
        if (existing != null) {
            test.assertEquals((byte) 0, existing.scale, "74-F: map_0 must have scale 0");
            test.assertTrue(existing.mapDecorations.isEmpty(), "74-F: map_0 must not be an exploration map");
            test.assertTrue(readMapIdCount(world) >= 0, "74-F: idcounts map counter must be initialized");
            return new ItemStack(Items.FILLED_MAP, 1, 0);
        }
        ItemStack created = ItemMap.setupNewMap(world, 0.0D, 0.0D, (byte) 0, true, false);
        test.assertEquals(0, created.getMetadata(), "74-F: expected initial map_0");
        return created;
    }

    private static int readMapIdCount(World world) throws IOException {
        File idcountsFile = world.getSaveHandler().getMapFileFromName("idcounts");
        if (idcountsFile == null || !idcountsFile.isFile()) {
            return -1;
        }
        try (DataInputStream in = new DataInputStream(new FileInputStream(idcountsFile))) {
            NBTTagCompound tag = CompressedStreamTools.read(in);
            return tag.hasKey("map", Constants.NBT.TAG_SHORT) ? tag.getShort("map") : -1;
        }
    }

    private static void withHolderUI(GTGameTestHelper test, BlockPos pos, boolean useCover,
                                     WorkbenchGameTests.WorkbenchAction action) throws IOException {
        if (!useCover) {
            withWorkbench(test, pos, action);
            return;
        }
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(), new GameProfile(
                UUID.fromString("6d4c858e-d03b-405a-be17-14df69047f74"), "GTGameTest74Cover"),
                new PlayerInteractionManager(test.world()));
        BlockPos abs = test.absolute(pos);
        player.setPosition(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        try {
            network.setConnectionState(EnumConnectionState.PLAY);
            NetworkDispatcher.allocAndSet(network, server.getPlayerList());
            new NetHandlerPlayServer(server, network, player);
            CapturingCoverFactory factory = new CapturingCoverFactory();
            GuiManager.open(factory, new SidedPosGuiData(player, abs.getX(), abs.getY(), abs.getZ(), EnumFacing.UP),
                    player);
            test.assertTrue(player.openContainer instanceof ModularContainer, "Cover container did not open");
            test.assertTrue(factory.output != null, "Cover workbench UI has no output slot");
            action.run(player, factory.output, readNetworkId(test, channel, player.openContainer.windowId), channel);
        } finally {
            player.closeContainer();
            channel.finishAndReleaseAll();
        }
    }

    private static int readNetworkId(GTGameTestHelper test, EmbeddedChannel channel, int windowId) {
        Object outbound;
        while ((outbound = channel.readOutbound()) != null) {
            if (outbound instanceof FMLProxyPacket proxy) {
                PacketBuffer payload = new PacketBuffer(proxy.payload());
                try {
                    if ("modularui".equals(proxy.channel()) && payload.readUnsignedByte() == OPEN_GUI_PACKET) {
                        test.assertEquals(windowId, payload.readVarInt(), "Cover open packet window ID");
                        return payload.readVarInt();
                    }
                } finally {
                    payload.release();
                }
            } else {
                ReferenceCountUtil.release(outbound);
            }
        }
        throw new AssertionError("Missing ModularUI open packet for cover");
    }

    private static CraftingOutputSlot findOutput(IWidget widget) {
        if (widget instanceof CraftingOutputSlot slot) {
            return slot;
        }
        for (IWidget child : widget.getChildren()) {
            CraftingOutputSlot found = findOutput(child);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static int countAllItems(IItemHandler handler) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int countByItem(IItemHandler handler, Item target) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() == target) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int countGroundDrops(GTGameTestHelper test) {
        AxisAlignedBB plotBox = new AxisAlignedBB(test.origin().add(0, -8, 0), test.origin().add(32, 16, 32));
        List<EntityItem> items = test.world().getEntitiesWithinAABB(EntityItem.class, plotBox);
        return items.size();
    }

    private static void runIO(IoTask task) {
        try {
            task.run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @FunctionalInterface
    private interface IoTask {
        void run() throws IOException;
    }

    private static final class CapturingCoverFactory extends AbstractUIFactory<SidedPosGuiData> {

        CraftingOutputSlot output;

        CapturingCoverFactory() {
            super(CoverGuiFactory.INSTANCE.getFactoryName());
        }

        @Override
        public ModularPanel createPanel(SidedPosGuiData data, PanelSyncManager sync, UISettings settings) {
            ModularPanel panel = CoverGuiFactory.INSTANCE.createPanel(data, sync, settings);
            output = findOutput(panel);
            return panel;
        }

        @Override
        public IGuiHolder<SidedPosGuiData> getGuiHolder(SidedPosGuiData data) {
            return CoverGuiFactory.INSTANCE.getGuiHolder(data);
        }

        @Override
        public void writeGuiData(SidedPosGuiData data, PacketBuffer buffer) {
            CoverGuiFactory.INSTANCE.writeGuiData(data, buffer);
        }

        @Override
        public SidedPosGuiData readGuiData(EntityPlayer player, PacketBuffer buffer) {
            return CoverGuiFactory.INSTANCE.readGuiData(player, buffer);
        }
    }
}
