package gregtech.gametest;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.workbench.CraftingChainSolver;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.gametest.WorkbenchIdlePreviewBenchmarkGameTests.CountingInventory;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraftforge.items.ItemStackHandler;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.QuantumWorkbenchGameTests.CONTROLLER;
import static gregtech.gametest.QuantumWorkbenchGameTests.enableCreative;
import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchIdlePreviewBenchmarkGameTests.belt;
import static gregtech.gametest.WorkbenchIdlePreviewBenchmarkGameTests.drainMissingPacket;
import static gregtech.gametest.WorkbenchSharedResourceGameTests.remember;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.birch;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;

public final class WorkbenchIdlePreviewEdgeGameTests {

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62A_emptyAndValidToolbeltBothOrders(GTGameTestHelper test) throws IOException {
        checkTwoBelts(test, ToolItems.TOOLBELT.get(Materials.Steel), belt(test, ToolItems.SAW.get(Materials.Steel)),
                false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62A_validAndEmptyToolbeltReversed(GTGameTestHelper test) throws IOException {
        checkTwoBelts(test, belt(test, ToolItems.SAW.get(Materials.Steel)), ToolItems.TOOLBELT.get(Materials.Steel),
                true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62B_drillBeltFirstSawBeltSecondKeepsUnusedIntact(GTGameTestHelper test)
            throws IOException {
        ItemStack drillBelt = belt(test, ToolItems.DRILL_LV.get(Materials.Steel, 100_000L));
        ToolItems.TOOLBELT.setSelectedTool(0, drillBelt);
        ItemStack sawBelt = belt(test, ToolItems.PICKAXE.get(Materials.Steel), ToolItems.SAW.get(Materials.Steel));
        ToolItems.TOOLBELT.setSelectedTool(0, sawBelt);
        checkTwoBelts(test, drillBelt, sawBelt, false);
    }

    private static void checkTwoBelts(GTGameTestHelper test, ItemStack first, ItemStack second, boolean firstValid)
            throws IOException {
        MetaTileEntityWorkbench bench = bench(test);
        ItemStack saw = ToolItems.SAW.get(Materials.Steel);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, first.copy());
        internal.setStackInSlot(1, new ItemStack(Blocks.LOG, 2));
        internal.setStackInSlot(2, second.copy());
        bench.getCraftingGrid().setStackInSlot(0, saw.copy());
        bench.getCraftingGrid().setStackInSlot(3, oak(1));
        bench.getCraftingGrid().setStackInSlot(6, oak(1));

        ItemStack expectedUnused = firstValid ? second.copy() : first.copy();
        int unusedSlot = firstValid ? 2 : 0;
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            test.assertEquals(0, drainMissingPacket(channel, id, sync), "Preview missed valid toolbelt");
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 4),
                    player.inventory.getItemStack()), "Craft with valid toolbelt failed");
            test.assertTrue(ItemStack.areItemStacksEqual(expectedUnused, internal.getStackInSlot(unusedSlot)),
                    "Unused toolbelt was modified");
            test.assertEquals(ToolItems.TOOLBELT.getSelectedSlot(expectedUnused),
                    ToolItems.TOOLBELT.getSelectedSlot(internal.getStackInSlot(unusedSlot)),
                    "Unused toolbelt selectedSlot changed");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62C_electricToolMixedChargeAndBlockedFirstSlot(GTGameTestHelper test)
            throws IOException {
        var buffer = test.placeMTE(CONTROLLER, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        filter(buffer, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.DIAMOND));
        ItemStack blockedBuzzsaw = ToolItems.BUZZSAW_LV.get(Materials.Steel, 100_000L);
        buffer.getExportItems().setStackInSlot(0, blockedBuzzsaw);

        MetaTileEntityWorkbench bench = bench(test);
        ItemStack drainedBuzzsaw = ToolItems.BUZZSAW_LV.get(Materials.Steel, 0L, 100_000L);
        ToolHelper.getToolTag(drainedBuzzsaw).setInteger(ToolHelper.DURABILITY_KEY,
                drainedBuzzsaw.getMaxDamage() + 1);
        ItemStack chargedBuzzsaw = ToolItems.BUZZSAW_LV.get(Materials.Steel, 100_000L);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, drainedBuzzsaw);
        internal.setStackInSlot(1, chargedBuzzsaw);
        internal.setStackInSlot(2, oak(4));
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.BUZZSAW_LV.get(Materials.Steel, 100_000L));
        bench.getCraftingGrid().setStackInSlot(3, oak(1));
        bench.getCraftingGrid().setStackInSlot(6, oak(1));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            test.assertEquals(0, drainMissingPacket(channel, id, sync), "Preview missed later charged buzzsaw");
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 4),
                    player.inventory.getItemStack()), "Craft did not use later charged buzzsaw");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62DAnd62E_splitSmallCoalCountsAndFullCoalOverride(GTGameTestHelper test)
            throws IOException {
        MetaTileEntityWorkbench bench = bench(test);
        ItemStack saw = ToolItems.SAW.get(Materials.Steel);
        ItemStack dust = OreDictUnifier.get(OrePrefix.dust, Materials.Coal);
        ItemStack small = OreDictUnifier.get(OrePrefix.dustSmall, Materials.Coal);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        remember(test, bench, new ItemStack(Items.STICK, 4), saw, ItemStack.EMPTY, ItemStack.EMPTY, oak(1),
                ItemStack.EMPTY, ItemStack.EMPTY, oak(1));
        remember(test, bench, dust, small, small, ItemStack.EMPTY, small, small);
        bench.getCraftingGrid().setStackInSlot(0, dust.copy());
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Items.STICK));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var logic = bench.getCraftingRecipeLogic();
            var original = logic.getAvailableHandlers();
            var inv = new CountingInventory(64, 8);
            inv.setStackInSlot(0, new ItemStack(Blocks.LOG, 4));
            inv.setStackInSlot(2, saw.copy());
            for (int i = 8; i < 64; i++) inv.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));
            inv.armed = true;
            try {
                logic.updateInventory(inv);
                var sync = output.getSyncHandler();
                for (int count = 1; count <= 3; count++) {
                    inv.setUnarmed(3 + count, small.copy());
                    inv.reset();
                    sync.detectAndSendChanges(true);
                    int missing = drainMissingPacket(channel, id, sync);
                    test.assertTrue(missing > 0, "Split count " + count + " should report missing");
                    test.assertEquals(0L, inv.fillerSimExtracts, "Split count " + count + " fillerSimExtracts");
                    test.assertEquals(0L, inv.realWrites, "Split count " + count + " realWrites");
                }
                inv.setUnarmed(7, small.copy());
                sync.detectAndSendChanges(true);
                test.assertEquals(0, drainMissingPacket(channel, id, sync), "4 split small coal should clear missing");
            } finally {
                logic.updateInventory(original);
            }

            var internal = bench.getInternalInventory();
            internal.setStackInSlot(0, new ItemStack(Blocks.LOG, 4));
            internal.setStackInSlot(1, saw.copy());
            for (int i = 0; i < 4; i++) internal.setStackInSlot(2 + i, small.copy());
            clickOutput(output, id, player.connection);
            test.assertEquals(Item.getItemFromBlock(Blocks.TORCH), player.inventory.getItemStack().getItem(),
                    "4 split small coal craft failed");
            test.assertEquals(0, count(internal, small), "Split small coal was not fully consumed");

            player.inventory.setItemStack(ItemStack.EMPTY);
            internal.setStackInSlot(6, small.copy());
            internal.setStackInSlot(7, dust.copy());
            clickOutput(output, id, player.connection);
            test.assertEquals(Item.getItemFromBlock(Blocks.TORCH), player.inventory.getItemStack().getItem(),
                    "Full coal override craft failed");
            test.assertTrue(ItemStack.areItemStacksEqual(small, internal.getStackInSlot(6)),
                    "Full coal override consumed 1/4 small coal");
            test.assertTrue(internal.getStackInSlot(7).isEmpty(), "Full coal was not consumed");
        });
        test.succeedWhen(() -> true);
    }

    private static void setRemainingCrafts(ItemStack tool, int crafts) {
        int perCraft = ((IGTTool) tool.getItem()).getToolStats().getToolDamagePerCraft(tool);
        int damage = tool.getMaxDamage() + 1 - crafts * perCraft;
        ToolHelper.getToolTag(tool).setInteger(ToolHelper.DURABILITY_KEY, Math.max(0, damage));
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62F_partialPlanksAndLastUseHandSawRollbackAndCommit(GTGameTestHelper test)
            throws IOException {
        MetaTileEntityWorkbench bench = bench(test);
        ItemStack lastSaw = ToolItems.SAW.get(Materials.Steel);
        setRemainingCrafts(lastSaw, 1);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        var tools = bench.getToolInventory();
        var internal = bench.getInternalInventory();
        tools.setStackInSlot(0, lastSaw.copy());
        internal.setStackInSlot(0, oak(1));
        internal.setStackInSlot(1, new ItemStack(Blocks.LOG, 2));
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.SAW.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, oak(1));
        bench.getCraftingGrid().setStackInSlot(6, oak(1));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            player.inventory.setItemStack(new ItemStack(Items.APPLE));
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(lastSaw, tools.getStackInSlot(0)),
                    "Blocked cursor broke last-use saw");
            test.assertEquals(1, internal.getStackInSlot(0).getCount(), "Blocked cursor consumed partial plank");
            test.assertEquals(2, internal.getStackInSlot(1).getCount(), "Blocked cursor consumed log");

            player.inventory.setItemStack(ItemStack.EMPTY);
            for (int i = 2; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));
            for (int i = 0; i < player.inventory.mainInventory.size(); i++)
                player.inventory.mainInventory.set(i, new ItemStack(Blocks.COBBLESTONE, 64));
            clickOutput(output, id, player.connection, true);
            test.assertTrue(ItemStack.areItemStacksEqual(lastSaw, tools.getStackInSlot(0)),
                    "Late shift placement failure did not roll back last-use saw");
            test.assertEquals(1, internal.getStackInSlot(0).getCount(), "Late shift failure consumed partial plank");
            test.assertEquals(2, internal.getStackInSlot(1).getCount(), "Late shift failure consumed log");

            for (int i = 2; i < internal.getSlots(); i++) internal.setStackInSlot(i, ItemStack.EMPTY);
            for (int i = 0; i < player.inventory.mainInventory.size(); i++)
                player.inventory.mainInventory.set(i, ItemStack.EMPTY);
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 4),
                    player.inventory.getItemStack()), "Last-use hand saw craft failed");
            test.assertTrue(tools.getStackInSlot(0).isEmpty(), "Last-use hand saw should break cleanly");
            test.assertEquals(1, internal.getStackInSlot(0).getCount(), "Surplus plank should remain");
            test.assertEquals(1, internal.getStackInSlot(1).getCount(), "One log should remain");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62G_breakingBuzzsawRollbackCommitAndPowerUnitChain(GTGameTestHelper test)
            throws IOException {
        MetaTileEntityWorkbench bench = bench(test);
        ItemStack breakingBuzzsaw = ToolItems.BUZZSAW_LV.get(Materials.Steel, 0L, 100_000L);
        setRemainingCrafts(breakingBuzzsaw, 1);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, breakingBuzzsaw.copy());
        internal.setStackInSlot(1, oak(4));
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.SAW.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, oak(1));
        bench.getCraftingGrid().setStackInSlot(6, oak(1));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            player.inventory.setItemStack(new ItemStack(Items.APPLE));
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(breakingBuzzsaw, internal.getStackInSlot(0)),
                    "Blocked cursor mutated breaking buzzsaw");
            test.assertEquals(4, internal.getStackInSlot(1).getCount(), "Blocked cursor consumed planks");

            player.inventory.setItemStack(ItemStack.EMPTY);
            for (int i = 2; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));
            for (int i = 0; i < player.inventory.mainInventory.size(); i++)
                player.inventory.mainInventory.set(i, new ItemStack(Blocks.COBBLESTONE, 64));
            clickOutput(output, id, player.connection, true);
            test.assertTrue(ItemStack.areItemStacksEqual(breakingBuzzsaw, internal.getStackInSlot(0)),
                    "Late shift placement failure did not roll back breaking buzzsaw");
            test.assertEquals(4, internal.getStackInSlot(1).getCount(), "Late shift failure consumed planks");

            for (int i = 2; i < internal.getSlots(); i++) internal.setStackInSlot(i, ItemStack.EMPTY);
            for (int i = 0; i < player.inventory.mainInventory.size(); i++)
                player.inventory.mainInventory.set(i, ItemStack.EMPTY);
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 4),
                    player.inventory.getItemStack()), "Last-use buzzsaw craft failed");
            ItemStack expectedPowerUnit = MetaItems.POWER_UNIT_LV.getStackForm();
            test.assertTrue(ItemStack.areItemStacksEqual(expectedPowerUnit, internal.getStackInSlot(0)),
                    "Broken LV buzzsaw did not return LV power unit, got " + internal.getStackInSlot(0));
            test.assertEquals(2, internal.getStackInSlot(1).getCount(), "Two planks should remain");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62G_breakingBuzzsawSuppliesPowerUnitNotPruned(GTGameTestHelper test) {
        MetaTileEntityWorkbench bench = bench(test);
        ItemStack breakingBuzzsaw = ToolItems.BUZZSAW_LV.get(Materials.Steel, 0L, 100_000L);
        setRemainingCrafts(breakingBuzzsaw, 1);
        ItemStack powerUnit = MetaItems.POWER_UNIT_LV.getStackForm();
        ItemStack stick = new ItemStack(Items.STICK, 4);
        IRecipe makeStick = new ShapelessRecipes("", stick, NonNullList.from(Ingredient.EMPTY,
                Ingredient.fromStacks(oak(1)), Ingredient.fromStacks(oak(1)), Ingredient.fromStacks(breakingBuzzsaw)));
        IRecipe target = new ShapelessRecipes("", new ItemStack(Items.DIAMOND), NonNullList.from(Ingredient.EMPTY,
                Ingredient.fromStacks(new ItemStack(Items.STICK)), Ingredient.fromStacks(powerUnit)));

        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, breakingBuzzsaw.copy());
        internal.setStackInSlot(1, oak(2));
        var logic = bench.getCraftingRecipeLogic();
        logic.refreshStackMap();
        var sGrid = new ItemStackHandler(9);
        sGrid.setStackInSlot(0, oak(1));
        sGrid.setStackInSlot(1, oak(1));
        sGrid.setStackInSlot(2, breakingBuzzsaw.copy());
        var tGrid = new ItemStackHandler(9);
        tGrid.setStackInSlot(0, new ItemStack(Items.STICK));
        tGrid.setStackInSlot(1, powerUnit.copy());
        var step0 = new CraftingChainSolver.ChainStep(
                MemorizedRecipe.createVirtual(CraftingRecipeLogic.wrapHandler(sGrid), stick),
                makeStick, 1);
        var step1 = new CraftingChainSolver.ChainStep(
                MemorizedRecipe.createVirtual(CraftingRecipeLogic.wrapHandler(tGrid), new ItemStack(Items.DIAMOND)),
                target, 1);
        var plan = new CraftingChainSolver.ChainResult(Arrays.asList(step0, step1),
                Collections.singletonMap(powerUnit, 1), false);
        test.assertTrue(!logic.missingTargetIngredient(plan),
                "Preview wrongly pruned a breaking LV buzzsaw whose LV power unit supplies target");
        test.assertTrue(logic.trySubstituteChain(plan, null).canExecute,
                "Preview trial did not recognize broken LV buzzsaw supplying LV power unit");
        test.assertTrue(ItemStack.areItemStacksEqual(breakingBuzzsaw, internal.getStackInSlot(0)),
                "Preview mutated breaking LV buzzsaw");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62HAnd62I_immediateClickAfterRemovalFilterRevokeOrRefill(GTGameTestHelper test)
            throws IOException {
        var buffer = test.placeMTE(CONTROLLER, MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        ItemStack dust = OreDictUnifier.get(OrePrefix.dust, Materials.Coal);
        filter(buffer, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, dust.copy());
        buffer.getExportItems().setStackInSlot(0, dust.copy());

        MetaTileEntityWorkbench bench = bench(test);
        ItemStack saw = ToolItems.SAW.get(Materials.Steel);
        ItemStack small = OreDictUnifier.get(OrePrefix.dustSmall, Materials.Coal);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        remember(test, bench, new ItemStack(Items.STICK, 4), saw, ItemStack.EMPTY, ItemStack.EMPTY, oak(1),
                ItemStack.EMPTY, ItemStack.EMPTY, oak(1));
        remember(test, bench, dust, small, small, ItemStack.EMPTY, small, small);
        bench.getCraftingGrid().setStackInSlot(0, dust.copy());
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Items.STICK));

        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, new ItemStack(Blocks.LOG, 4));
        internal.setStackInSlot(2, saw.copy());

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            test.assertEquals(0, drainMissingPacket(channel, id, sync), "Initial craftable preview");

            filter(buffer, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.DIAMOND));
            bench.refreshInventoryCache();
            clickOutput(output, id, player.connection);
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Click succeeded after extract filter revoked");
            test.assertEquals(4, internal.getStackInSlot(0).getCount(), "Revoked click consumed logs");
            test.assertTrue(ItemStack.areItemStacksEqual(dust, buffer.getExportItems().getStackInSlot(0)),
                    "Revoked click extracted filtered coal");

            sync.detectAndSendChanges(true);
            test.assertTrue(drainMissingPacket(channel, id, sync) > 0, "Preview should now show missing");

            internal.setStackInSlot(1, dust.copy());
            clickOutput(output, id, player.connection);
            test.assertEquals(Item.getItemFromBlock(Blocks.TORCH), player.inventory.getItemStack().getItem(),
                    "Immediate click after refill failed without waiting for preview tick");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62J_creativeBirch64PreviewAndCraft(GTGameTestHelper test) throws IOException {
        checkCreativePlankStick(test, 64, true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62J_creativeBirch1MissingAndRefuses(GTGameTestHelper test) throws IOException {
        checkCreativePlankStick(test, 1, false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62J_normalChest2CraftableAnd1MissingControls(GTGameTestHelper test)
            throws IOException {
        test.setBlock(BENCH.east(), Blocks.CHEST.getDefaultState());
        TileEntityChest chest = (TileEntityChest) test.tile(BENCH.east());
        MetaTileEntityWorkbench bench = bench(test);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        bench.getCraftingGrid().setStackInSlot(0, oak(1));
        bench.getCraftingGrid().setStackInSlot(3, oak(1));

        chest.setInventorySlotContents(0, birch(1));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            test.assertTrue(drainMissingPacket(channel, id, sync) > 0, "Normal chest 1 birch should report missing");
            clickOutput(output, id, player.connection);
            test.assertTrue(player.inventory.getItemStack().isEmpty(), "Normal chest 1 birch should refuse craft");

            chest.setInventorySlotContents(0, birch(2));
            sync.detectAndSendChanges(true);
            test.assertEquals(0, drainMissingPacket(channel, id, sync), "Normal chest 2 birch should clear missing");
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 2),
                    player.inventory.getItemStack()), "Normal chest 2 birch craft failed");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void counterexample62J_creativeOak64WithBeltedSawPreviewAndCraft(GTGameTestHelper test)
            throws IOException {
        var creative = test.placeMTE(BENCH.east(), MetaTileEntities.CREATIVE_CHEST, EnumFacing.NORTH);
        enableCreative(creative, oak(1));
        NBTTagCompound data = creative.writeToNBT(new NBTTagCompound());
        data.setBoolean("Active", true);
        data.setInteger("ItemsPerCycle", 64);
        creative.readFromNBT(data);

        MetaTileEntityWorkbench bench = bench(test);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        bench.getInternalInventory().setStackInSlot(0, belt(test, ToolItems.SAW.get(Materials.Steel)));
        bench.getCraftingGrid().setStackInSlot(0, ToolItems.SAW.get(Materials.Steel));
        bench.getCraftingGrid().setStackInSlot(3, oak(1));
        bench.getCraftingGrid().setStackInSlot(6, oak(1));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            test.assertEquals(0, drainMissingPacket(channel, id, sync),
                    "Creative oak 64 + belted saw wrongly reported missing in preview");
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 4),
                    player.inventory.getItemStack()), "Creative oak 64 + belted saw craft failed");
        });
        test.succeedWhen(() -> true);
    }

    private static void checkCreativePlankStick(GTGameTestHelper test, int itemsPerCycle, boolean shouldCraft)
            throws IOException {
        var creative = test.placeMTE(BENCH.east(), MetaTileEntities.CREATIVE_CHEST, EnumFacing.NORTH);
        enableCreative(creative, birch(1));
        NBTTagCompound data = creative.writeToNBT(new NBTTagCompound());
        data.setBoolean("Active", true);
        data.setInteger("ItemsPerCycle", itemsPerCycle);
        creative.readFromNBT(data);

        MetaTileEntityWorkbench bench = bench(test);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        bench.getCraftingGrid().setStackInSlot(0, oak(1));
        bench.getCraftingGrid().setStackInSlot(3, oak(1));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            int missing = drainMissingPacket(channel, id, sync);
            if (shouldCraft) {
                test.assertEquals(0, missing, "Creative birch " + itemsPerCycle + " wrongly reported missing");
                clickOutput(output, id, player.connection);
                test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 2),
                        player.inventory.getItemStack()), "Creative birch " + itemsPerCycle + " craft failed");
            } else {
                test.assertTrue(missing > 0, "Creative birch " + itemsPerCycle + " should report missing");
                clickOutput(output, id, player.connection);
                test.assertTrue(player.inventory.getItemStack().isEmpty(),
                        "Creative birch " + itemsPerCycle + " should refuse craft");
            }
        });
        test.succeedWhen(() -> true);
    }
}
