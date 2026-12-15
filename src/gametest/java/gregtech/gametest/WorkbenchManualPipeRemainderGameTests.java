package gregtech.gametest;

import gregtech.api.GTValues;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.mui.sync.PagedWidgetSyncHandler;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.Materials;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityBuffer;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.common.pipelike.itempipe.BlockItemPipe;
import gregtech.common.pipelike.itempipe.ItemPipeType;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
import gregtech.common.pipelike.itempipe.net.ItemPipeNet;
import gregtech.common.pipelike.itempipe.net.ItemRoutePath;
import gregtech.common.pipelike.itempipe.tile.TileEntityItemPipe;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

public final class WorkbenchManualPipeRemainderGameTests {

    private static final int PIPE_CHAIN_LENGTH = 7;
    private static final BlockPos BASE = new BlockPos(3, 1, 5);
    private static final BlockPos WEST_PIPE_BASE = new BlockPos(10, 1, 5);

    private WorkbenchManualPipeRemainderGameTests() {}

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void dualFacedPipeManualPickupLeftAndRightConserveRemainder(GTGameTestHelper test) {
        test.placeMTE(BASE, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        ChestPipeRig rig = buildRemoteChestPipeRig(test, BASE, EnumFacing.EAST, true);
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 2, "ManualPickup");
            fillChestWithRoom(rig.remoteChest, 16);
            runIO(() -> WorkbenchGameTests.withWorkbench(test, BASE, (player, output, netId, channel) -> {
                ModularContainer container = openStoragePage(player);
                int pipeSlot = findFirstConnectedSlot(container, "ManualPickup");

                player.inventory.setItemStack(new ItemStack(Items.STICK, 10));
                container.slotClick(pipeSlot, 1, ClickType.PICKUP, player);
                test.assertEquals(49, rig.remoteChest.getStackInSlot(0).getCount(), "Right-click must insert 1 stick");
                test.assertEquals(9, player.inventory.getItemStack().getCount(), "Right-click must keep 9 on cursor");

                player.inventory.setItemStack(new ItemStack(Items.STICK, 32));
                container.slotClick(pipeSlot, 0, ClickType.PICKUP, player);
                test.assertEquals(64, rig.remoteChest.getStackInSlot(0).getCount(), "Left-click must fill remaining 15");
                test.assertEquals(17, player.inventory.getItemStack().getCount(),
                        "Left-click into dual-faced pipe must retain exact 17 uninserted sticks on cursor");

                player.inventory.setItemStack(new ItemStack(Items.STICK, 10));
                container.slotClick(pipeSlot, 1, ClickType.PICKUP, player);
                test.assertEquals(64, rig.remoteChest.getStackInSlot(0).getCount(), "Full chest must stay 64");
                test.assertEquals(10, player.inventory.getItemStack().getCount(),
                        "Right-click into full dual-faced pipe must retain all 10 on cursor");
                test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground drops during pickup");
                player.inventory.setItemStack(ItemStack.EMPTY);
            }));
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void dualFacedPipeManualQuickMoveSpillsToDirectChestAndSource(GTGameTestHelper test) {
        MetaTileEntityWorkbench bench = test.placeMTE(WEST_PIPE_BASE, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        fillAllWithCobble(bench.getInternalInventory());
        BlockPos directChestPos = WEST_PIPE_BASE.east();
        test.setBlock(directChestPos, Blocks.CHEST.getDefaultState());
        TileEntityChest directChest = (TileEntityChest) test.tile(directChestPos);
        ChestPipeRig rig = buildRemoteChestPipeRig(test, WEST_PIPE_BASE, EnumFacing.WEST, true);
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeReady(test, rig.entryPipe, EnumFacing.EAST, rig.remotePos, 2, "ManualQuickMove");
            fillChestWithRoom(rig.remoteChest, 16);
            for (int i = 0; i < 26; i++) {
                directChest.setInventorySlotContents(i, new ItemStack(Blocks.COBBLESTONE, 64));
            }
            directChest.setInventorySlotContents(26, ItemStack.EMPTY);

            runIO(() -> WorkbenchGameTests.withWorkbench(test, WEST_PIPE_BASE, (player, output, netId, channel) -> {
                ModularContainer container = openStoragePage(player);
                int playerSlot0 = findPlayerHotbarSlot(container, 0);

                player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
                container.slotClick(playerSlot0, 0, ClickType.QUICK_MOVE, player);
                test.assertEquals(64, rig.remoteChest.getStackInSlot(0).getCount(),
                        "Quick-move must insert exact 16 into dual-faced pipe chest");
                test.assertEquals(24, directChest.getStackInSlot(26).getCount(),
                        "Uninserted 24 sticks must spill into subsequent direct chest slot");
                test.assertTrue(player.inventory.getStackInSlot(0).isEmpty(),
                        "Player slot must be empty after spilling remainder to direct chest");

                fillChestWithRoom(rig.remoteChest, 16);
                directChest.setInventorySlotContents(26, new ItemStack(Blocks.COBBLESTONE, 64));
                player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 40));
                container.slotClick(playerSlot0, 0, ClickType.QUICK_MOVE, player);
                test.assertEquals(64, rig.remoteChest.getStackInSlot(0).getCount(),
                        "Second quick-move must insert exact 16 into dual-faced pipe chest");
                test.assertEquals(24, player.inventory.getStackInSlot(0).getCount(),
                        "With no fallback slot, exact 24 uninserted sticks must stay in source slot");
                test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground drops during quick-move");
            }));
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void dualFacedPipeManualQuickCraftDragConservesRemainder(GTGameTestHelper test) {
        test.placeMTE(BASE, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        ChestPipeRig rig = buildRemoteChestPipeRig(test, BASE, EnumFacing.EAST, true);
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 2, "ManualQuickCraft");
            fillChestWithRoom(rig.remoteChest, 16);
            runIO(() -> WorkbenchGameTests.withWorkbench(test, BASE, (player, output, netId, channel) -> {
                ModularContainer container = openStoragePage(player);
                int pipeSlot = findFirstConnectedSlot(container, "ManualQuickCraft");
                int playerSlot0 = findPlayerHotbarSlot(container, 0);

                player.inventory.setItemStack(new ItemStack(Items.STICK, 64));
                dragSlots(container, player, 0, pipeSlot, playerSlot0);
                test.assertEquals(64, rig.remoteChest.getStackInSlot(0).getCount(),
                        "Drag across dual-faced pipe must insert exact 16 into remote chest");
                test.assertEquals(32, player.inventory.getStackInSlot(0).getCount(),
                        "Drag across player slot must place exact 32 in player slot");
                test.assertEquals(16, player.inventory.getItemStack().getCount(),
                        "Exact 16 uninserted sticks must stay on cursor after drag finalization");
                test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground drops during drag");
                player.inventory.setItemStack(ItemStack.EMPTY);
            }));
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void dualFacedPipeManualSwapConservesRemainder(GTGameTestHelper test) {
        test.placeMTE(BASE, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        ChestPipeRig rig = buildRemoteChestPipeRig(test, BASE, EnumFacing.EAST, true);
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeReady(test, rig.entryPipe, EnumFacing.WEST, rig.remotePos, 2, "ManualSwap");
            fillChestWithRoom(rig.remoteChest, 16);
            runIO(() -> WorkbenchGameTests.withWorkbench(test, BASE, (player, output, netId, channel) -> {
                ModularContainer container = openStoragePage(player);
                int pipeSlot = findFirstConnectedSlot(container, "ManualSwap");

                player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 32));
                container.slotClick(pipeSlot, 0, ClickType.SWAP, player);
                test.assertEquals(64, rig.remoteChest.getStackInSlot(0).getCount(),
                        "Swap into dual-faced pipe must insert exact 16 into remote chest");
                test.assertEquals(16, player.inventory.getStackInSlot(0).getCount(),
                        "Swap into dual-faced pipe must retain exact 16 uninserted sticks in hotbar slot");
                test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground drops during swap");
            }));
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_pipe", timeoutTicks = 200)
    public static void singleFacePipeAndVoidingCoverManualControls(GTGameTestHelper test) {
        BlockPos singleBench = new BlockPos(3, 1, 3);
        BlockPos voidBench = new BlockPos(3, 1, 9);
        fillAllWithCobble(test.placeMTE(singleBench, MetaTileEntities.WORKBENCH, EnumFacing.NORTH).getInternalInventory());
        ChestPipeRig singleRig = buildRemoteChestPipeRig(test, singleBench, EnumFacing.EAST, false);

        fillAllWithCobble(test.placeMTE(voidBench, MetaTileEntities.WORKBENCH, EnumFacing.NORTH).getInternalInventory());
        BlockPos remoteVoidPos = voidBench.east(PIPE_CHAIN_LENGTH + 1);
        MetaTileEntityBuffer voidBuffer = test.placeMTE(remoteVoidPos, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        attachVoidCover(voidBuffer, EnumFacing.WEST);
        TileEntityItemPipe voidPipe = placePipeChain(test, voidBench, EnumFacing.EAST, false);
        int groundBefore = countGroundEntities(test);

        test.runAtTick(2, () -> {
            verifyPipeReady(test, singleRig.entryPipe, EnumFacing.WEST, singleRig.remotePos, 1, "ControlSingleFace");
            verifyPipeReady(test, voidPipe, EnumFacing.WEST, remoteVoidPos, 1, "ControlVoiding");

            runIO(() -> WorkbenchGameTests.withWorkbench(test, singleBench, (player, output, netId, channel) -> {
                ModularContainer container = openStoragePage(player);
                int pipeSlot = findFirstConnectedSlot(container, "ControlSingleFace");
                int playerSlot0 = findPlayerHotbarSlot(container, 0);
                exerciseAllFourModes(test, container, player, pipeSlot, playerSlot0);
                int arrived = countByItem(new InvWrapper(singleRig.remoteChest), Items.STICK);
                test.assertEquals(64, arrived, "Single-face pipe must transfer all 64 sticks across all 4 modes");
            }));

            runIO(() -> WorkbenchGameTests.withWorkbench(test, voidBench, (player, output, netId, channel) -> {
                ModularContainer container = openStoragePage(player);
                int pipeSlot = findFirstConnectedSlot(container, "ControlVoiding");
                int playerSlot0 = findPlayerHotbarSlot(container, 0);
                exerciseAllFourModes(test, container, player, pipeSlot, playerSlot0);
                int stored = countByItem(voidBuffer.getExportItems(), Items.STICK);
                test.assertEquals(0, stored, "Active voiding cover must intentionally void all 4 manual modes");
            }));
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground drops in controls");
        });
        test.succeedWhen(() -> true);
    }

    private static void exerciseAllFourModes(GTGameTestHelper test, ModularContainer container, EntityPlayer player,
                                             int pipeSlot, int playerSlot0) {
        player.inventory.setItemStack(new ItemStack(Items.STICK, 16));
        container.slotClick(pipeSlot, 0, ClickType.PICKUP, player);
        test.assertTrue(player.inventory.getItemStack().isEmpty(), "PICKUP cursor should be empty");

        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 16));
        container.slotClick(playerSlot0, 0, ClickType.QUICK_MOVE, player);
        test.assertTrue(player.inventory.getStackInSlot(0).isEmpty(), "QUICK_MOVE source should be empty");

        player.inventory.setItemStack(new ItemStack(Items.STICK, 16));
        dragSlots(container, player, 0, pipeSlot);
        test.assertTrue(player.inventory.getItemStack().isEmpty(), "QUICK_CRAFT cursor should be empty");

        player.inventory.setInventorySlotContents(0, new ItemStack(Items.STICK, 16));
        container.slotClick(pipeSlot, 0, ClickType.SWAP, player);
        test.assertTrue(player.inventory.getStackInSlot(0).isEmpty(), "SWAP hotbar should be empty");
    }

    private static ModularContainer openStoragePage(EntityPlayer player) {
        ModularContainer container = (ModularContainer) player.openContainer;
        PanelSyncManager panel = container.getSyncManager().getMainPSM();
        ((PagedWidgetSyncHandler) panel.findSyncHandlerNullable("page_controller", 0)).setPage(1, false);
        container.detectAndSendChanges();
        return container;
    }

    private static int findFirstConnectedSlot(ModularContainer container, String label) {
        PanelSyncManager panel = container.getSyncManager().getMainPSM();
        return container.inventorySlots.stream()
                .filter(s -> s instanceof ModularSlot m
                        && m.getSlotGroup() == panel.getSlotGroup("connected_inventory") && m.isEnabled())
                .findFirst().orElseThrow(() -> new AssertionError(label + ": missing connected_inventory slot"))
                .slotNumber;
    }

    private static int findPlayerHotbarSlot(ModularContainer container, int hotbarIndex) {
        PanelSyncManager panel = container.getSyncManager().getMainPSM();
        return container.inventorySlots.stream()
                .filter(s -> s instanceof ModularSlot m
                        && m.getSlotGroup() == panel.getSlotGroup("player_inventory")
                        && m.getSlotIndex() == hotbarIndex)
                .findFirst().orElseThrow(() -> new AssertionError("Missing player hotbar slot " + hotbarIndex))
                .slotNumber;
    }

    private static void dragSlots(ModularContainer container, EntityPlayer player, int dragMode, int... slotIds) {
        container.slotClick(-999, dragMode << 2, ClickType.QUICK_CRAFT, player);
        for (int id : slotIds) {
            container.slotClick(id, (dragMode << 2) | 1, ClickType.QUICK_CRAFT, player);
        }
        container.slotClick(-999, (dragMode << 2) | 2, ClickType.QUICK_CRAFT, player);
    }

    private static void fillAllWithCobble(ItemStackHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            handler.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));
        }
    }

    private static void fillChestWithRoom(TileEntityChest chest, int freeSticks) {
        for (int slot = 1; slot < 27; slot++) {
            chest.setInventorySlotContents(slot, new ItemStack(Blocks.COBBLESTONE, 64));
        }
        chest.setInventorySlotContents(0, new ItemStack(Items.STICK, 64 - freeSticks));
    }

    private static ChestPipeRig buildRemoteChestPipeRig(GTGameTestHelper test, BlockPos origin, EnumFacing direction,
                                                        boolean dualFace) {
        BlockPos remotePos = origin.offset(direction, PIPE_CHAIN_LENGTH + 1);
        test.setBlock(remotePos, Blocks.CHEST.getDefaultState());
        TileEntityChest remoteChest = (TileEntityChest) test.tile(remotePos);
        TileEntityItemPipe entryPipe = placePipeChain(test, origin, direction, dualFace);
        return new ChestPipeRig(entryPipe, remoteChest, remotePos);
    }

    private static TileEntityItemPipe placePipeChain(GTGameTestHelper test, BlockPos origin, EnumFacing direction,
                                                     boolean dualFace) {
        BlockItemPipe pipeBlock = MetaBlocks.ITEM_PIPES.get(GTValues.MODID)[ItemPipeType.HUGE.ordinal()];
        Material material = pipeBlock.getEnabledMaterials().contains(Materials.Platinum)
                ? Materials.Platinum
                : pipeBlock.getEnabledMaterials().iterator().next();
        EnumFacing back = direction.getOpposite();

        TileEntityItemPipe[] chain = new TileEntityItemPipe[PIPE_CHAIN_LENGTH];
        for (int i = 0; i < PIPE_CHAIN_LENGTH; i++) {
            chain[i] = placePipe(test, origin.offset(direction, i + 1), pipeBlock, material);
        }
        TileEntityItemPipe branchUp = null;
        TileEntityItemPipe branchTop = null;
        if (dualFace) {
            branchUp = placePipe(test, origin.offset(direction, PIPE_CHAIN_LENGTH).up(), pipeBlock, material);
            branchTop = placePipe(test, origin.offset(direction, PIPE_CHAIN_LENGTH + 1).up(), pipeBlock, material);
        }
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

    private static TileEntityItemPipe placePipe(GTGameTestHelper test, BlockPos pos, BlockItemPipe pipeBlock,
                                                Material material) {
        test.setBlock(pos, pipeBlock.getDefaultState());
        TileEntityItemPipe pipe = (TileEntityItemPipe) test.tile(pos);
        pipe.setPipeData(pipeBlock, ItemPipeType.HUGE, material);
        return pipe;
    }

    private static void verifyPipeReady(GTGameTestHelper test, TileEntityItemPipe entryPipe, EnumFacing entryFace,
                                        BlockPos expectedRemoteRelPos, int expectedRoutes, String label) {
        IItemHandler cap = entryPipe.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, entryFace);
        test.assertTrue(cap instanceof ItemNetHandler, label + ": expected ItemNetHandler on entry pipe");
        ItemPipeNet net = entryPipe.getItemPipeNet();
        test.assertTrue(net != null, label + ": missing ItemPipeNet");
        List<ItemRoutePath> routes = net.getNetData(entryPipe.getPipePos(), entryFace);
        test.assertEquals(expectedRoutes, routes.size(), label + ": route count mismatch");
        BlockPos expectedAbs = test.absolute(expectedRemoteRelPos);
        for (ItemRoutePath route : routes) {
            test.assertEquals(expectedAbs, route.getTargetPipePos().offset(route.getTargetFacing()),
                    label + ": route destination mismatch");
        }
    }

    private static void attachVoidCover(MetaTileEntity target, EnumFacing side) {
        CoverDefinition def = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "item_voiding"));
        CoverItemVoiding cover = (CoverItemVoiding) def.createCover(target, side);
        target.addCover(side, cover);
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
        int total = 0;
        for (EntityItem entity : test.world().getEntitiesWithinAABB(EntityItem.class, box)) {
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
}
