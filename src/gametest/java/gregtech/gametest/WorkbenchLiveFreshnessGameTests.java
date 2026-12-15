package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.mui.factory.CoverGuiFactory;
import gregtech.api.mui.factory.MetaTileEntityGuiFactory;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumStorageController;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.mui.widget.workbench.CraftingOutputSlot;
import gregtech.common.pipelike.itempipe.BlockItemPipe;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumConnectionState;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.items.IItemHandler;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.AbstractUIFactory;
import com.cleanroommc.modularui.factory.GuiManager;
import com.cleanroommc.modularui.factory.PosGuiData;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;

import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.readUpdate;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class WorkbenchLiveFreshnessGameTests {

    private static final int OPEN_GUI_PACKET = 3;
    private static final BlockPos ORIGIN = new BlockPos(8, 0, 8);

    @GTGameTest(batch = "world.workbench")
    public static void workbenchFilterCoverToggleTakesEffectImmediately(GTGameTestHelper test) throws IOException {
        checkFilterCover(test, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void coverCraftingTableFilterCoverToggleTakesEffectImmediately(GTGameTestHelper test)
            throws IOException {
        checkFilterCover(test, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void workbenchAllowInputToggleAndContainerReturn(GTGameTestHelper test) throws IOException {
        checkAllowInputToggle(test, false);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void coverCraftingTableAllowInputToggleAndContainerReturn(GTGameTestHelper test) throws IOException {
        checkAllowInputToggle(test, true);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void emptyControllerAddingChestCraftsImmediately(GTGameTestHelper test) {
        BlockPos ctrlPos = ORIGIN.north();
        var controller = test.placeMTE(ctrlPos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var power = test.placeMTE(ctrlPos.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        controller.rebuildNetwork();
        powerUpController(test, controller);
        var bench = test.placeMTE(ORIGIN, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        setStickGrid(bench);
        runIO(() -> withWorkbench(test, ORIGIN, (player, output, id, channel) -> {
            test.assertEquals(0, bench.getConnectedInventory().getSlots(), "Controller should start empty");
            var chest = test.placeMTE(ctrlPos.east(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
            test.assertTrue(chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false).isEmpty(),
                    "Failed to stock new chest");
            controller.rebuildNetwork();
            clickOutput(output, id, player.connection);
            test.assertEquals(Items.STICK, player.inventory.getItemStack().getItem(), "Crafted sticks");
            test.assertEquals(2, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                    "Remaining planks");
        }));
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void workbenchProxyRetargetSameSlotCountUsesOnlyNewNetwork(GTGameTestHelper test) {
        checkProxyRetarget(test, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void workbenchProxyRetargetSameSlotCountShiftOutputsOnlyToNewNetwork(GTGameTestHelper test) {
        checkProxyRetarget(test, false, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void coverCraftingTableProxyRetargetSameSlotCountUsesOnlyNewNetwork(GTGameTestHelper test) {
        checkProxyRetarget(test, true, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void workbenchEmptyControllerGrowthShiftCraftsImmediately(GTGameTestHelper test) {
        checkEmptyControllerGrowthShift(test, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void coverCraftingTableEmptyControllerGrowthShiftCraftsImmediately(GTGameTestHelper test) {
        checkEmptyControllerGrowthShift(test, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void brokenWorkbenchRejectsLastOpenWindowClickWithoutTouchingNewChest(GTGameTestHelper test) {
        checkDeadHolderRejectsClick(test, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void brokenCoverCraftingTableHostRejectsLastOpenWindowClickWithoutTouchingNewChest(
            GTGameTestHelper test) {
        checkDeadHolderRejectsClick(test, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void coverCraftingTableOnFreshItemPipeCraftsBeforeReload(GTGameTestHelper test) {
        checkPipeMountedCoverCraft(test, ORIGIN, false);
        checkPipeMountedCoverCraft(test, ORIGIN.south(4), true);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void powerRecoveryAndMultiRouteDeduplicationHoldImmediately(GTGameTestHelper test) {
        BlockPos ctrlPos = ORIGIN.north();
        var controller = test.placeMTE(ctrlPos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var power = test.placeMTE(ctrlPos.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(0);
        test.placeMTE(ctrlPos.east(), MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
        var chest = test.placeMTE(ORIGIN.east(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        controller.rebuildNetwork();
        addFilter(chest, EnumFacing.WEST, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.IRON_INGOT));
        chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 1), false);
        var bench = test.placeMTE(ORIGIN, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        setStickGrid(bench);
        runIO(() -> withWorkbench(test, ORIGIN, (player, output, id, channel) -> {
            clickOutput(output, id, player.connection);
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Unpowered craft must fail");
            power.getEnergyContainer().setEnergyStored(10_000);
            powerUpController(test, controller);
            clickOutput(output, id, player.connection);
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Single plank deduplicated");
            test.assertEquals(2, bench.getConnectedInventory().getSlots(), "Deduplicated slot count");
            chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 1), false);
            clickOutput(output, id, player.connection);
            test.assertEquals(Items.STICK, player.inventory.getItemStack().getItem(), "Two planks craft once");
            test.assertEquals(0, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                    "Consumed planks");
            chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 2), false);
            addFilter(controller, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.IRON_INGOT));
            player.inventory.setItemStack(ItemStack.EMPTY);
            clickOutput(output, id, player.connection);
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Sole valid route revoked");
            test.assertEquals(2, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                    "Revoked route left stock untouched");
        }));
        test.succeedWhen(() -> true);
    }

    private static void checkFilterCover(GTGameTestHelper test, boolean useCover) throws IOException {
        test.setBlock(ORIGIN.north(), Blocks.CHEST.getDefaultState());
        var chest = test.placeMTE(ORIGIN.north(2), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 8), false);
        var holder = placeHolder(test, ORIGIN, useCover);
        setStickGrid(holder);

        OpenSession session = openHolderUI(test, ORIGIN, useCover);
        CoverItemFilter filter;
        int[] missingMask = new int[1];
        CraftingRecipeLogic logic = holder.getCraftingRecipeLogic();
        try {
            session.player.openContainer.detectAndSendChanges();
            missingMask[0] = readMissingMask(session.channel, session.networkId, logic, missingMask[0]);
            test.assertEquals(0, missingMask[0], "Initial preview should have no missing planks");

            filter = addFilter(chest, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT,
                    new ItemStack(Items.IRON_INGOT));
            clickOutput(session.output, session.networkId, session.player.connection);
            test.assertTrue(session.player.inventory.getItemStack().isEmpty(), "New extract filter must block click");
            test.assertEquals(8, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                    "Blocked planks untouched");

            ((SimpleItemFilter) filter.getFilter()).getFilterReader()
                    .setStackInSlot(0, new ItemStack(Blocks.PLANKS));
            clickOutput(session.output, session.networkId, session.player.connection);
            test.assertEquals(Items.STICK, session.player.inventory.getItemStack().getItem(), "Allowed planks crafted");
            test.assertEquals(6, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                    "Consumed two planks");

            session.player.inventory.setItemStack(ItemStack.EMPTY);
            session.player.openContainer.detectAndSendChanges();
            missingMask[0] = readMissingMask(session.channel, session.networkId, logic, missingMask[0]);
            test.assertEquals(0, missingMask[0], "Preview should stay available before blocking");

            ((SimpleItemFilter) filter.getFilter()).getFilterReader()
                    .setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        } catch (Throwable failure) {
            session.close();
            throw failure;
        }

        IItemHandler beforeScan = holder.getConnectedInventory();
        long startWorldTime = test.world().getTotalWorldTime();
        test.succeedWhen(() -> {
            keepChunkLoaded(test, ORIGIN);
            session.player.openContainer.detectAndSendChanges();
            runIO(() -> missingMask[0] = readMissingMask(session.channel, session.networkId, logic, missingMask[0]));
            if (test.world().getTotalWorldTime() - startWorldTime < 21L) {
                return false;
            }
            try {
                test.assertTrue(holder.getConnectedInventory() != beforeScan,
                        "20-tick periodic scan did not rebuild connected inventory");
                test.assertTrue(missingMask[0] != 0,
                        "Periodic scan must update missing preview in the same open session");
                test.assertTrue(session.player.inventory.getItemStack().isEmpty(), "Cursor stays empty after scan");
                test.assertEquals(6, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                        "Physical stock untouched after scan");

                clickOutput(session.output, session.networkId, session.player.connection);
                test.assertTrue(session.player.inventory.getItemStack().isEmpty(), "Post-scan blocked click rejected");
                test.assertEquals(6, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                        "Post-scan blocked planks untouched");

                ((SimpleItemFilter) filter.getFilter()).getFilterReader()
                        .setStackInSlot(0, new ItemStack(Blocks.PLANKS));
                clickOutput(session.output, session.networkId, session.player.connection);
                test.assertEquals(Items.STICK, session.player.inventory.getItemStack().getItem(),
                        "Post-scan re-allow crafted in same session");
                test.assertEquals(4, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                        "Post-scan consumed two planks");
                session.player.openContainer.detectAndSendChanges();
                runIO(() -> missingMask[0] = readMissingMask(session.channel, session.networkId, logic,
                        missingMask[0]));
                test.assertEquals(0, missingMask[0], "Missing preview cleared after re-allowing planks");
            } finally {
                session.close();
            }
            return true;
        });
    }

    private static void checkPipeMountedCoverCraft(GTGameTestHelper test, BlockPos pipePos, boolean preTicking) {
        BlockPos chestPos = pipePos.north();
        test.setBlock(chestPos, Blocks.CHEST.getDefaultState());
        test.insertItem(chestPos, EnumFacing.SOUTH, 0, new ItemStack(Blocks.PLANKS, 6));
        TileEntityChest chest = (TileEntityChest) test.tile(chestPos);

        BlockItemPipe pipeBlock = MetaBlocks.ITEM_PIPES.get(GTValues.MODID)[ItemPipeType.NORMAL.ordinal()];
        Material material = pipeBlock.getEnabledMaterials().iterator().next();
        test.setBlock(pipePos, pipeBlock.getDefaultState());
        TileEntityItemPipe initialPipe = (TileEntityItemPipe) test.tile(pipePos);
        initialPipe.setPipeData(pipeBlock, ItemPipeType.NORMAL, material);
        initialPipe.getUpdatePacket();
        test.assertTrue(!initialPipe.supportsTicking(), "Fresh item pipe should start non-ticking");

        TileEntityItemPipe attachTarget = initialPipe;
        if (preTicking) {
            attachTarget = (TileEntityItemPipe) initialPipe.setSupportsTicking();
            test.assertTrue(attachTarget.supportsTicking(), "Pre-ticking positive control should support ticking");
        }

        var def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "crafting_table"));
        var cover = (CoverCraftingTable) def.createCover(attachTarget.getCoverableImplementation(), EnumFacing.UP);
        attachTarget.getCoverableImplementation().addCover(EnumFacing.UP, cover);

        TileEntity liveTile = test.tile(pipePos);
        test.assertTrue(liveTile instanceof TileEntityItemPipe && ((TileEntityItemPipe) liveTile).supportsTicking(),
                "Item pipe should be ticking after attaching CoverCraftingTable");
        CoverHolder liveHolder = liveTile.getCapability(GregtechTileCapabilities.CAPABILITY_COVER_HOLDER,
                EnumFacing.UP);
        test.assertTrue(liveHolder != null && liveHolder.getCoverAtSide(EnumFacing.UP) == cover,
                "Live pipe CAPABILITY_COVER_HOLDER must expose attached CoverCraftingTable");

        setStickGrid(cover);
        runIO(() -> withHolderUI(test, pipePos, true, (player, output, id, channel) -> {
            player.openContainer.detectAndSendChanges();
            int perCraft = output.getIngredient().getCount();

            clickOutput(output, id, player.connection, false);
            test.assertEquals(Items.STICK, player.inventory.getItemStack().getItem(),
                    "Normal click on pipe-mounted cover must craft");
            test.assertEquals(4, chest.getStackInSlot(0).getCount(), "Normal click consumed two planks");

            player.inventory.setItemStack(ItemStack.EMPTY);
            clickOutput(output, id, player.connection, true);
            test.assertTrue(chest.getStackInSlot(0).isEmpty(), "Shift click consumed remaining planks");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Shift click cursor stays empty");
            test.assertEquals(perCraft * 3, cover.getItemsCrafted(), "Normal + Shift crafted exact stick count");
        }));
    }

    private static void keepChunkLoaded(GTGameTestHelper test, BlockPos relative) {
        BlockPos abs = test.absolute(relative);
        test.world().getChunkProvider().getLoadedChunk(abs.getX() >> 4, abs.getZ() >> 4);
    }

    private static void checkAllowInputToggle(GTGameTestHelper test, boolean useCover) throws IOException {
        var chest = test.placeMTE(ORIGIN.north(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        chest.setOutputFacing(EnumFacing.SOUTH);
        chest.setAllowInputFromOutputSide(true);
        ItemStack milk = new ItemStack(Items.MILK_BUCKET);
        chest.getCombinedInventory().insertItem(1, milk.copy(), false);

        var holder = placeHolder(test, ORIGIN, useCover);
        ItemStack cocoa = OreDictUnifier.get(OrePrefix.dust, Materials.Cocoa);
        ItemStack goldFoil = OreDictUnifier.get(OrePrefix.foil, Materials.Gold);
        ItemStack sugar = new ItemStack(Items.SUGAR);
        holder.getInternalInventory().setStackInSlot(0, copyCount(cocoa, 2));
        holder.getInternalInventory().setStackInSlot(1, copyCount(goldFoil, 2));
        holder.getInternalInventory().setStackInSlot(2, copyCount(sugar, 2));
        for (int i = 3; i < holder.getInternalInventory().getSlots(); i++) {
            holder.getInternalInventory().setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
        holder.getCraftingGrid().setStackInSlot(0, cocoa.copy());
        holder.getCraftingGrid().setStackInSlot(1, goldFoil.copy());
        holder.getCraftingGrid().setStackInSlot(2, milk.copy());
        holder.getCraftingGrid().setStackInSlot(3, sugar.copy());

        withHolderUI(test, ORIGIN, useCover, (player, output, id, channel) -> {
            test.assertTrue(ItemStack.areItemStacksEqual(MetaItems.COIN_CHOCOLATE.getStackForm(),
                    output.getIngredient()), "Chocolate coin recipe missing");
            fillPlayer(player, -1);

            chest.setAllowInputFromOutputSide(false);
            clickOutput(output, id, player.connection);
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "63-C must reject without fallback slot");
            test.assertEquals(1, countItem(chest.getCombinedInventory(), Items.MILK_BUCKET), "Milk preserved");
            test.assertEquals(0, countItem(chest.getCombinedInventory(), Items.BUCKET), "No bucket in chest");
            test.assertEquals(2, holder.getInternalInventory().getStackInSlot(0).getCount(), "Cocoa preserved");

            player.inventory.setInventorySlotContents(0, ItemStack.EMPTY);
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(MetaItems.COIN_CHOCOLATE.getStackForm(),
                    player.inventory.getItemStack()), "63-D crafted with player fallback");
            test.assertEquals(0, countItem(chest.getCombinedInventory(), Items.BUCKET), "Forbidden chest got none");
            test.assertEquals(Items.BUCKET, player.inventory.getStackInSlot(0).getItem(), "Player received bucket");

            chest.getCombinedInventory().insertItem(1, milk.copy(), false);
            fillPlayer(player, -1);
            player.inventory.setItemStack(ItemStack.EMPTY);
            chest.setAllowInputFromOutputSide(true);
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(MetaItems.COIN_CHOCOLATE.getStackForm(),
                    player.inventory.getItemStack()), "63-E re-enabled allowInput crafts immediately");
            test.assertEquals(1, countItem(chest.getCombinedInventory(), Items.BUCKET), "Bucket returned to chest");
        });

        chest.getCombinedInventory().extractItem(0, 64, false);
        chest.getCombinedInventory().extractItem(1, 64, false);
        chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 2), false);
        setStickGrid(holder);
        withHolderUI(test, ORIGIN, useCover, (player, output, id, channel) -> {
            chest.setAllowInputFromOutputSide(false);
            clickOutput(output, id, player.connection);
            test.assertEquals(Items.STICK, player.inventory.getItemStack().getItem(), "63-F extract still works");
            test.assertEquals(0, countItem(chest.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                    "63-F consumed planks");
        });
    }

    private static void checkProxyRetarget(GTGameTestHelper test, boolean useCover, boolean shift) {
        BlockPos proxyPos = ORIGIN.north();
        BlockPos extA = proxyPos.west();
        BlockPos ctrlAPos = extA.west();
        BlockPos extB = proxyPos.east();
        BlockPos ctrlBPos = extB.east();

        test.placeMTE(proxyPos, MetaTileEntities.QUANTUM_STORAGE_PROXY, EnumFacing.NORTH);
        test.placeMTE(extA, MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
        var ctrlA = test.placeMTE(ctrlAPos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var powerA = test.placeMTE(ctrlAPos.north(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        powerA.getEnergyContainer().setEnergyStored(10_000);
        var chestA = test.placeMTE(ctrlAPos.up(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        var sinkA = test.placeMTE(ctrlAPos.up(2), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);

        var ctrlB = test.placeMTE(ctrlBPos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var powerB = test.placeMTE(ctrlBPos.north(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        powerB.getEnergyContainer().setEnergyStored(10_000);
        var chestB = test.placeMTE(ctrlBPos.up(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        var sinkB = test.placeMTE(ctrlBPos.up(2), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);

        ctrlA.rebuildNetwork();
        ctrlB.rebuildNetwork();
        powerUpController(test, ctrlA);
        powerUpController(test, ctrlB);
        test.assertTrue(chestA.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false).isEmpty(),
                "Failed to stock chestA");
        test.assertTrue(chestB.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false).isEmpty(),
                "Failed to stock chestB");
        var holder = placeHolder(test, ORIGIN, useCover);
        setStickGrid(holder);
        runIO(() -> withHolderUI(test, ORIGIN, useCover, (player, output, id, channel) -> {
            if (shift) {
                for (int i = 0; i < holder.getInternalInventory().getSlots(); i++) {
                    holder.getInternalInventory().setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
                }
                fillPlayer(player, -1);
            }
            player.openContainer.detectAndSendChanges();
            test.assertEquals(4, holder.getConnectedInventory().getSlots(), "Initial proxy slot count");

            test.setBlock(extA, Blocks.AIR.getDefaultState());
            ctrlA.rebuildNetwork();
            test.placeMTE(extB, MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
            ctrlB.rebuildNetwork();
            test.assertTrue(ctrlA.isPowered() && ctrlB.isPowered(), "Both controllers stay online");

            Item planks = Item.getItemFromBlock(Blocks.PLANKS);
            int perCraft = output.getIngredient().getCount();
            clickOutput(output, id, player.connection, shift);
            test.assertEquals(4, countItem(chestA.getCombinedInventory(), planks), "Controller A planks untouched");
            test.assertEquals(0, countItem(sinkA.getCombinedInventory(), Items.STICK), "Controller A got no sticks");
            if (shift) {
                test.assertEquals(0, countItem(chestB.getCombinedInventory(), planks), "Controller B planks used");
                int sticksB = countItem(chestB.getCombinedInventory(), Items.STICK) +
                        countItem(sinkB.getCombinedInventory(), Items.STICK);
                test.assertEquals(perCraft * 2, sticksB, "Shift output landed in Controller B");
            } else {
                test.assertEquals(Items.STICK, player.inventory.getItemStack().getItem(), "Crafted sticks");
                test.assertEquals(2, countItem(chestB.getCombinedInventory(), planks), "Controller B dropped to 2");
            }
        }));
        test.succeedWhen(() -> true);
    }

    private static void checkEmptyControllerGrowthShift(GTGameTestHelper test, boolean useCover) {
        BlockPos ctrlPos = ORIGIN.north();
        var controller = test.placeMTE(ctrlPos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var power = test.placeMTE(ctrlPos.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        controller.rebuildNetwork();
        powerUpController(test, controller);

        var holder = placeHolder(test, ORIGIN, useCover);
        setStickGrid(holder);
        for (int i = 0; i < holder.getInternalInventory().getSlots(); i++) {
            holder.getInternalInventory().setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }

        runIO(() -> withHolderUI(test, ORIGIN, useCover, (player, output, id, channel) -> {
            fillPlayer(player, -1);
            player.openContainer.detectAndSendChanges();
            test.assertEquals(0, holder.getConnectedInventory().getSlots(), "Controller should start empty");
            int perCraft = output.getIngredient().getCount();

            var chest = test.placeMTE(ctrlPos.up(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
            var sink = test.placeMTE(ctrlPos.up(2), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
            test.assertTrue(chest.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false).isEmpty(),
                    "Failed to stock new chest");
            controller.rebuildNetwork();

            clickOutput(output, id, player.connection, true);
            Item planks = Item.getItemFromBlock(Blocks.PLANKS);
            test.assertEquals(0, countItem(chest.getCombinedInventory(), planks), "All planks consumed");
            int sticks = countItem(chest.getCombinedInventory(), Items.STICK) +
                    countItem(sink.getCombinedInventory(), Items.STICK);
            test.assertEquals(perCraft * 2, sticks, "Shift output landed in new network");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Cursor stays empty");
            test.assertEquals(perCraft * 2, holder.getItemsCrafted(), "Craft count matches");
        }));

        BlockPos ctrl2Pos = ORIGIN.south(4);
        var ctrl2 = test.placeMTE(ctrl2Pos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        test.placeMTE(ctrl2Pos.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH)
                .getEnergyContainer().setEnergyStored(10_000);
        var chest2 = test.placeMTE(ctrl2Pos.up(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        var sink2 = test.placeMTE(ctrl2Pos.up(2), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        ctrl2.rebuildNetwork();
        powerUpController(test, ctrl2);
        test.assertTrue(chest2.getCombinedInventory().insertItem(1, new ItemStack(Blocks.PLANKS, 4), false).isEmpty(),
                "Failed to stock positive-control chest");
        BlockPos bench2Pos = ctrl2Pos.south();
        var holder2 = placeHolder(test, bench2Pos, useCover);
        setStickGrid(holder2);
        for (int i = 0; i < holder2.getInternalInventory().getSlots(); i++) {
            holder2.getInternalInventory().setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
        runIO(() -> withHolderUI(test, bench2Pos, useCover, (player, output, id, channel) -> {
            fillPlayer(player, -1);
            player.openContainer.detectAndSendChanges();
            test.assertEquals(4, holder2.getConnectedInventory().getSlots(), "Positive control starts at 4 slots");
            int perCraft = output.getIngredient().getCount();
            clickOutput(output, id, player.connection, true);
            test.assertEquals(0, countItem(chest2.getCombinedInventory(), Item.getItemFromBlock(Blocks.PLANKS)),
                    "Positive control consumed planks");
            int sticks = countItem(chest2.getCombinedInventory(), Items.STICK) +
                    countItem(sink2.getCombinedInventory(), Items.STICK);
            test.assertEquals(perCraft * 2, sticks, "Positive control stored sticks");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Positive control cursor empty");
        }));
        test.succeedWhen(() -> true);
    }

    private static void checkDeadHolderRejectsClick(GTGameTestHelper test, boolean useCover) {
        BlockPos chestPos = ORIGIN.east();
        test.setBlock(chestPos, Blocks.CHEST.getDefaultState());
        var holder = placeHolder(test, ORIGIN, useCover);
        holder.getInternalInventory().setStackInSlot(0, new ItemStack(Items.COAL, 3));
        setStickGrid(holder);

        runIO(() -> withHolderUI(test, ORIGIN, useCover, (player, output, id, channel) -> {
            player.openContainer.detectAndSendChanges();
            test.assertEquals(27, holder.getConnectedInventory().getSlots(), "Initial chest slot count");
            IItemHandler staleConnected = holder.getConnectedInventory();

            test.setBlock(ORIGIN, Blocks.AIR.getDefaultState());
            int internalSlot0BeforeClick = holder.getInternalInventory().getStackInSlot(0).getCount();

            test.setBlock(chestPos, Blocks.AIR.getDefaultState());
            test.setBlock(chestPos, Blocks.CHEST.getDefaultState());
            test.insertItem(chestPos, EnumFacing.WEST, 0, new ItemStack(Blocks.PLANKS, 2));
            TileEntityChest replacement = (TileEntityChest) test.tile(chestPos);

            clickOutput(output, id, player.connection, false);
            test.assertEquals(2, replacement.getStackInSlot(0).getCount(), "Normal click must not touch new chest");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Normal click cursor empty");
            test.assertTrue(holder.getConnectedInventory() == staleConnected,
                    "Normal click must not rescan at dead coordinates");
            test.assertEquals(internalSlot0BeforeClick, holder.getInternalInventory().getStackInSlot(0).getCount(),
                    "Normal click internal inv untouched");
            test.assertEquals(0, countItem(holder.getInternalInventory(), Items.STICK),
                    "Normal click must not insert into broken internal inv");
            test.assertEquals(0, holder.getItemsCrafted(), "Normal click craft count unchanged");

            clickOutput(output, id, player.connection, true);
            test.assertEquals(2, replacement.getStackInSlot(0).getCount(), "Shift click must not touch new chest");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Shift click cursor empty");
            test.assertTrue(holder.getConnectedInventory() == staleConnected,
                    "Shift click must not rescan at dead coordinates");
            test.assertEquals(internalSlot0BeforeClick, holder.getInternalInventory().getStackInSlot(0).getCount(),
                    "Shift click internal inv untouched");
            test.assertEquals(0, countItem(holder.getInternalInventory(), Items.STICK),
                    "Shift click must not insert into broken internal inv");
            test.assertEquals(0, holder.getItemsCrafted(), "Shift click craft count unchanged");
        }));
        test.succeedWhen(() -> true);
    }

    private static void powerUpController(GTGameTestHelper test, MetaTileEntityQuantumStorageController controller) {
        for (int t = 0; t < 15 && !controller.isPowered(); t++) {
            ((ITickable) controller.getHolder()).update();
        }
        test.assertTrue(controller.isPowered(), "Controller did not power up");
    }

    private static IWorkbenchHolder placeHolder(GTGameTestHelper test, BlockPos pos, boolean useCover) {
        if (!useCover) {
            return test.placeMTE(pos, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        }
        var hull = test.placeMTE(pos, MetaTileEntities.HULL[0], EnumFacing.NORTH);
        var def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "crafting_table"));
        var cover = (CoverCraftingTable) def.createCover(hull, EnumFacing.UP);
        hull.addCover(EnumFacing.UP, cover);
        return cover;
    }

    private static OpenSession openHolderUI(GTGameTestHelper test, BlockPos pos, boolean useCover) throws IOException {
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(), new GameProfile(
                UUID.fromString(useCover ? "6d4c858e-d03b-405a-be17-14df69047fed" :
                        "6d4c858e-d03b-405a-be17-14df69047fee"),
                useCover ? "GTGameTestCover" : "GTGameTestBench"),
                new PlayerInteractionManager(test.world()));
        BlockPos abs = test.absolute(pos);
        player.setPosition(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        try {
            network.setConnectionState(EnumConnectionState.PLAY);
            NetworkDispatcher.allocAndSet(network, server.getPlayerList());
            new NetHandlerPlayServer(server, network, player);
            CraftingOutputSlot output;
            if (useCover) {
                var factory = new CapturingCoverFactory();
                GuiManager.open(factory, new SidedPosGuiData(player, abs.getX(), abs.getY(), abs.getZ(), EnumFacing.UP),
                        player);
                output = factory.output;
            } else {
                var factory = new CapturingBenchFactory();
                GuiManager.open(factory, new PosGuiData(player, abs), player);
                output = factory.output;
            }
            test.assertTrue(player.openContainer instanceof ModularContainer, "Workbench container did not open");
            test.assertTrue(output != null, "Workbench UI has no output slot");
            int networkId = readNetworkId(test, channel, player.openContainer.windowId);
            return new OpenSession(player, output, networkId, channel);
        } catch (Throwable failure) {
            player.closeContainer();
            channel.finishAndReleaseAll();
            throw failure;
        }
    }

    private static int readMissingMask(EmbeddedChannel channel, int id, CraftingRecipeLogic logic, int missing)
            throws IOException {
        String key = logic.getKey();
        for (var packet = readUpdate(channel, id, key, CraftingRecipeLogic.UPDATE_INGREDIENTS);
                packet != null; packet = readUpdate(channel, id, key, CraftingRecipeLogic.UPDATE_INGREDIENTS)) {
            try {
                int size = packet.readUnsignedByte();
                for (int i = 0; i < size; i++) {
                    int bit = 1 << packet.readUnsignedByte();
                    missing = packet.readBoolean() ? missing & ~bit : missing | bit;
                }
            } finally {
                packet.release();
            }
        }
        return missing;
    }

    private static final class OpenSession {

        final EntityPlayerMP player;
        final CraftingOutputSlot output;
        final int networkId;
        final EmbeddedChannel channel;

        OpenSession(EntityPlayerMP player, CraftingOutputSlot output, int networkId, EmbeddedChannel channel) {
            this.player = player;
            this.output = output;
            this.networkId = networkId;
            this.channel = channel;
        }

        void close() {
            player.closeContainer();
            channel.finishAndReleaseAll();
        }
    }

    private static final class CapturingBenchFactory extends AbstractUIFactory<PosGuiData> {

        CraftingOutputSlot output;

        CapturingBenchFactory() {
            super(MetaTileEntityGuiFactory.INSTANCE.getFactoryName());
        }

        @Override
        public ModularPanel createPanel(PosGuiData data, PanelSyncManager sync, UISettings settings) {
            ModularPanel panel = MetaTileEntityGuiFactory.INSTANCE.createPanel(data, sync, settings);
            output = findOutput(panel);
            return panel;
        }

        @Override
        public IGuiHolder<PosGuiData> getGuiHolder(PosGuiData data) {
            return MetaTileEntityGuiFactory.INSTANCE.getGuiHolder(data);
        }

        @Override
        public void writeGuiData(PosGuiData data, PacketBuffer buffer) {
            MetaTileEntityGuiFactory.INSTANCE.writeGuiData(data, buffer);
        }

        @Override
        public PosGuiData readGuiData(EntityPlayer player, PacketBuffer buffer) {
            return MetaTileEntityGuiFactory.INSTANCE.readGuiData(player, buffer);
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
                UUID.fromString("6d4c858e-d03b-405a-be17-14df69047fed"), "GTGameTestCover"),
                new PlayerInteractionManager(test.world()));
        BlockPos abs = test.absolute(pos);
        player.setPosition(abs.getX() + 0.5, abs.getY(), abs.getZ() + 0.5);
        NetworkManager network = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(network);
        try {
            network.setConnectionState(EnumConnectionState.PLAY);
            NetworkDispatcher.allocAndSet(network, server.getPlayerList());
            new NetHandlerPlayServer(server, network, player);
            var factory = new CapturingCoverFactory();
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

    private static CoverItemFilter addFilter(MetaTileEntity machine, EnumFacing side, ItemFilterMode mode,
                                             ItemStack stack) {
        var def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_filter"));
        var cover = (CoverItemFilter) def.createCover(machine, side);
        machine.addCover(side, cover);
        var filter = new SimpleItemFilter(MetaItems.ITEM_FILTER.getStackForm());
        filter.getFilterReader().setIgnoreDamage(false);
        filter.getFilterReader().setStackInSlot(0, stack);
        cover.getFilterContainer().setFilter(filter);
        cover.setFilterMode(mode);
        return cover;
    }

    private static void setStickGrid(IWorkbenchHolder holder) {
        var grid = holder.getCraftingGrid();
        for (int i = 0; i < grid.getSlots(); i++) grid.setStackInSlot(i, ItemStack.EMPTY);
        grid.setStackInSlot(0, new ItemStack(Blocks.PLANKS));
        grid.setStackInSlot(3, new ItemStack(Blocks.PLANKS));
    }

    private static void fillPlayer(EntityPlayer player, int skipSlot) {
        for (int i = 0; i < player.inventory.mainInventory.size(); i++) {
            player.inventory.setInventorySlotContents(i, i == skipSlot ? ItemStack.EMPTY :
                    new ItemStack(Blocks.STONE, 64));
        }
    }

    private static ItemStack copyCount(ItemStack stack, int count) {
        ItemStack copy = stack.copy();
        copy.setCount(count);
        return copy;
    }

    private static int countItem(IItemHandler handler, Item item) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty() && stack.getItem() == item) total += stack.getCount();
        }
        return total;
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
        if (widget instanceof CraftingOutputSlot slot) return slot;
        for (IWidget child : widget.getChildren()) {
            CraftingOutputSlot found = findOutput(child);
            if (found != null) return found;
        }
        return null;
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
