package gregtech.gametest;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.metatileentity.MetaTileEntity;
import gregtech.api.mui.sync.PagedWidgetSyncHandler;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.covers.CoverItemFilter;
import gregtech.common.covers.CoverItemVoiding;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityBuffer;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.common.pipelike.itempipe.longdistance.MetaTileEntityLDItemEndpoint;

import net.minecraft.block.BlockHopper;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import java.io.IOException;
import java.util.List;

public final class WorkbenchLongDistanceVoidingGameTests {

    private static final int SHAFT_HEIGHT = 52;
    private static final BlockPos BENCH_POS = new BlockPos(10, 1, 10);

    private WorkbenchLongDistanceVoidingGameTests() {}

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void normalClickCancelsWhenBucketReturnOnlyReachesRemoteVoiding(GTGameTestHelper test)
                                                                                 throws IOException {
        runMilkBucketScenario(test, "item_voiding", false, false);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void normalClickCancelsWhenBucketReturnOnlyReachesRemoteAdvancedVoiding(GTGameTestHelper test)
                                                                                         throws IOException {
        runMilkBucketScenario(test, "item_voiding.advanced", false, false);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void normalClickStoresReturnedBucketInRemoteNormalBuffer(GTGameTestHelper test) throws IOException {
        runMilkBucketScenario(test, null, false, true);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void normalClickUsesPlayerFallbackSlotWhenRemoteTargetVoids(GTGameTestHelper test)
                                                                              throws IOException {
        runMilkBucketScenario(test, "item_voiding", true, true);
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void shiftClickCancelsWhenOnlyOutputRouteIsRemoteVoiding(GTGameTestHelper test) throws IOException {
        RemoteRig rig = placeLongDistanceRig(test, BENCH_POS, "item_voiding");
        MetaTileEntityWorkbench bench = setupPlankWorkbench(test, BENCH_POS, 4);
        int craftedBefore = bench.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        WorkbenchGameTests.withWorkbench(test, BENCH_POS, (player, output, netId, channel) -> {
            fillPlayerWithStone(player, -1);
            player.openContainer.detectAndSendChanges();
            WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

            PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
            assertStickFixtureState(test, bench, rig.sink, playerInv, player.inventory.getItemStack(),
                    4, 0, 0, 0, 0, craftedBefore, 0);
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground item drop");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void shiftClickStoresSticksInRemoteNormalBuffer(GTGameTestHelper test) throws IOException {
        RemoteRig rig = placeLongDistanceRig(test, BENCH_POS, null);
        MetaTileEntityWorkbench bench = setupPlankWorkbench(test, BENCH_POS, 4);
        int craftedBefore = bench.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        WorkbenchGameTests.withWorkbench(test, BENCH_POS, (player, output, netId, channel) -> {
            ItemStack preview = output.getIngredient().copy();
            test.assertEquals(Items.STICK, preview.getItem(), "Missing stick recipe");
            int expectedTotal = preview.getCount() * 2;
            fillPlayerWithStone(player, -1);
            player.openContainer.detectAndSendChanges();
            WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

            PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
            assertStickFixtureState(test, bench, rig.sink, playerInv, player.inventory.getItemStack(),
                    0, 0, 0, expectedTotal, 0, craftedBefore, expectedTotal);
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground item drop");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void shiftClickSplitsAcrossSlotZeroAt63AndEmptySlotOneInRemoteBuffer(GTGameTestHelper test)
                                                                                       throws IOException {
        RemoteRig rig = placeLongDistanceRig(test, BENCH_POS, null);
        rig.sink.getExportItems().setStackInSlot(0, new ItemStack(Items.STICK, 63));
        MetaTileEntityWorkbench bench = setupPlankWorkbench(test, BENCH_POS, 4);
        int craftedBefore = bench.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        WorkbenchGameTests.withWorkbench(test, BENCH_POS, (player, output, netId, channel) -> {
            ItemStack preview = output.getIngredient().copy();
            test.assertEquals(Items.STICK, preview.getItem(), "Missing stick recipe");
            int expectedTotal = preview.getCount() * 2;
            fillPlayerWithStone(player, -1);
            player.openContainer.detectAndSendChanges();
            WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

            PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
            assertStickFixtureState(test, bench, rig.sink, playerInv, player.inventory.getItemStack(),
                    0, 0, 0, 63 + expectedTotal, 0, craftedBefore, expectedTotal);
            test.assertEquals(64, rig.sink.getExportItems().getStackInSlot(0).getCount(),
                    "Remote buffer slot 0 must top off to 64 sticks");
            test.assertEquals(expectedTotal - 1, rig.sink.getExportItems().getStackInSlot(1).getCount(),
                    "Remote buffer slot 1 must receive overflow sticks");
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground item drop");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void shiftClickChocolateCoinStoresBothBucketAndCoinInRemoteEmptyBuffer(GTGameTestHelper test)
                                                                                         throws IOException {
        RemoteRig rig = placeLongDistanceRig(test, BENCH_POS, null);
        MetaTileEntityBuffer milkSupply = placeMilkSupplyBuffer(test, BENCH_POS.west());
        MetaTileEntityWorkbench bench = setupMilkCoinWorkbench(test, BENCH_POS);
        int craftedBefore = bench.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        WorkbenchGameTests.withWorkbench(test, BENCH_POS, (player, output, netId, channel) -> {
            ItemStack preview = output.getIngredient().copy();
            test.assertTrue(!preview.isEmpty(), "Missing chocolate coin recipe");
            fillPlayerWithStone(player, -1);
            player.openContainer.detectAndSendChanges();
            WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

            ItemStackHandler internal = bench.getInternalInventory();
            test.assertEquals(1, internal.getStackInSlot(0).getCount(), "Cocoa dust count mismatch");
            test.assertEquals(1, internal.getStackInSlot(1).getCount(), "Gold foil count mismatch");
            test.assertEquals(1, internal.getStackInSlot(3).getCount(), "Sugar count mismatch");
            test.assertEquals(0, countAllItems(bench.getToolInventory()), "Tool inventory must remain empty");
            test.assertEquals(0, countByItem(milkSupply.getExportItems(), Items.MILK_BUCKET),
                    "Milk bucket must be consumed");
            test.assertEquals(1, countByItem(rig.sink.getExportItems(), Items.BUCKET),
                    "Remote buffer must store returned empty bucket");
            test.assertEquals(preview.getCount(), countMatchingStacks(rig.sink.getExportItems(), preview),
                    "Remote buffer must store crafted chocolate coin");
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Shift-click must leave cursor empty");
            test.assertEquals(craftedBefore + preview.getCount(), bench.getItemsCrafted(),
                    "itemsCrafted delta mismatch");
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground item drop");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void shiftClickRoundOneSucceedsAndRoundTwoBlocksOnRemoteVoiding(GTGameTestHelper test)
                                                                                  throws IOException {
        RemoteRig rig = placeLongDistanceRig(test, BENCH_POS, "item_voiding");
        MetaTileEntityWorkbench bench = setupPlankWorkbench(test, BENCH_POS, 6);
        int craftedBefore = bench.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        WorkbenchGameTests.withWorkbench(test, BENCH_POS, (player, output, netId, channel) -> {
            ItemStack preview = output.getIngredient().copy();
            test.assertEquals(Items.STICK, preview.getItem(), "Missing stick recipe");
            int perCraft = preview.getCount();
            bench.getInternalInventory().setStackInSlot(1, new ItemStack(Items.STICK, 64 - perCraft));
            fillPlayerWithStone(player, -1);
            player.openContainer.detectAndSendChanges();
            WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

            PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
            assertStickFixtureState(test, bench, rig.sink, playerInv, player.inventory.getItemStack(),
                    4, 64, 0, 0, 0, craftedBefore, perCraft);
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground item drop");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void sameSlotCountLiveSwapToRemoteVoidingBlocksWithoutRescan(GTGameTestHelper test)
                                                                               throws IOException {
        RemoteRig rig = placeLongDistanceRig(test, BENCH_POS, null);
        MetaTileEntityWorkbench bench = setupPlankWorkbench(test, BENCH_POS, 4);
        int craftedBefore = bench.getItemsCrafted();
        int groundBefore = countGroundEntities(test);

        WorkbenchGameTests.withWorkbench(test, BENCH_POS, (player, output, netId, channel) -> {
            ItemStack preview = output.getIngredient().copy();
            test.assertEquals(Items.STICK, preview.getItem(), "Missing stick recipe");
            test.assertEquals(9, bench.getConnectedInventory().getSlots(), "Expected 9-slot remote LV buffer");
            fillPlayerWithStone(player, -1);
            player.openContainer.detectAndSendChanges();

            attachVoidCover(rig.sink, EnumFacing.DOWN, "item_voiding");
            WorkbenchGameTests.clickOutput(output, netId, player.connection, true);

            PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
            assertStickFixtureState(test, bench, rig.sink, playerInv, player.inventory.getItemStack(),
                    4, 0, 0, 0, 0, craftedBefore, 0);
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground item drop");

            rig.sink.removeCover(EnumFacing.DOWN);
            int groundAfterCoverDrop = countGroundEntities(test);
            WorkbenchGameTests.clickOutput(output, netId, player.connection, true);
            int expectedTotal = preview.getCount() * 2;
            assertStickFixtureState(test, bench, rig.sink, playerInv, player.inventory.getItemStack(),
                    0, 0, 0, expectedTotal, 0, craftedBefore, expectedTotal);
            test.assertEquals(groundAfterCoverDrop, countGroundEntities(test),
                    "Unexpected ground item drop after cover removal");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world", timeoutTicks = 200)
    public static void manualConnectedInsertAndVanillaHopperStillVoidThroughLongDistance(GTGameTestHelper test)
                                                                                         throws IOException {
        RemoteRig benchRig = placeLongDistanceRig(test, BENCH_POS, "item_voiding");
        MetaTileEntityWorkbench bench = test.placeMTE(BENCH_POS, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        int groundBefore = countGroundEntities(test);

        WorkbenchGameTests.withWorkbench(test, BENCH_POS, (player, output, netId, channel) -> {
            ModularContainer container = (ModularContainer) player.openContainer;
            PanelSyncManager panel = container.getSyncManager().getMainPSM();
            ((PagedWidgetSyncHandler) panel.findSyncHandlerNullable("page_controller", 0)).setPage(1, false);
            container.detectAndSendChanges();
            int connectedSlot = container.inventorySlots.stream()
                    .filter(s -> s instanceof ModularSlot m
                            && m.getSlotGroup() == panel.getSlotGroup("connected_inventory") && m.isEnabled())
                    .findFirst().orElseThrow(AssertionError::new).slotNumber;
            player.inventory.setItemStack(new ItemStack(Blocks.COBBLESTONE, 3));
            container.slotClick(connectedSlot, 0, ClickType.PICKUP, player);
            test.assertTrue(player.inventory.getItemStack().isEmpty(),
                    "Manual GUI click into LD void sink must still dispose cursor");
        });
        test.assertTrue(benchRig.sink.getExportItems().getStackInSlot(0).isEmpty(),
                "Remote buffer behind void cover must stay empty after manual insert");

        BlockPos hopperPos = new BlockPos(10, 1, 20);
        RemoteRig hopperRig = placeLongDistanceRig(test, hopperPos, "item_voiding");
        test.setBlock(hopperPos, Blocks.HOPPER.getDefaultState().withProperty(BlockHopper.FACING, EnumFacing.EAST));
        TileEntityHopper hopper = (TileEntityHopper) test.tile(hopperPos);
        hopper.setInventorySlotContents(0, new ItemStack(Items.GOLD_INGOT, 1));

        test.succeedWhen(() -> {
            if (!hopper.getStackInSlot(0).isEmpty()) return false;
            test.assertEquals(0, countByItem(hopperRig.sink.getExportItems(), Items.GOLD_INGOT),
                    "Hopper push into LD void sink must void without storing in remote buffer");
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground item drop");
            return true;
        });
    }

    private static void runMilkBucketScenario(GTGameTestHelper test, String voidCoverId,
                                              boolean leavePlayerSlotZeroEmpty, boolean expectCraftSuccess)
                                                                                                            throws IOException {
        RemoteRig rig = placeLongDistanceRig(test, BENCH_POS, voidCoverId);
        MetaTileEntityBuffer milkSupply = placeMilkSupplyBuffer(test, BENCH_POS.west());
        MetaTileEntityWorkbench bench = setupMilkCoinWorkbench(test, BENCH_POS);
        ItemStackHandler internal = bench.getInternalInventory();

        int craftedBefore = bench.getItemsCrafted();
        int groundBefore = countGroundEntities(test);
        WorkbenchGameTests.withWorkbench(test, BENCH_POS, (player, output, netId, channel) -> {
            ItemStack preview = output.getIngredient().copy();
            test.assertTrue(!preview.isEmpty(), "Missing chocolate coin recipe");
            fillPlayerWithStone(player, leavePlayerSlotZeroEmpty ? 0 : -1);
            player.openContainer.detectAndSendChanges();
            WorkbenchGameTests.clickOutput(output, netId, player.connection, false);

            PlayerMainInvWrapper playerInv = new PlayerMainInvWrapper(player.inventory);
            ItemStack cursor = player.inventory.getItemStack();
            int expectedIngredient = expectCraftSuccess ? 1 : 2;
            test.assertEquals(expectedIngredient, internal.getStackInSlot(0).getCount(), "Cocoa dust count mismatch");
            test.assertEquals(expectedIngredient, internal.getStackInSlot(1).getCount(), "Gold foil count mismatch");
            test.assertEquals(expectedIngredient, internal.getStackInSlot(3).getCount(), "Sugar count mismatch");
            test.assertEquals(0, countAllItems(bench.getToolInventory()), "Tool inventory must remain empty");

            if (!expectCraftSuccess) {
                test.assertTrue(cursor.isEmpty(), "Blocked craft must not place result on cursor");
                test.assertEquals(1, countByItem(milkSupply.getExportItems(), Items.MILK_BUCKET),
                        "Milk bucket must remain in west supply buffer");
                test.assertEquals(0, countByItem(milkSupply.getExportItems(), Items.BUCKET),
                        "Supply buffer must not gain empty bucket");
                test.assertEquals(0, countByItem(rig.sink.getExportItems(), Items.BUCKET),
                        "Remote buffer must stay empty");
                test.assertEquals(0, countByItem(playerInv, Items.BUCKET), "Player must not gain empty bucket");
                test.assertEquals(craftedBefore, bench.getItemsCrafted(), "itemsCrafted must not increment");
            } else {
                test.assertTrue(ItemStack.areItemStacksEqual(preview, cursor), "Cursor must hold crafted result");
                test.assertEquals(0, countByItem(milkSupply.getExportItems(), Items.MILK_BUCKET),
                        "Milk bucket must be consumed");
                int expectedRemoteBuckets = leavePlayerSlotZeroEmpty ? 0 : 1;
                int expectedPlayerBuckets = leavePlayerSlotZeroEmpty ? 1 : 0;
                test.assertEquals(expectedRemoteBuckets, countByItem(rig.sink.getExportItems(), Items.BUCKET),
                        "Remote buffer empty bucket count mismatch");
                test.assertEquals(expectedPlayerBuckets, countByItem(playerInv, Items.BUCKET),
                        "Player inventory empty bucket count mismatch");
                test.assertEquals(craftedBefore + preview.getCount(), bench.getItemsCrafted(),
                        "itemsCrafted delta mismatch");
            }
            test.assertEquals(groundBefore, countGroundEntities(test), "Unexpected ground item drop");
            player.inventory.setItemStack(ItemStack.EMPTY);
        });
    }

    private static MetaTileEntityBuffer placeMilkSupplyBuffer(GTGameTestHelper test, BlockPos pos) {
        MetaTileEntityBuffer milkSupply = test.placeMTE(pos, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        milkSupply.getExportItems().setStackInSlot(0, new ItemStack(Items.MILK_BUCKET));
        attachFilter(milkSupply, EnumFacing.EAST, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.MILK_BUCKET));
        return milkSupply;
    }

    private static MetaTileEntityWorkbench setupMilkCoinWorkbench(GTGameTestHelper test, BlockPos benchPos) {
        MetaTileEntityWorkbench bench = test.placeMTE(benchPos, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        ItemStackHandler internal = bench.getInternalInventory();
        fillAllWithStone(internal);
        ItemStack[] inputs = {
                OreDictUnifier.get(OrePrefix.dust, Materials.Cocoa),
                OreDictUnifier.get(OrePrefix.foil, Materials.Gold),
                new ItemStack(Items.MILK_BUCKET),
                new ItemStack(Items.SUGAR)
        };
        for (int i = 0; i < inputs.length; i++) {
            bench.getCraftingGrid().setStackInSlot(i, inputs[i].copy());
            if (i != 2) {
                ItemStack two = inputs[i].copy();
                two.setCount(2);
                internal.setStackInSlot(i, two);
            }
        }
        return bench;
    }

    private static MetaTileEntityWorkbench setupPlankWorkbench(GTGameTestHelper test, BlockPos benchPos, int planks) {
        MetaTileEntityWorkbench bench = test.placeMTE(benchPos, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        bench.getCraftingGrid().setStackInSlot(0, new ItemStack(Blocks.PLANKS));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.PLANKS));
        fillAllWithStone(bench.getInternalInventory());
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Blocks.PLANKS, planks));
        return bench;
    }

    private static void assertStickFixtureState(GTGameTestHelper test, MetaTileEntityWorkbench bench,
                                                MetaTileEntityBuffer remote, IItemHandler playerInv, ItemStack cursor,
                                                int expectedPlanks, int expectedInternalSticks, int expectedToolItems,
                                                int expectedRemoteSticks, int expectedPlayerSticks,
                                                int craftedBefore, int expectedCraftedDelta) {
        Item plankItem = Item.getItemFromBlock(Blocks.PLANKS);
        test.assertEquals(expectedPlanks, countByItem(bench.getInternalInventory(), plankItem),
                "Internal plank count mismatch");
        test.assertEquals(expectedInternalSticks, countByItem(bench.getInternalInventory(), Items.STICK),
                "Internal stick count mismatch");
        test.assertEquals(expectedToolItems, countAllItems(bench.getToolInventory()),
                "Tool inventory must remain empty");
        test.assertEquals(expectedRemoteSticks, countByItem(remote.getExportItems(), Items.STICK),
                "Remote buffer stick count mismatch");
        test.assertEquals(expectedPlayerSticks, countByItem(playerInv, Items.STICK),
                "Player inventory stick count mismatch");
        test.assertTrue(cursor.isEmpty(), "Shift-click must leave cursor empty");
        test.assertEquals(craftedBefore + expectedCraftedDelta, bench.getItemsCrafted(),
                "itemsCrafted delta mismatch");
    }

    private static RemoteRig placeLongDistanceRig(GTGameTestHelper test, BlockPos originPos, String voidCoverId) {
        BlockPos inputRel = originPos.east();
        BlockPos localPipeRel = originPos.east(2);
        BlockPos shaftBaseRel = originPos.east(3);
        BlockPos outputRel = shaftBaseRel.up(SHAFT_HEIGHT);
        BlockPos sinkRel = outputRel.up();

        IBlockState pipeState = MetaBlocks.LD_ITEM_PIPE.getDefaultState();
        placePipeBlock(test, localPipeRel, pipeState);
        for (int dy = 0; dy < SHAFT_HEIGHT; dy++) {
            placePipeBlock(test, shaftBaseRel.up(dy), pipeState);
        }

        MetaTileEntityLDItemEndpoint input = test.placeMTE(inputRel, MetaTileEntities.LONG_DIST_ITEM_ENDPOINT,
                EnumFacing.WEST);
        MetaTileEntityLDItemEndpoint output = test.placeMTE(outputRel, MetaTileEntities.LONG_DIST_ITEM_ENDPOINT,
                EnumFacing.DOWN);
        MetaTileEntityBuffer sink = test.placeMTE(sinkRel, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        if (voidCoverId != null) {
            attachVoidCover(sink, EnumFacing.DOWN, voidCoverId);
        }
        test.assertTrue(input.isEndpointOnline() && input.getLink() == output,
                "Long-distance item pipe endpoints failed to link");
        return new RemoteRig(input, output, sink);
    }

    private static void placePipeBlock(GTGameTestHelper test, BlockPos relative, IBlockState pipeState) {
        test.setBlock(relative, pipeState);
        MetaBlocks.LD_ITEM_PIPE.onBlockPlacedBy(test.world(), test.absolute(relative), pipeState,
                FakePlayerFactory.getMinecraft(test.world()), new ItemStack(MetaBlocks.LD_ITEM_PIPE));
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
        SimpleItemFilter filter = new SimpleItemFilter(MetaItems.ITEM_FILTER.getStackForm());
        filter.getFilterReader().setIgnoreDamage(false);
        filter.getFilterReader().setStackInSlot(0, allowed);
        cover.getFilterContainer().setFilter(filter);
        cover.setFilterMode(mode);
    }

    private static void fillAllWithStone(ItemStackHandler handler) {
        for (int i = 0; i < handler.getSlots(); i++) {
            handler.setStackInSlot(i, new ItemStack(Blocks.STONE, 64));
        }
    }

    private static void fillPlayerWithStone(EntityPlayer player, int emptySlot) {
        for (int i = 0; i < 36; i++) {
            player.inventory.setInventorySlotContents(i, i == emptySlot ? ItemStack.EMPTY : new ItemStack(Blocks.STONE, 64));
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

    private static int countMatchingStacks(IItemHandler handler, ItemStack expected) {
        int total = 0;
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack s = handler.getStackInSlot(i);
            if (!s.isEmpty() && ItemStack.areItemsEqual(expected, s) && ItemStack.areItemStackTagsEqual(expected, s)) {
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
        AxisAlignedBB box = new AxisAlignedBB(test.origin(), test.origin().add(32, 80, 32));
        List<EntityItem> items = test.world().getEntitiesWithinAABB(EntityItem.class, box);
        int total = 0;
        for (EntityItem entity : items) {
            if (!entity.isDead && !entity.getItem().isEmpty()) {
                total += entity.getItem().getCount();
            }
        }
        return total;
    }

    private static final class RemoteRig {

        final MetaTileEntityLDItemEndpoint input;
        final MetaTileEntityLDItemEndpoint output;
        final MetaTileEntityBuffer sink;

        RemoteRig(MetaTileEntityLDItemEndpoint input, MetaTileEntityLDItemEndpoint output, MetaTileEntityBuffer sink) {
            this.input = input;
            this.output = output;
            this.sink = sink;
        }
    }
}
