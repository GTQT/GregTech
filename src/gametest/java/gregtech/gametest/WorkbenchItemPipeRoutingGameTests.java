package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.impl.ItemHandlerDelegate;
import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverHolder;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.mui.factory.CoverGuiFactory;
import gregtech.api.mui.sync.PagedWidgetSyncHandler;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.GTLog;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverCraftingTable;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityBuffer;
import gregtech.common.metatileentities.workbench.IWorkbenchHolder;
import gregtech.common.mui.widget.workbench.CraftingOutputSlot;
import gregtech.common.pipelike.itempipe.BlockItemPipe;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
import gregtech.common.pipelike.itempipe.net.ItemPipeNet;
import gregtech.common.pipelike.itempipe.net.ItemRoutePath;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.block.BlockHopper;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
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
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.api.IGuiHolder;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.factory.AbstractUIFactory;
import com.cleanroommc.modularui.factory.GuiManager;
import com.cleanroommc.modularui.factory.SidedPosGuiData;
import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

public final class WorkbenchItemPipeRoutingGameTests {

    private static final int OPEN_GUI_PACKET = 3;
    private static final int PIPE_CHAIN_LENGTH = 7;
    private static final BlockPos BASE = new BlockPos(3, 1, 5);
    private static final BlockPos WEST_PIPE_BASE = new BlockPos(10, 1, 5);

    private WorkbenchItemPipeRoutingGameTests() {}

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPathA1ContainerReturnRemoteVoiding(GTGameTestHelper test) {
        runPathA1ContainerReturn(test, false, "item_voiding", "PathA1_Workbench_Voiding");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPathA1ContainerReturnRemoteAdvancedVoiding(GTGameTestHelper test) {
        runPathA1ContainerReturn(test, false, "item_voiding.advanced", "PathA1_Workbench_AdvVoiding");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPathA1ContainerReturnRemoteVoiding(GTGameTestHelper test) {
        runPathA1ContainerReturn(test, true, "item_voiding", "PathA1_Cover_Voiding");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPathA1ContainerReturnRemoteAdvancedVoiding(GTGameTestHelper test) {
        runPathA1ContainerReturn(test, true, "item_voiding.advanced", "PathA1_Cover_AdvVoiding");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPathA2ShiftCraftRemoteVoiding(GTGameTestHelper test) {
        runPathA2ShiftCraft(test, false, "item_voiding", "PathA2_Workbench_Voiding");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPathA2ShiftCraftRemoteAdvancedVoiding(GTGameTestHelper test) {
        runPathA2ShiftCraft(test, false, "item_voiding.advanced", "PathA2_Workbench_AdvVoiding");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPathA2ShiftCraftRemoteVoiding(GTGameTestHelper test) {
        runPathA2ShiftCraft(test, true, "item_voiding", "PathA2_Cover_Voiding");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPathA2ShiftCraftRemoteAdvancedVoiding(GTGameTestHelper test) {
        runPathA2ShiftCraft(test, true, "item_voiding.advanced", "PathA2_Cover_AdvVoiding");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPathBDualFacedSameChestNoDuplication(GTGameTestHelper test) {
        runChestShiftScenario(test, false, true, false, "PathB_Workbench_DualFaceTight");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPathBDualFacedSameChestNoDuplication(GTGameTestHelper test) {
        runChestShiftScenario(test, true, true, false, "PathB_Cover_DualFaceTight");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchControlSingleFaceChestRejectsCleanly(GTGameTestHelper test) {
        runChestShiftScenario(test, false, false, false, "Control_Workbench_SingleFaceTight");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverControlSingleFaceChestRejectsCleanly(GTGameTestHelper test) {
        runChestShiftScenario(test, true, false, false, "Control_Cover_SingleFaceTight");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchControlDualFacePlentySpaceConserves(GTGameTestHelper test) {
        runChestShiftScenario(test, false, true, true, "Control_Workbench_DualFacePlenty");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverControlDualFacePlentySpaceConserves(GTGameTestHelper test) {
        runChestShiftScenario(test, true, true, true, "Control_Cover_DualFacePlenty");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchControlOrdinaryRemoteBufferContainerReturn(GTGameTestHelper test) {
        runPathA1ContainerReturn(test, false, null, "Control_Workbench_NormalBuffer_ContainerReturn");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverControlOrdinaryRemoteBufferContainerReturn(GTGameTestHelper test) {
        runPathA1ContainerReturn(test, true, null, "Control_Cover_NormalBuffer_ContainerReturn");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchControlOrdinaryRemoteBufferShiftOutput(GTGameTestHelper test) {
        runPathA2ShiftCraft(test, false, null, "Control_Workbench_NormalBuffer_ShiftOutput");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverControlOrdinaryRemoteBufferShiftOutput(GTGameTestHelper test) {
        runPathA2ShiftCraft(test, true, null, "Control_Cover_NormalBuffer_ShiftOutput");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void manualInsertAndVanillaHopperStillVoidThroughOrdinaryItemPipe(GTGameTestHelper test) {
        BlockPos benchBase = new BlockPos(3, 1, 3);
        BlockPos coverBase = new BlockPos(3, 1, 7);
        BlockPos hopperBase = new BlockPos(3, 1, 11);

        IWorkbenchHolder bench = placeHolder(test, benchBase, false);
        BufferPipeRig benchRig = buildRemoteBufferPipeRig(test, benchBase, EnumFacing.EAST, "item_voiding");

        IWorkbenchHolder cover = placeHolder(test, coverBase, true);
        BufferPipeRig coverRig = buildRemoteBufferPipeRig(test, coverBase, EnumFacing.EAST, "item_voiding");

        test.setBlock(hopperBase, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.EAST));
        BufferPipeRig hopperRig = buildRemoteBufferPipeRig(test, hopperBase, EnumFacing.EAST, "item_voiding");
        TileEntityHopper hopper = (TileEntityHopper) test.tile(hopperBase);

        int groundBefore = countGroundEntities(test);
        boolean[] manualDone = new boolean[1];

        test.runAtTick(2, () -> {
            verifyPipeRigReady(test, benchRig.entryPipe, EnumFacing.WEST, benchRig.remotePos, 1, "Manual_Workbench");
            verifyPipeRigReady(test, coverRig.entryPipe, EnumFacing.WEST, coverRig.remotePos, 1, "Manual_Cover");
            verifyPipeRigReady(test, hopperRig.entryPipe, EnumFacing.WEST, hopperRig.remotePos, 1, "Hopper_Voiding");

            verifyManualConnectedInsert(test, benchBase, false, benchRig, new ItemStack(Blocks.COBBLESTONE, 3), 0,
                    "Manual_Workbench_Voiding");
            verifyManualConnectedInsert(test, coverBase, true, coverRig, new ItemStack(Blocks.COBBLESTONE, 3), 0,
                    "Manual_Cover_Voiding");

            hopper.setInventorySlotContents(0, new ItemStack(Items.GOLD_INGOT, 1));
            manualDone[0] = true;
        });

        test.succeedWhen(() -> {
            if (!manualDone[0] || !hopper.getStackInSlot(0).isEmpty()) {
                return false;
            }
            int remoteGold = countByItem(hopperRig.remoteBuffer.getExportItems(), Items.GOLD_INGOT);
            int groundAfter = countGroundEntities(test);
            GTLog.logger.info(
                    "[GT69 SnapshotB Control_ManualAndHopperVoiding] benchRemoteItems={}, coverRemoteItems={}, hopperSlot0={}, hopperRemoteGold={}, ground={}->{}",
                    countAllItems(benchRig.remoteBuffer.getExportItems()),
                    countAllItems(coverRig.remoteBuffer.getExportItems()),
                    hopper.getStackInSlot(0).getCount(), remoteGold, groundBefore, groundAfter);
            test.assertEquals(0, remoteGold,
                    "Vanilla hopper push through ordinary item pipe into remote CoverItemVoiding must void without storing");
            test.assertEquals(groundBefore, groundAfter, "Unexpected ground drop during manual/hopper voiding control");
            return true;
        });
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPositiveInternalEmptySlotContainerReturn(GTGameTestHelper test) {
        runPositiveInternalEmptySlotContainerReturn(test, false, "Pos1_Workbench_InternalBucketReturn");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPositiveInternalEmptySlotContainerReturn(GTGameTestHelper test) {
        runPositiveInternalEmptySlotContainerReturn(test, true, "Pos1_Cover_InternalBucketReturn");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPositivePipeBeforeDirectSafeChestShiftOutput(GTGameTestHelper test) {
        runPositivePipeBeforeDirectSafeChest(test, false, "Pos2_Workbench_PipeBeforeDirectChest");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPositivePipeBeforeDirectSafeChestShiftOutput(GTGameTestHelper test) {
        runPositivePipeBeforeDirectSafeChest(test, true, "Pos2_Cover_PipeBeforeDirectChest");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPositivePlayerEmptySlotContainerReturn(GTGameTestHelper test) {
        runPositivePlayerEmptySlotContainerReturn(test, false, "Pos3a_Workbench_PlayerBagBucketReturn");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPositivePlayerEmptySlotContainerReturn(GTGameTestHelper test) {
        runPositivePlayerEmptySlotContainerReturn(test, true, "Pos3a_Cover_PlayerBagBucketReturn");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPositiveInternalEmptySlotShiftOutput(GTGameTestHelper test) {
        runPositiveInternalEmptySlotShiftOutput(test, false, "Pos3b_Workbench_InternalShiftOutput");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPositiveInternalEmptySlotShiftOutput(GTGameTestHelper test) {
        runPositiveInternalEmptySlotShiftOutput(test, true, "Pos3b_Cover_InternalShiftOutput");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPositiveManualPickupToOrdinaryRemoteBuffer(GTGameTestHelper test) {
        runPositiveManualPickupToOrdinaryRemoteBuffer(test, false, "Pos4_Workbench_ManualToNormalBuffer");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPositiveManualPickupToOrdinaryRemoteBuffer(GTGameTestHelper test) {
        runPositiveManualPickupToOrdinaryRemoteBuffer(test, true, "Pos4_Cover_ManualToNormalBuffer");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void workbenchPositivePipeEntryFilterManualVsAuto(GTGameTestHelper test) {
        runPositivePipeEntryFilterControl(test, false, "Pos5_Workbench_PipeEntryFilter");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void coverPositivePipeEntryFilterManualVsAuto(GTGameTestHelper test) {
        runPositivePipeEntryFilterControl(test, true, "Pos5_Cover_PipeEntryFilter");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void pipeMountedCoverCraftingTableOrdinaryRemoteBuffer(GTGameTestHelper test) {
        runPositivePipeMountedCover(test, null, "Pos6_PipeMountedCover_NormalBuffer");
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void pipeMountedCoverCraftingTableRemoteVoiding(GTGameTestHelper test) {
        runPositivePipeMountedCover(test, "item_voiding", "Pos6_PipeMountedCover_RemoteVoiding");
    }

    private static void runPathA1ContainerReturn(GTGameTestHelper test, boolean useCover,
                                                 String voidCoverId, String label) {
        MetaTileEntityBuffer milkSupply = placeMilkSupplyBuffer(test, BASE.west());
        IWorkbenchHolder holder = placeHolder(test, BASE, useCover);
        setupMilkCoinInventory(holder);
        BufferPipeRig rig = buildRemoteBufferPipeRig(test, BASE, EnumFacing.EAST, voidCoverId);

        int craftedBefore = holder.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            int routeCount = verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 1, label);
            runIO(() -> withHolderUI(test, BASE, useCover, (player, output, netId, channel) -> {
                ItemStack preview = output.getIngredient().copy();
                test.assertTrue(!preview.isEmpty(), label + ": missing chocolate coin recipe");
                int connectedSlots = holder.getConnectedInventory().getSlots();
                test.assertTrue(connectedSlots < 18,
                        label + ": remote buffer unexpectedly inside workbench BFS (connectedSlots=" + connectedSlots + ")");

                fillPlayerWithStone(player, -1);
                player.openContainer.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, false);

                PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
                ItemStackHandler internal = holder.getInternalInventory();
                ItemStack cursor = player.inventory.getItemStack();
                int milkAfter = countByItem(milkSupply.getExportItems(), Items.MILK_BUCKET);
                int bucketSupply = countByItem(milkSupply.getExportItems(), Items.BUCKET);
                int bucketInternal = countByItem(internal, Items.BUCKET);
                int bucketTool = countByItem(holder.getToolInventory(), Items.BUCKET);
                int bucketPlayer = countByItem(playerInv, Items.BUCKET);
                int bucketRemote = countByItem(rig.remoteBuffer.getExportItems(), Items.BUCKET);
                int totalEmptyBuckets = bucketSupply + bucketInternal + bucketTool + bucketPlayer + bucketRemote;
                int cocoaAfter = internal.getStackInSlot(0).getCount();
                int foilAfter = internal.getStackInSlot(1).getCount();
                int sugarAfter = internal.getStackInSlot(3).getCount();
                int craftedAfter = holder.getItemsCrafted();
                int craftedDelta = craftedAfter - craftedBefore;
                int groundAfter = countGroundEntities(test);

                String metrics = String.format(
                        "[GT69 SnapshotB %s] cover=%s holder=%s routeCount=%d connectedSlots=%d " +
                                "milk=1->%d emptyBuckets=%d(remote=%d,supply=%d,internal=%d,tool=%d,player=%d) " +
                                "cocoa=2->%d foil=2->%d sugar=2->%d cursor=%dx%s crafted=%d->%d(delta=%d) ground=%d->%d",
                        label, voidCoverId == null ? "none" : voidCoverId,
                        useCover ? "CoverCraftingTable" : "MetaTileEntityWorkbench",
                        routeCount, connectedSlots,
                        milkAfter, totalEmptyBuckets, bucketRemote, bucketSupply, bucketInternal, bucketTool, bucketPlayer,
                        cocoaAfter, foilAfter, sugarAfter,
                        cursor.getCount(), cursor.isEmpty() ? "EMPTY" : cursor.getItem().getRegistryName(),
                        craftedBefore, craftedAfter, craftedDelta, groundBefore, groundAfter);
                GTLog.logger.info(metrics);

                boolean cleanlyRejected = craftedDelta == 0 && cursor.isEmpty() && milkAfter == 1 &&
                        totalEmptyBuckets == 0 && cocoaAfter == 2 && foilAfter == 2 && sugarAfter == 2 &&
                        countAllItems(rig.remoteBuffer.getExportItems()) == 0;

                test.assertEquals(0, countAllItems(holder.getToolInventory()),
                        label + ": tool inventory must stay empty | " + metrics);
                test.assertEquals(groundBefore, groundAfter,
                        label + ": unexpected ground item drop | " + metrics);
                test.assertTrue(cleanlyRejected,
                        label + ": expected clean rejection when only destination is ordinary item pipe | " + metrics);
                player.inventory.setItemStack(ItemStack.EMPTY);
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void runPathA2ShiftCraft(GTGameTestHelper test, boolean useCover,
                                            String voidCoverId, String label) {
        IWorkbenchHolder holder = placeHolder(test, BASE, useCover);
        setupPlankInventory(holder, 3);
        BufferPipeRig rig = buildRemoteBufferPipeRig(test, BASE, EnumFacing.EAST, voidCoverId);

        int craftedBefore = holder.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            int routeCount = verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 1, label);
            runIO(() -> withHolderUI(test, BASE, useCover, (player, output, netId, channel) -> {
                ItemStack preview = output.getIngredient().copy();
                test.assertEquals(Items.STICK, preview.getItem(), label + ": missing stick recipe");
                int perCraft = preview.getCount();
                int connectedSlots = holder.getConnectedInventory().getSlots();
                test.assertTrue(connectedSlots > 0 && connectedSlots < 9,
                        label + ": unexpected connectedSlots=" + connectedSlots + " (expected only pipe handlers)");

                fillPlayerWithStone(player, -1);
                player.openContainer.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

                PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
                Item plankItem = Item.getItemFromBlock(Blocks.PLANKS);
                int planksAfter = countByItem(holder.getInternalInventory(), plankItem);
                int internalSticks = countByItem(holder.getInternalInventory(), Items.STICK);
                int toolItems = countAllItems(holder.getToolInventory());
                int playerSticks = countByItem(playerInv, Items.STICK);
                int remoteSticks = countByItem(rig.remoteBuffer.getExportItems(), Items.STICK);
                int totalSticks = internalSticks + playerSticks + remoteSticks;
                int craftedAfter = holder.getItemsCrafted();
                int craftedDelta = craftedAfter - craftedBefore;
                int groundAfter = countGroundEntities(test);

                String metrics = String.format(
                        "[GT69 SnapshotB %s] cover=%s holder=%s perCraft=%d routeCount=%d connectedSlots=%d " +
                                "planks=3->%d sticks=%d(remote=%d,internal=%d,player=%d) toolItems=%d " +
                                "cursor=%d crafted=%d->%d(delta=%d) ground=%d->%d",
                        label, voidCoverId == null ? "none" : voidCoverId,
                        useCover ? "CoverCraftingTable" : "MetaTileEntityWorkbench",
                        perCraft, routeCount, connectedSlots,
                        planksAfter, totalSticks, remoteSticks, internalSticks, playerSticks, toolItems,
                        player.inventory.getItemStack().getCount(), craftedBefore, craftedAfter, craftedDelta,
                        groundBefore, groundAfter);
                GTLog.logger.info(metrics);

                boolean cleanlyRejected = craftedDelta == 0 && planksAfter == 3 && totalSticks == 0 &&
                        countAllItems(rig.remoteBuffer.getExportItems()) == 0;

                test.assertEquals(0, toolItems, label + ": tool inventory must stay empty | " + metrics);
                test.assertTrue(player.inventory.getItemStack().isEmpty(),
                        label + ": shift-click must leave cursor empty | " + metrics);
                test.assertEquals(groundBefore, groundAfter,
                        label + ": unexpected ground item drop | " + metrics);
                test.assertTrue(cleanlyRejected,
                        label + ": expected clean rejection when only output route is ordinary item pipe | " + metrics);
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void runChestShiftScenario(GTGameTestHelper test, boolean useCover,
                                              boolean dualFace, boolean plentySpace, String label) {
        IWorkbenchHolder holder = placeHolder(test, BASE, useCover);
        setupPlankInventory(holder, 3);
        ChestPipeRig rig = buildRemoteVanillaChestPipeRig(test, BASE, dualFace);

        int expectedRoutes = dualFace ? 2 : 1;
        int craftedBefore = holder.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            int routeCount = verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, expectedRoutes,
                    label);
            runIO(() -> withHolderUI(test, BASE, useCover, (player, output, netId, channel) -> {
                ItemStack preview = output.getIngredient().copy();
                test.assertEquals(Items.STICK, preview.getItem(), label + ": missing stick recipe");
                int perCraft = preview.getCount();
                test.assertTrue(perCraft >= 2 && (perCraft % 2 == 0),
                        label + ": expected even stick output >= 2, got " + perCraft);

                int connectedSlots = holder.getConnectedInventory().getSlots();
                test.assertTrue(connectedSlots > 0 && connectedSlots < 27,
                        label + ": remote vanilla chest unexpectedly in workbench BFS (connectedSlots=" +
                                connectedSlots + ")");

                int remainingCap = plentySpace ? perCraft : (perCraft / 2);
                int initialSticks = 64 - remainingCap;
                for (int slot = 1; slot < 27; slot++) {
                    rig.remoteChest.setInventorySlotContents(slot, new ItemStack(Blocks.COBBLESTONE, 64));
                }
                rig.remoteChest.setInventorySlotContents(0, new ItemStack(Items.STICK, initialSticks));

                fillPlayerWithStone(player, -1);
                player.openContainer.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

                PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
                IItemHandler chestInv = new InvWrapper(rig.remoteChest);
                Item plankItem = Item.getItemFromBlock(Blocks.PLANKS);
                int planksAfter = countByItem(holder.getInternalInventory(), plankItem);
                int chestSticksAfter = countByItem(chestInv, Items.STICK);
                int internalSticks = countByItem(holder.getInternalInventory(), Items.STICK);
                int playerSticks = countByItem(playerInv, Items.STICK);
                int toolItems = countAllItems(holder.getToolInventory());
                int craftedAfter = holder.getItemsCrafted();
                int craftedDelta = craftedAfter - craftedBefore;
                int gainedSticks = (chestSticksAfter - initialSticks) + internalSticks + playerSticks;
                int groundAfter = countGroundEntities(test);

                String metrics = String.format(
                        "[GT69 SnapshotB %s] holder=%s dualFace=%s plentySpace=%s perCraft=%d initialSticks=%d " +
                                "routeCount=%d connectedSlots=%d planks=3->%d chestSticks=%d->%d " +
                                "internalSticks=%d playerSticks=%d gainedSticks=%d toolItems=%d " +
                                "cursor=%d crafted=%d->%d(delta=%d) ground=%d->%d",
                        label, useCover ? "CoverCraftingTable" : "MetaTileEntityWorkbench",
                        dualFace, plentySpace, perCraft, initialSticks, routeCount, connectedSlots,
                        planksAfter, initialSticks, chestSticksAfter, internalSticks, playerSticks, gainedSticks,
                        toolItems, player.inventory.getItemStack().getCount(),
                        craftedBefore, craftedAfter, craftedDelta, groundBefore, groundAfter);
                GTLog.logger.info(metrics);

                test.assertEquals(0, toolItems, label + ": tool inventory must stay empty | " + metrics);
                test.assertTrue(player.inventory.getItemStack().isEmpty(),
                        label + ": shift-click must leave cursor empty | " + metrics);
                test.assertEquals(groundBefore, groundAfter,
                        label + ": unexpected ground item drop | " + metrics);

                boolean cleanlyRejected = craftedDelta == 0 && planksAfter == 3 &&
                        chestSticksAfter == initialSticks && internalSticks == 0 && playerSticks == 0;
                test.assertTrue(cleanlyRejected,
                        label + ": expected clean rejection without pipe writes or duplication | " + metrics);
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void runPositiveInternalEmptySlotContainerReturn(GTGameTestHelper test, boolean useCover,
                                                                    String label) {
        MetaTileEntityBuffer milkSupply = placeMilkSupplyBuffer(test, BASE.west());
        IWorkbenchHolder holder = placeHolder(test, BASE, useCover);
        setupMilkCoinInventory(holder);
        holder.getInternalInventory().setStackInSlot(4, ItemStack.EMPTY);
        BufferPipeRig rig = buildRemoteBufferPipeRig(test, BASE, EnumFacing.EAST, null);

        int craftedBefore = holder.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 1, label);
            runIO(() -> withHolderUI(test, BASE, useCover, (player, output, netId, channel) -> {
                ItemStack preview = output.getIngredient().copy();
                test.assertTrue(!preview.isEmpty(), label + ": missing chocolate coin recipe");
                fillPlayerWithStone(player, -1);
                player.openContainer.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, false);

                ItemStackHandler internal = holder.getInternalInventory();
                int internalBuckets = countByItem(internal, Items.BUCKET);
                int remoteItems = countAllItems(rig.remoteBuffer.getExportItems());
                int milkAfter = countByItem(milkSupply.getExportItems(), Items.MILK_BUCKET);
                int craftedDelta = holder.getItemsCrafted() - craftedBefore;
                int groundAfter = countGroundEntities(test);

                GTLog.logger.info(
                        "[GT69 SnapshotB {}] milk=1->{} internalBuckets={} remoteItems={} craftedDelta={} ground={}->{}",
                        label, milkAfter, internalBuckets, remoteItems, craftedDelta, groundBefore, groundAfter);
                test.assertEquals(preview.getCount(), craftedDelta, label + ": craft must succeed");
                test.assertTrue(ItemStack.areItemStacksEqual(preview, player.inventory.getItemStack()),
                        label + ": cursor must hold chocolate coin");
                test.assertEquals(0, milkAfter, label + ": milk bucket must be consumed");
                test.assertEquals(1, internal.getStackInSlot(0).getCount(), label + ": cocoa dust count mismatch");
                test.assertEquals(1, internal.getStackInSlot(1).getCount(), label + ": gold foil count mismatch");
                test.assertEquals(1, internal.getStackInSlot(3).getCount(), label + ": sugar count mismatch");
                test.assertEquals(1, internalBuckets, label + ": internal inventory must receive exact 1 empty bucket");
                test.assertEquals(0, remoteItems, label + ": remote buffer behind pipe must remain empty");
                test.assertEquals(groundBefore, groundAfter, label + ": unexpected ground item drop");
                player.inventory.setItemStack(ItemStack.EMPTY);
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void runPositivePipeBeforeDirectSafeChest(GTGameTestHelper test, boolean useCover, String label) {
        // Place pipe on WEST (EnumFacing index 4) and direct safe chest on EAST (index 5) so pipe is scanned FIRST.
        IWorkbenchHolder holder = placeHolder(test, WEST_PIPE_BASE, useCover);
        setupPlankInventory(holder, 3);

        BlockPos safeChestPos = WEST_PIPE_BASE.east();
        test.setBlock(safeChestPos, Blocks.CHEST.getDefaultState());
        TileEntityChest safeChest = (TileEntityChest) test.tile(safeChestPos);

        BufferPipeRig rig = buildRemoteBufferPipeRig(test, WEST_PIPE_BASE, EnumFacing.WEST, null);

        int craftedBefore = holder.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeRigReady(test, rig.entryPipe, EnumFacing.EAST, rig.remotePos, 1, label);
            runIO(() -> withHolderUI(test, WEST_PIPE_BASE, useCover, (player, output, netId, channel) -> {
                ItemStack preview = output.getIngredient().copy();
                test.assertEquals(Items.STICK, preview.getItem(), label + ": missing stick recipe");
                int perCraft = preview.getCount();

                ItemHandlerList connected = holder.getConnectedInventory();
                IItemHandler entryPipeCap = rig.entryPipe.getCapability(
                        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.EAST);
                int pipeIndex = -1;
                int chestIndex = -1;
                int idx = 0;
                for (IItemHandler child : connected.getBackingHandlers()) {
                    if (pipeIndex < 0 && child instanceof ItemHandlerDelegate del && del.delegate == entryPipeCap) {
                        pipeIndex = idx;
                    }
                    if (chestIndex < 0 && child.getSlots() == 27) {
                        chestIndex = idx;
                    }
                    idx++;
                }
                test.assertTrue(pipeIndex >= 0, label + ": entry pipe handler must be visible in connected inventory");
                test.assertTrue(chestIndex > pipeIndex,
                        label + ": pipe must appear BEFORE direct safe chest in scan order (pipeIndex=" +
                                pipeIndex + ", chestIndex=" + chestIndex + ")");
                test.assertTrue(connected.getSlots() >= 28 && connected.getSlots() < 36,
                        label + ": expected pipe + 27-slot direct chest only (connectedSlots=" +
                                connected.getSlots() + ")");

                fillPlayerWithStone(player, -1);
                player.openContainer.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

                int planksAfter = countByItem(holder.getInternalInventory(), Item.getItemFromBlock(Blocks.PLANKS));
                int safeChestSticks = countByItem(new InvWrapper(safeChest), Items.STICK);
                int remoteItems = countAllItems(rig.remoteBuffer.getExportItems());
                int craftedDelta = holder.getItemsCrafted() - craftedBefore;
                int groundAfter = countGroundEntities(test);

                GTLog.logger.info(
                        "[GT69 SnapshotB {}] pipeIdx={} chestIdx={} connectedSlots={} planks=3->{} safeChestSticks={} remoteItems={} craftedDelta={} ground={}->{}",
                        label, pipeIndex, chestIndex, connected.getSlots(), planksAfter, safeChestSticks, remoteItems,
                        craftedDelta, groundBefore, groundAfter);
                test.assertEquals(perCraft, craftedDelta, label + ": shift-craft must succeed into direct safe chest");
                test.assertEquals(1, planksAfter, label + ": exact 2 planks must be consumed");
                test.assertEquals(perCraft, safeChestSticks, label + ": direct safe chest must receive crafted sticks");
                test.assertEquals(0, remoteItems, label + ": remote buffer behind pipe must remain empty");
                test.assertTrue(player.inventory.getItemStack().isEmpty(), label + ": cursor must remain empty");
                test.assertEquals(groundBefore, groundAfter, label + ": unexpected ground item drop");
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void runPositivePlayerEmptySlotContainerReturn(GTGameTestHelper test, boolean useCover,
                                                                  String label) {
        MetaTileEntityBuffer milkSupply = placeMilkSupplyBuffer(test, BASE.west());
        IWorkbenchHolder holder = placeHolder(test, BASE, useCover);
        setupMilkCoinInventory(holder);
        BufferPipeRig rig = buildRemoteBufferPipeRig(test, BASE, EnumFacing.EAST, null);

        int craftedBefore = holder.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 1, label);
            runIO(() -> withHolderUI(test, BASE, useCover, (player, output, netId, channel) -> {
                ItemStack preview = output.getIngredient().copy();
                test.assertTrue(!preview.isEmpty(), label + ": missing chocolate coin recipe");
                fillPlayerWithStone(player, 0);
                player.openContainer.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, false);

                PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
                ItemStackHandler internal = holder.getInternalInventory();
                int playerBuckets = countByItem(playerInv, Items.BUCKET);
                int internalBuckets = countByItem(internal, Items.BUCKET);
                int remoteItems = countAllItems(rig.remoteBuffer.getExportItems());
                int milkAfter = countByItem(milkSupply.getExportItems(), Items.MILK_BUCKET);
                int craftedDelta = holder.getItemsCrafted() - craftedBefore;
                int groundAfter = countGroundEntities(test);

                GTLog.logger.info(
                        "[GT69 SnapshotB {}] milk=1->{} playerBuckets={} internalBuckets={} remoteItems={} craftedDelta={} ground={}->{}",
                        label, milkAfter, playerBuckets, internalBuckets, remoteItems, craftedDelta,
                        groundBefore, groundAfter);
                test.assertEquals(preview.getCount(), craftedDelta, label + ": craft must succeed into player bag");
                test.assertTrue(ItemStack.areItemStacksEqual(preview, player.inventory.getItemStack()),
                        label + ": cursor must hold chocolate coin");
                test.assertEquals(0, milkAfter, label + ": milk bucket must be consumed");
                test.assertEquals(1, internal.getStackInSlot(0).getCount(), label + ": cocoa dust count mismatch");
                test.assertEquals(1, internal.getStackInSlot(1).getCount(), label + ": gold foil count mismatch");
                test.assertEquals(1, internal.getStackInSlot(3).getCount(), label + ": sugar count mismatch");
                test.assertEquals(1, playerBuckets, label + ": player inventory must receive exact 1 empty bucket");
                test.assertEquals(0, internalBuckets, label + ": internal inventory must hold 0 buckets");
                test.assertEquals(0, remoteItems, label + ": remote buffer behind pipe must remain empty");
                test.assertEquals(groundBefore, groundAfter, label + ": unexpected ground item drop");
                player.inventory.setItemStack(ItemStack.EMPTY);
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void runPositiveInternalEmptySlotShiftOutput(GTGameTestHelper test, boolean useCover,
                                                                String label) {
        IWorkbenchHolder holder = placeHolder(test, BASE, useCover);
        setupPlankInventory(holder, 3);
        holder.getInternalInventory().setStackInSlot(1, ItemStack.EMPTY);
        BufferPipeRig rig = buildRemoteBufferPipeRig(test, BASE, EnumFacing.EAST, null);

        int craftedBefore = holder.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 1, label);
            runIO(() -> withHolderUI(test, BASE, useCover, (player, output, netId, channel) -> {
                ItemStack preview = output.getIngredient().copy();
                test.assertEquals(Items.STICK, preview.getItem(), label + ": missing stick recipe");
                int perCraft = preview.getCount();

                fillPlayerWithStone(player, -1);
                player.openContainer.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

                PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
                int planksAfter = countByItem(holder.getInternalInventory(), Item.getItemFromBlock(Blocks.PLANKS));
                int internalSticks = countByItem(holder.getInternalInventory(), Items.STICK);
                int playerSticks = countByItem(playerInv, Items.STICK);
                int remoteItems = countAllItems(rig.remoteBuffer.getExportItems());
                int craftedDelta = holder.getItemsCrafted() - craftedBefore;
                int groundAfter = countGroundEntities(test);

                GTLog.logger.info(
                        "[GT69 SnapshotB {}] planks=3->{} internalSticks={} playerSticks={} remoteItems={} craftedDelta={} ground={}->{}",
                        label, planksAfter, internalSticks, playerSticks, remoteItems, craftedDelta,
                        groundBefore, groundAfter);
                test.assertEquals(perCraft, craftedDelta, label + ": shift-craft must succeed into internal slot");
                test.assertEquals(1, planksAfter, label + ": exact 2 planks must be consumed");
                test.assertEquals(perCraft, internalSticks, label + ": internal inventory must receive exact sticks");
                test.assertEquals(0, playerSticks, label + ": player inventory must hold 0 sticks");
                test.assertEquals(0, remoteItems, label + ": remote buffer behind pipe must remain empty");
                test.assertTrue(player.inventory.getItemStack().isEmpty(), label + ": cursor must remain empty");
                test.assertEquals(groundBefore, groundAfter, label + ": unexpected ground item drop");
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void runPositiveManualPickupToOrdinaryRemoteBuffer(GTGameTestHelper test, boolean useCover,
                                                                      String label) {
        placeHolder(test, BASE, useCover);
        BufferPipeRig rig = buildRemoteBufferPipeRig(test, BASE, EnumFacing.EAST, null);
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 1, label);
            verifyManualConnectedInsert(test, BASE, useCover, rig, new ItemStack(Blocks.COBBLESTONE, 3), 3, label);
            int groundAfter = countGroundEntities(test);
            GTLog.logger.info("[GT69 SnapshotB {}] remoteCobble={} ground={}->{}",
                    label, countByItem(rig.remoteBuffer.getExportItems(), Item.getItemFromBlock(Blocks.COBBLESTONE)),
                    groundBefore, groundAfter);
            test.assertEquals(groundBefore, groundAfter, label + ": unexpected ground item drop");
        });
        test.succeedWhen(() -> true);
    }

    private static void runPositivePipeEntryFilterControl(GTGameTestHelper test, boolean useCover, String label) {
        IWorkbenchHolder holder = placeHolder(test, BASE, useCover);
        setupPlankInventory(holder, 3);
        BufferPipeRig rig = buildRemoteBufferPipeRig(test, BASE, EnumFacing.EAST, null);
        int craftedBefore = holder.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 1, label);
            attachPipeFilter(rig.entryPipe, EnumFacing.WEST, ItemFilterMode.FILTER_INSERT, new ItemStack(Items.STICK));
            TileEntityItemPipe liveEntry = (TileEntityItemPipe) test.tile(BASE.east());
            IItemHandler filteredCap = liveEntry.getCapability(
                    CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);
            test.assertTrue(filteredCap != null && !(filteredCap instanceof ItemNetHandler),
                    label + ": entry pipe WEST cap must be wrapped by CoverItemFilter");
            test.assertTrue(ItemHandlerDelegate.unwrapTransparent(filteredCap) instanceof ItemNetHandler,
                    label + ": CoverItemFilter wrapper must unwrap to ItemNetHandler");

            runIO(() -> withHolderUI(test, BASE, useCover, (player, output, netId, channel) -> {
                ModularContainer container = (ModularContainer) player.openContainer;
                PanelSyncManager panel = container.getSyncManager().getMainPSM();
                ((PagedWidgetSyncHandler) panel.findSyncHandlerNullable("page_controller", 0)).setPage(1, false);
                container.detectAndSendChanges();
                int firstConnectedSlot = findFirstConnectedSlot(container, panel, label);

                player.inventory.setItemStack(new ItemStack(Blocks.COBBLESTONE, 3));
                container.slotClick(firstConnectedSlot, 0, ClickType.PICKUP, player);
                test.assertEquals(3, player.inventory.getItemStack().getCount(),
                        label + ": disallowed manual item must stay on cursor");
                test.assertEquals(0, countAllItems(rig.remoteBuffer.getExportItems()),
                        label + ": disallowed manual item must not reach remote buffer");

                player.inventory.setItemStack(new ItemStack(Items.STICK, 3));
                container.slotClick(firstConnectedSlot, 0, ClickType.PICKUP, player);
                test.assertTrue(player.inventory.getItemStack().isEmpty(),
                        label + ": allowed manual item must transfer through pipe-entry filter");
                test.assertEquals(3, countByItem(rig.remoteBuffer.getExportItems(), Items.STICK),
                        label + ": remote buffer must receive exact 3 manually inserted sticks");

                fillPlayerWithStone(player, -1);
                container.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

                int planksAfter = countByItem(holder.getInternalInventory(), Item.getItemFromBlock(Blocks.PLANKS));
                int remoteSticks = countByItem(rig.remoteBuffer.getExportItems(), Items.STICK);
                int craftedDelta = holder.getItemsCrafted() - craftedBefore;
                int groundAfter = countGroundEntities(test);

                GTLog.logger.info(
                        "[GT69 SnapshotB {}] manualAllowedSticks=3 planks=3->{} remoteSticks={} craftedDelta={} ground={}->{}",
                        label, planksAfter, remoteSticks, craftedDelta, groundBefore, groundAfter);
                test.assertEquals(3, planksAfter, label + ": automatic shift-craft must not consume planks");
                test.assertEquals(0, craftedDelta, label + ": automatic shift-craft must reject filtered pipe");
                test.assertEquals(3, remoteSticks, label + ": remote buffer must still hold only the 3 manual sticks");
                test.assertEquals(groundBefore, groundAfter, label + ": unexpected ground item drop");
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void runPositivePipeMountedCover(GTGameTestHelper test, String voidCoverId, String label) {
        BlockItemPipe pipeBlock = MetaBlocks.ITEM_PIPES.get(GTValues.MODID)[ItemPipeType.HUGE.ordinal()];
        Material material = selectHighRateMaterial(pipeBlock);

        TileEntityItemPipe initialHost = placePipe(test, BASE, pipeBlock, material);
        initialHost.getUpdatePacket();
        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "crafting_table"));
        CoverCraftingTable cover = (CoverCraftingTable) def.createCover(
                initialHost.getCoverableImplementation(), EnumFacing.UP);
        initialHost.getCoverableImplementation().addCover(EnumFacing.UP, cover);
        TileEntityItemPipe hostPipe = (TileEntityItemPipe) test.tile(BASE);
        test.assertTrue(hostPipe.supportsTicking(), label + ": host pipe must become ticking after attaching cover");
        CoverHolder liveCoverHolder = hostPipe.getCapability(
                GregtechTileCapabilities.CAPABILITY_COVER_HOLDER, EnumFacing.UP);
        test.assertTrue(liveCoverHolder != null && liveCoverHolder.getCoverAtSide(EnumFacing.UP) == cover,
                label + ": host pipe must expose CoverCraftingTable on UP");

        setupPlankInventory(cover, 3);
        BufferPipeRig rig = buildRemoteBufferPipeRig(test, BASE, EnumFacing.EAST, voidCoverId);
        hostPipe.setConnection(EnumFacing.EAST, true, false);

        int craftedBefore = cover.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            TileEntity liveHost = test.tile(BASE);
            test.assertTrue(liveHost instanceof TileEntityItemPipe, label + ": host pipe tile missing");
            TileEntityItemPipe liveHostPipe = (TileEntityItemPipe) liveHost;
            test.assertTrue(liveHostPipe.getItemPipeNet() != null, label + ": host pipe net not initialized");
            test.assertTrue(liveHostPipe.getItemPipeNet() == rig.entryPipe.getItemPipeNet(),
                    label + ": host pipe and adjacent pipe segment must share one ItemPipeNet");
            verifyPipeRigReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 1, label);

            IItemHandler hostPipeEastCap = liveHostPipe.getCapability(
                    CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.EAST);
            IItemHandler adjacentPipeWestCap = rig.entryPipe.getCapability(
                    CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.WEST);

            runIO(() -> withHolderUI(test, BASE, true, (player, output, netId, channel) -> {
                ItemHandlerList connected = cover.getConnectedInventory();
                boolean sawHostPipe = false;
                boolean sawAdjacentPipe = false;
                for (IItemHandler child : connected.getBackingHandlers()) {
                    IItemHandler inner = child instanceof ItemHandlerDelegate del ? del.delegate : child;
                    if (inner == hostPipeEastCap) {
                        sawHostPipe = true;
                    }
                    if (inner == adjacentPipeWestCap) {
                        sawAdjacentPipe = true;
                    }
                }
                test.assertTrue(!sawHostPipe, label + ": host pipe must NOT be scanned into its own connectedInventory");
                test.assertTrue(sawAdjacentPipe, label + ": adjacent 2nd pipe segment must be visible in connectedInventory");
                test.assertTrue(connected.getSlots() > 0 && connected.getSlots() < 9,
                        label + ": remote buffer must stay outside BFS (connectedSlots=" + connected.getSlots() + ")");

                fillPlayerWithStone(player, -1);
                player.openContainer.detectAndSendChanges();
                WorkbenchGameTests.clickOutput(output, netId, player.connection, true);
                int planksAfter = countByItem(cover.getInternalInventory(), Item.getItemFromBlock(Blocks.PLANKS));
                int craftedDelta = cover.getItemsCrafted() - craftedBefore;
                test.assertEquals(3, planksAfter, label + ": auto shift-craft must not consume planks");
                test.assertEquals(0, craftedDelta, label + ": auto shift-craft must reject pipe route");
                test.assertEquals(0, countAllItems(rig.remoteBuffer.getExportItems()),
                        label + ": remote buffer must remain empty after rejected auto shift-craft");

                ModularContainer container = (ModularContainer) player.openContainer;
                PanelSyncManager panel = container.getSyncManager().getMainPSM();
                ((PagedWidgetSyncHandler) panel.findSyncHandlerNullable("page_controller", 0)).setPage(1, false);
                container.detectAndSendChanges();
                int firstConnectedSlot = findFirstConnectedSlot(container, panel, label);
                player.inventory.setItemStack(new ItemStack(Blocks.COBBLESTONE, 3));
                container.slotClick(firstConnectedSlot, 0, ClickType.PICKUP, player);

                int expectedRemote = voidCoverId == null ? 3 : 0;
                int actualRemote = countByItem(rig.remoteBuffer.getExportItems(),
                        Item.getItemFromBlock(Blocks.COBBLESTONE));
                int groundAfter = countGroundEntities(test);

                GTLog.logger.info(
                        "[GT69 SnapshotB {}] voidCover={} sawHost={} sawAdj={} planks=3->{} craftedDelta={} manualCursor={} remoteCobble={} ground={}->{}",
                        label, voidCoverId == null ? "none" : voidCoverId, sawHostPipe, sawAdjacentPipe,
                        planksAfter, craftedDelta, player.inventory.getItemStack().getCount(),
                        actualRemote, groundBefore, groundAfter);
                test.assertTrue(player.inventory.getItemStack().isEmpty(),
                        label + ": manual GUI insert through adjacent pipe must dispose cursor");
                test.assertEquals(expectedRemote, actualRemote,
                        label + ": remote buffer count mismatch after manual GUI insert");
                test.assertEquals(groundBefore, groundAfter, label + ": unexpected ground item drop");
            }));
        });
        test.succeedWhen(() -> true);
    }

    private static void verifyManualConnectedInsert(GTGameTestHelper test, BlockPos holderPos, boolean useCover,
                                                    BufferPipeRig rig, ItemStack toInsert, int expectedRemoteCount,
                                                    String label) {
        runIO(() -> withHolderUI(test, holderPos, useCover, (player, output, netId, channel) -> {
            ModularContainer container = (ModularContainer) player.openContainer;
            PanelSyncManager panel = container.getSyncManager().getMainPSM();
            ((PagedWidgetSyncHandler) panel.findSyncHandlerNullable("page_controller", 0)).setPage(1, false);
            container.detectAndSendChanges();
            int connectedSlot = findFirstConnectedSlot(container, panel, label);
            player.inventory.setItemStack(toInsert.copy());
            container.slotClick(connectedSlot, 0, ClickType.PICKUP, player);
            test.assertTrue(player.inventory.getItemStack().isEmpty(),
                    label + ": manual GUI click into ordinary pipe must dispose cursor");
            test.assertEquals(expectedRemoteCount, countByItem(rig.remoteBuffer.getExportItems(), toInsert.getItem()),
                    label + ": remote buffer count mismatch after manual insert");
        }));
    }

    private static int findFirstConnectedSlot(ModularContainer container, PanelSyncManager panel, String label) {
        return container.inventorySlots.stream()
                .filter(s -> s instanceof ModularSlot m
                        && m.getSlotGroup() == panel.getSlotGroup("connected_inventory") && m.isEnabled())
                .findFirst().orElseThrow(() -> new AssertionError(label + ": no enabled connected_inventory slot"))
                .slotNumber;
    }

    private static BufferPipeRig buildRemoteBufferPipeRig(GTGameTestHelper test, BlockPos origin, EnumFacing direction,
                                                          String voidCoverId) {
        BlockPos remotePos = origin.offset(direction, PIPE_CHAIN_LENGTH + 1);
        MetaTileEntityBuffer remoteBuffer = test.placeMTE(remotePos, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        if (voidCoverId != null) {
            attachVoidCover(remoteBuffer, direction.getOpposite(), voidCoverId);
        }
        TileEntityItemPipe entryPipe = placePipeChain(test, origin, direction, false);
        return new BufferPipeRig(entryPipe, remoteBuffer, remotePos);
    }

    private static ChestPipeRig buildRemoteVanillaChestPipeRig(GTGameTestHelper test, BlockPos origin,
                                                               boolean dualFace) {
        BlockPos remotePos = origin.east(PIPE_CHAIN_LENGTH + 1);
        test.setBlock(remotePos, Blocks.CHEST.getDefaultState());
        TileEntityChest remoteChest = (TileEntityChest) test.tile(remotePos);
        TileEntityItemPipe entryPipe = placePipeChain(test, origin, EnumFacing.EAST, dualFace);
        return new ChestPipeRig(entryPipe, remoteChest, remotePos);
    }

    private static TileEntityItemPipe placePipeChain(GTGameTestHelper test, BlockPos origin, EnumFacing direction,
                                                     boolean dualFace) {
        BlockItemPipe pipeBlock = MetaBlocks.ITEM_PIPES.get(GTValues.MODID)[ItemPipeType.HUGE.ordinal()];
        Material material = selectHighRateMaterial(pipeBlock);
        EnumFacing back = direction.getOpposite();

        TileEntityItemPipe[] chain = new TileEntityItemPipe[PIPE_CHAIN_LENGTH];
        for (int i = 0; i < PIPE_CHAIN_LENGTH; i++) {
            BlockPos pos = origin.offset(direction, i + 1);
            chain[i] = placePipe(test, pos, pipeBlock, material);
        }

        TileEntityItemPipe branchUp = null;
        TileEntityItemPipe branchTop = null;
        if (dualFace) {
            branchUp = placePipe(test, origin.offset(direction, PIPE_CHAIN_LENGTH).up(), pipeBlock, material);
            branchTop = placePipe(test, origin.offset(direction, PIPE_CHAIN_LENGTH + 1).up(), pipeBlock, material);
        }

        // Open connections AFTER all neighboring blocks/pipes are placed so neighborChanged cannot clear wrench opens.
        for (int i = 0; i < PIPE_CHAIN_LENGTH; i++) {
            chain[i].setConnection(back, true, false);
            chain[i].setConnection(direction, true, false);
        }
        if (dualFace) {
            chain[PIPE_CHAIN_LENGTH - 1].setConnection(EnumFacing.UP, true, false);
            branchUp.setConnection(EnumFacing.DOWN, true, false);
            branchUp.setConnection(direction, true, false);
            branchTop.setConnection(back, true, false);
            branchTop.setConnection(EnumFacing.DOWN, true, false);
        }

        return chain[0];
    }

    private static Material selectHighRateMaterial(BlockItemPipe pipeBlock) {
        return pipeBlock.getEnabledMaterials().contains(Materials.Platinum)
                ? Materials.Platinum
                : pipeBlock.getEnabledMaterials().iterator().next();
    }

    private static TileEntityItemPipe placePipe(GTGameTestHelper test, BlockPos pos, BlockItemPipe pipeBlock,
                                                Material material) {
        test.setBlock(pos, pipeBlock.getDefaultState());
        TileEntityItemPipe pipe = (TileEntityItemPipe) test.tile(pos);
        pipe.setPipeData(pipeBlock, ItemPipeType.HUGE, material);
        return pipe;
    }

    private static int verifyPipeRigReady(GTGameTestHelper test, TileEntityItemPipe entryPipe, EnumFacing entryFace,
                                          BlockPos expectedRemoteRelPos, int expectedRoutes, String label) {
        test.assertTrue(entryPipe.isConnected(entryFace),
                label + ": entry pipe " + entryFace + " face must be wrench-opened toward workbench/cover");
        test.assertTrue(!entryPipe.isFaceBlocked(entryFace),
                label + ": entry pipe " + entryFace + " face must not be blocked");
        test.assertTrue(entryPipe.getNodeData().getTransferRate() >= 1.0f,
                label + ": pipe transfer rate too low: " + entryPipe.getNodeData().getTransferRate());

        IItemHandler cap = entryPipe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, entryFace);
        test.assertTrue(cap instanceof ItemNetHandler,
                label + ": entry pipe " + entryFace + " capability must be ItemNetHandler, got " +
                        (cap == null ? "null" : cap.getClass().getName()));

        ItemPipeNet net = entryPipe.getItemPipeNet();
        test.assertTrue(net != null, label + ": ItemPipeNet was not initialized");
        test.assertTrue(((ItemNetHandler) cap).getNet() == net,
                label + ": ItemNetHandler is not bound to live ItemPipeNet");

        List<ItemRoutePath> routes = net.getNetData(entryPipe.getPipePos(), entryFace);
        test.assertEquals(expectedRoutes, routes.size(),
                label + ": unexpected ItemPipeNet route count");

        BlockPos expectedAbs = test.absolute(expectedRemoteRelPos);
        for (ItemRoutePath route : routes) {
            BlockPos dest = route.getTargetPipePos().offset(route.getTargetFacing());
            test.assertEquals(expectedAbs, dest,
                    label + ": ItemRoutePath destination mismatch (facing=" + route.getTargetFacing() + ")");
        }
        return routes.size();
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

    private static MetaTileEntityBuffer placeMilkSupplyBuffer(GTGameTestHelper test, BlockPos pos) {
        MetaTileEntityBuffer milkSupply = test.placeMTE(pos, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        milkSupply.getExportItems().setStackInSlot(0, new ItemStack(Items.MILK_BUCKET));
        attachFilter(milkSupply, EnumFacing.EAST, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.MILK_BUCKET));
        return milkSupply;
    }

    private static void setupMilkCoinInventory(IWorkbenchHolder holder) {
        ItemStackHandler internal = holder.getInternalInventory();
        fillAllWithStone(internal);
        ItemStack[] inputs = {
                OreDictUnifier.get(OrePrefix.dust, Materials.Cocoa),
                OreDictUnifier.get(OrePrefix.foil, Materials.Gold),
                new ItemStack(Items.MILK_BUCKET),
                new ItemStack(Items.SUGAR)
        };
        for (int i = 0; i < inputs.length; i++) {
            holder.getCraftingGrid().setStackInSlot(i, inputs[i].copy());
            if (i != 2) {
                ItemStack two = inputs[i].copy();
                two.setCount(2);
                internal.setStackInSlot(i, two);
            }
        }
    }

    private static void setupPlankInventory(IWorkbenchHolder holder, int planks) {
        ItemStackHandler grid = holder.getCraftingGrid();
        for (int i = 0; i < grid.getSlots(); i++) {
            grid.setStackInSlot(i, ItemStack.EMPTY);
        }
        grid.setStackInSlot(0, new ItemStack(Blocks.PLANKS));
        grid.setStackInSlot(3, new ItemStack(Blocks.PLANKS));
        ItemStackHandler internal = holder.getInternalInventory();
        fillAllWithStone(internal);
        internal.setStackInSlot(0, new ItemStack(Blocks.PLANKS, planks));
    }

    private static void attachVoidCover(MetaTileEntity target, EnumFacing side, String coverId) {
        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", coverId));
        CoverItemVoiding cover = (CoverItemVoiding) def.createCover(target, side);
        target.addCover(side, cover);
    }

    private static void attachFilter(MetaTileEntity machine, EnumFacing side, ItemFilterMode mode, ItemStack allowed) {
        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_filter"));
        CoverItemFilter cover = (CoverItemFilter) def.createCover(machine, side);
        machine.addCover(side, cover);
        configureSimpleFilter(cover, mode, allowed);
    }

    private static void attachPipeFilter(TileEntityItemPipe pipe, EnumFacing side, ItemFilterMode mode,
                                         ItemStack allowed) {
        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_filter"));
        CoverItemFilter cover = (CoverItemFilter) def.createCover(pipe.getCoverableImplementation(), side);
        pipe.getCoverableImplementation().addCover(side, cover);
        configureSimpleFilter(cover, mode, allowed);
    }

    private static void configureSimpleFilter(CoverItemFilter cover, ItemFilterMode mode, ItemStack allowed) {
        SimpleItemFilter filter = new SimpleItemFilter(MetaItems.ITEM_FILTER.getStackForm());
        filter.getFilterReader().setIgnoreDamage(false);
        filter.getFilterReader().setStackInSlot(0, allowed);
        cover.getFilterContainer().setFilter(filter);
        cover.setFilterMode(mode);
    }

    private static void withHolderUI(GTGameTestHelper test, BlockPos pos, boolean useCover,
                                     WorkbenchGameTests.WorkbenchAction action) throws IOException {
        if (!useCover) {
            WorkbenchGameTests.withWorkbench(test, pos, action);
            return;
        }
        MinecraftServer server = test.world().getMinecraftServer();
        EntityPlayerMP player = new EntityPlayerMP(server, test.world(), new GameProfile(
                UUID.fromString("6d4c858e-d03b-405a-be17-14df69047fef"), "GTGameTestPipeCover"),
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

    private static void fillAllWithStone(ItemStackHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            handler.setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
    }

    private static void fillPlayerWithStone(EntityPlayer player, int emptySlot) {
        for (int i = 0; i < 36; i++) {
            player.inventory.setInventorySlotContents(i,
                    i == emptySlot ? ItemStack.EMPTY : new ItemStack(Blocks.STONE, 64));
        }
    }

    private static int countAllItems(IItemHandler handler) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty()) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static int countByItem(IItemHandler handler, Item target) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty() && s.getItem() == target) {
                total += s.getCount();
            }
        }
        return total;
    }

    private static int countGroundEntities(GTGameTestHelper test) {
        AxisAlignedBB box = new AxisAlignedBB(test.origin(), test.origin().add(32, 32, 32));
        List<EntityItem> items = test.world().getEntitiesWithinAABB(EntityItem.class, box);
        int total = 0;
        for (EntityItem entity : items) {
            if (!entity.isDead && !entity.getItem().isEmpty()) {
                total += entity.getItem().getCount();
            }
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

    private static final class BufferPipeRig {

        final TileEntityItemPipe entryPipe;
        final MetaTileEntityBuffer remoteBuffer;
        final BlockPos remotePos;

        BufferPipeRig(TileEntityItemPipe entryPipe, MetaTileEntityBuffer remoteBuffer, BlockPos remotePos) {
            this.entryPipe = entryPipe;
            this.remoteBuffer = remoteBuffer;
            this.remotePos = remotePos;
        }
    }

    private static final class ChestPipeRig {

        final TileEntityItemPipe entryPipe;
        final TileEntityChest remoteChest;
        final BlockPos remotePos;

        ChestPipeRig(TileEntityItemPipe entryPipe, TileEntityChest remoteChest, BlockPos remotePos) {
            this.entryPipe = entryPipe;
            this.remoteChest = remoteChest;
            this.remotePos = remotePos;
        }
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
