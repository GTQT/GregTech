package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.DummyContainer;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.workbench.CraftingChainSolver;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainResult;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainStep;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;

import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.stats.StatList;
import net.minecraft.util.NonNullList;
import net.minecraft.world.GameType;
import net.minecraftforge.common.ForgeHooks;

import com.cleanroommc.modularui.screen.ModularContainer;
import com.cleanroommc.modularui.value.sync.SyncHandler;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.Arrays;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.birch;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;

public final class WorkbenchPlayerGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void unbreakingDoesNotRerollMissingItemsOnSync(GTGameTestHelper test) throws IOException {
        WorkbenchSharedResourceGameTests.filteredBuffer(test, oak(4));
        var saw = ToolItems.SAW.get(Materials.Steel);
        saw.setItemDamage(saw.getMaxDamage() - 1);
        saw.addEnchantment(Enchantments.UNBREAKING, 3);
        var bench = WorkbenchSharedResourceGameTests.ladderBench(test, saw);
        var internal = bench.getInternalInventory();
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            SyncHandler sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            int samples = 0;
            for (int i = 0; i < 320; i++) player.openContainer.detectAndSendChanges();
            for (var packet = WorkbenchGameTests.readUpdate(channel, id, sync.getKey(), 6);
                    packet != null; packet = WorkbenchGameTests.readUpdate(channel, id, sync.getKey(), 6)) {
                try {
                    test.assertTrue(packet.readVarInt() > 0, "A second use of the saw is not guaranteed");
                    samples++;
                } finally {
                    packet.release();
                }
            }
            test.assertTrue(samples > 0, "No missing-item packet");
            player.setGameType(GameType.CREATIVE);
            for (int i = 0; i < 10; i++) player.openContainer.detectAndSendChanges();
            var update = WorkbenchGameTests.readUpdate(channel, id, sync.getKey(), 6);
            test.assertTrue(update != null, "Creative mode did not clear the missing-item hint");
            try {
                test.assertEquals(0, update.readVarInt(), "Creative mode needs only one saw");
            } finally {
                update.release();
            }
            test.assertTrue(ItemStack.areItemStacksEqual(saw, internal.getStackInSlot(0)), "Saw changed");
            test.assertEquals(4, count(internal, birch(1)), "Preview consumed birch");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void previewHidesAndRestoresTheCraftingPlayer(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        bench.getInternalInventory().setStackInSlot(0, birch(1));
        var grid = new InventoryCrafting(new DummyContainer(), 3, 3);
        var stick = new ItemStack(Items.STICK);
        var torch = new ItemStack(Blocks.TORCH);
        var wood = Ingredient.fromStacks(oak(1), birch(1));
        var intermediate = new ShapelessRecipes("", stick, NonNullList.from(Ingredient.EMPTY, wood)) {
            @Override
            public @NotNull NonNullList<ItemStack> getRemainingItems(@NotNull InventoryCrafting inv) {
                test.assertTrue(ForgeHooks.getCraftingPlayer() == null, "Player exposed to a preview recipe");
                return super.getRemainingItems(inv);
            }
        };
        grid.setInventorySlotContents(0, oak(1));
        var first = new ChainStep(MemorizedRecipe.createVirtual(grid, stick), intermediate, 1);
        grid.setInventorySlotContents(0, stick);
        var target = new ShapelessRecipes("", torch, NonNullList.from(Ingredient.EMPTY, Ingredient.fromStacks(stick)));
        var last = new ChainStep(MemorizedRecipe.createVirtual(grid, torch), target, 1);
        var missing = CraftingChainSolver.createMissingItemsMap();
        missing.put(oak(1), 1);
        var plan = new ChainResult(Arrays.asList(first, last), missing, false);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var previous = ForgeHooks.getCraftingPlayer();
            ForgeHooks.setCraftingPlayer(player);
            try {
                var result = bench.getCraftingRecipeLogic().trySubstituteChain(plan, null);
                test.assertTrue(result.canExecute, "Substitution was not evaluated");
                test.assertTrue(ForgeHooks.getCraftingPlayer() == player, "Lost crafting player");
            } finally {
                ForgeHooks.setCraftingPlayer(previous);
            }
        });
        test.assertEquals(1, count(bench.getInternalInventory(), birch(1)), "Preview consumed stock");
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void failedChainPreviewCannotBreakThePlayersSaw(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        var saw = ToolItems.SAW.get(Materials.Steel);
        saw.setItemDamage(saw.getMaxDamage() - 1); // One craft consumes the final two points.
        var grid = new InventoryCrafting(new DummyContainer(), 3, 3);
        grid.setInventorySlotContents(0, saw.copy());
        grid.setInventorySlotContents(3, oak(1));
        grid.setInventorySlotContents(6, oak(1));
        var sticks = CraftingManager.findMatchingRecipe(grid, test.world());
        test.assertTrue(sticks != null, "Missing saw recipe");
        test.assertEquals(Items.STICK, sticks.getCraftingResult(grid).getItem(), "Saw output");
        bench.getRecipeMemory().notifyRecipePerformed(grid, sticks.getCraftingResult(grid));
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, saw.copy());
        internal.setStackInSlot(1, oak(2));
        bench.getCraftingGrid().setStackInSlot(0, OreDictUnifier.get(OrePrefix.dust, Materials.Coal));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Items.STICK));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var breaks = StatList.getObjectBreakStats(saw.getItem());
            test.assertTrue(breaks != null, "Saw break statistic");
            int before = player.getStatFile().readStat(breaks);
            clickOutput(output, id, player.connection, true);
            test.assertEquals(0, bench.getItemsCrafted(), "Missing coal dust");
            test.assertEquals(before, player.getStatFile().readStat(breaks), "Preview recorded a broken saw");
            test.assertTrue(ItemStack.areItemStacksEqual(saw, internal.getStackInSlot(0)), "Saw changed");
            test.assertEquals(2, count(internal, oak(1)), "Planks changed");

            internal.setStackInSlot(2, OreDictUnifier.get(OrePrefix.dust, Materials.Coal));
            player.openContainer.detectAndSendChanges();
            clickOutput(output, id, player.connection, false);
            test.assertEquals(4, bench.getItemsCrafted(), "The same saw should work with coal");
            test.assertEquals(before + 1, player.getStatFile().readStat(breaks), "One real break");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void quickMoveBeforeCraftUsesThirdSlot(GTGameTestHelper test) throws IOException {
        quickMove(test, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void quickMoveAfterCraftClearsPredictedThirdSlot(GTGameTestHelper test) throws IOException {
        quickMove(test, true);
    }

    private static void quickMove(GTGameTestHelper test, boolean craft) throws IOException {
        var bench = bench(test);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, oak(1));
        internal.setStackInSlot(3, birch(1));
        internal.setStackInSlot(1, new ItemStack(Items.STICK, 62));
        bench.getCraftingGrid().setStackInSlot(0, oak(1));
        bench.getCraftingGrid().setStackInSlot(3, oak(1));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var container = (ModularContainer) player.openContainer;
            var group = container.getSyncManager().getMainPSM().getSlotGroup("internal_slots");
            int predicted = container.inventorySlots.stream()
                    .filter(slot -> slot instanceof ModularSlot m && m.getSlotGroup() == group && m.getSlotIndex() == 2)
                    .findFirst().orElseThrow(AssertionError::new).slotNumber;
            var dirt = new ItemStack(Blocks.DIRT);
            player.inventory.setInventorySlotContents(10, dirt.copy());
            container.detectAndSendChanges();
            WorkbenchBackpackChecks.lastSlotUpdates(channel, container.windowId);
            if (craft) clickOutput(output, id, player.connection, true);
            int from = WorkbenchBackpackChecks.playerSlot(player, 10);
            var moved = container.slotClick(from, 0, ClickType.QUICK_MOVE, player);
            test.assertTrue(ItemStack.areItemStacksEqual(dirt, moved), "Quick move result");
            test.assertEquals(1, count(internal, dirt), "Dirt count");
            test.assertTrue(ItemStack.areItemStacksEqual(dirt, internal.getStackInSlot(craft ? 0 : 2)), "Landing slot");
            if (!craft) return;
            test.assertEquals(64, internal.getStackInSlot(1).getCount(), "Shift sticks");
            var updates = WorkbenchBackpackChecks.lastSlotUpdates(channel, container.windowId, true);
            test.assertTrue(updates.containsKey(predicted) && updates.get(predicted).isEmpty(), "Stale predicted dirt");
        });
        test.succeedWhen(() -> true);
    }
}
