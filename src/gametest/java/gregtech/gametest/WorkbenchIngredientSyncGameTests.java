package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.workbench.CraftingRecipeLogic;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;

import io.netty.channel.embedded.EmbeddedChannel;

import java.io.IOException;
import java.io.UncheckedIOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.readUpdate;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.total;

public final class WorkbenchIngredientSyncGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void openingAfterAddingAnExtenderUsesTheNewQuantumRoute(GTGameTestHelper test) {
        var pos = BENCH.north(3);
        var controller = test.placeMTE(pos, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        test.placeMTE(pos.south(), MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
        test.placeMTE(pos.south(2), MetaTileEntities.QUANTUM_STORAGE_PROXY, EnumFacing.NORTH);
        var power = test.placeMTE(pos.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        var chest = test.placeMTE(pos.up(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        controller.rebuildNetwork();
        test.succeedWhen(() -> {
            if (!controller.isPowered()) return false;
            var stock = chest.getCombinedInventory();
            var coal = OreDictUnifier.get(OrePrefix.dust, Materials.Coal);
            var stack = OreDictUnifier.get(OrePrefix.dust, Materials.Coal, 16);
            test.assertTrue(stock.insertItem(1, stack, false).isEmpty(), "Coal rejected");
            var bench = torchBench(test, coal);
            var logic = bench.getCraftingRecipeLogic();
            test.assertEquals(16, logic.countItemInInventory(coal), "Coal before rebuild");
            // Change the network membership without changing item slots or the bench's direct neighbors.
            test.placeMTE(pos.up(2), MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
            controller.rebuildNetwork();
            try {
                withWorkbench(test, BENCH, (player, output, id, channel) -> {
                    player.openContainer.detectAndSendChanges();
                    test.assertEquals(16, count(bench.getAvailableHandlers(), coal), "Coal on rebuilt route");
                    test.assertEquals(16, logic.countItemInInventory(coal), "Coal in recipe preview");
                    test.assertEquals(0, missingSlots(channel, id, logic, 0), "Missing ingredient on open");
                    clickOutput(output, id, player.connection);
                    checkTorches(test, bench, player);
                    test.assertEquals(15, count(stock, coal), "Coal in quantum chest");
                    test.assertEquals(16, total(bench.getAvailableHandlers()), "Unexpected leftovers");
                    test.assertEquals(15, logic.countItemInInventory(coal), "Coal after click");
                    test.assertEquals(0, missingSlots(channel, id, logic, 0), "Missing ingredient after click");
                });
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return true;
        });
    }

    @GTGameTest(batch = "world.workbench")
    public static void clickBeforeRefillSyncClearsMissingCoal(GTGameTestHelper test) throws IOException {
        refill(test, 16, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void clickAfterRefillSyncKeepsCoalAvailable(GTGameTestHelper test) throws IOException {
        refill(test, 16, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void consumingTheOnlyRefillBeforeSyncKeepsCoalMissing(GTGameTestHelper test) throws IOException {
        refill(test, 1, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void consumingTheOnlyRefillAfterSyncMarksCoalMissing(GTGameTestHelper test) throws IOException {
        refill(test, 1, true);
    }

    private static MetaTileEntityWorkbench torchBench(GTGameTestHelper test, ItemStack coal) {
        var bench = bench(test);
        bench.getInternalInventory().setStackInSlot(0, new ItemStack(Items.STICK, 2));
        bench.getCraftingGrid().setStackInSlot(0, coal.copy());
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Items.STICK));
        return bench;
    }

    private static void checkTorches(GTGameTestHelper test, MetaTileEntityWorkbench bench, EntityPlayer player) {
        test.assertEquals(4, bench.getItemsCrafted(), "Craft count");
        test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Blocks.TORCH, 4),
                player.inventory.getItemStack()), "Torch output");
        test.assertTrue(player.inventory.isEmpty(), "Unexpected player items");
        test.assertEquals(1, count(bench.getInternalInventory(), new ItemStack(Items.STICK)), "Sticks");
    }

    private static void refill(GTGameTestHelper test, int amount, boolean syncBeforeClick) throws IOException {
        var coal = OreDictUnifier.get(OrePrefix.dust, Materials.Coal);
        var bench = torchBench(test, coal);
        var internal = bench.getInternalInventory();
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var logic = bench.getCraftingRecipeLogic();
            player.openContainer.detectAndSendChanges();
            int missing = missingSlots(channel, id, logic, 0);
            test.assertEquals(1, missing, "Only coal should be missing");
            internal.setStackInSlot(1, OreDictUnifier.get(OrePrefix.dust, Materials.Coal, amount));
            if (syncBeforeClick) {
                player.openContainer.detectAndSendChanges();
                missing = missingSlots(channel, id, logic, missing);
                test.assertEquals(0, missing, "Refill did not clear the coal hint");
            }
            clickOutput(output, id, player.connection);
            player.openContainer.detectAndSendChanges();
            checkTorches(test, bench, player);
            test.assertEquals(amount - 1, count(internal, coal), "Coal");
            test.assertEquals(amount, total(bench.getAvailableHandlers()), "Unexpected leftovers");
            test.assertEquals(amount == 1 ? 1 : 0, missingSlots(channel, id, logic, missing), "Coal hint after click");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftCraftMarksTheSawMissingWhenOneDurabilityRemains(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        var saw = ToolItems.SAW.get(Materials.Steel);
        saw.setItemDamage(saw.getMaxDamage() - 2);
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, saw.copy());
        internal.setStackInSlot(1, oak(4));
        bench.getCraftingGrid().setStackInSlot(0, saw.copy());
        bench.getCraftingGrid().setStackInSlot(3, oak(1));
        bench.getCraftingGrid().setStackInSlot(6, oak(1));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var logic = bench.getCraftingRecipeLogic();
            player.openContainer.detectAndSendChanges();
            test.assertEquals(0, missingSlots(channel, id, logic, 0), "Saw should allow the first craft");
            clickOutput(output, id, player.connection, true);
            player.openContainer.detectAndSendChanges();
            test.assertEquals(4, bench.getItemsCrafted(), "Craft count");
            test.assertEquals(4, count(internal, new ItemStack(Items.STICK)), "Sticks");
            test.assertEquals(2, count(internal, oak(1)), "Boards");
            var returned = internal.getStackInSlot(0);
            test.assertEquals(saw.getItem(), returned.getItem(), "Returned saw");
            test.assertEquals(saw.getMaxDamage(), returned.getItemDamage(), "Exactly one saw use");
            test.assertEquals(7, total(bench.getAvailableHandlers()), "Unexpected leftovers");
            test.assertTrue(player.inventory.isEmpty() && player.inventory.getItemStack().isEmpty(), "Player items");
            test.assertEquals(1, missingSlots(channel, id, logic, 0), "Only the saw should now show as missing");
        });
        test.succeedWhen(() -> true);
    }

    // Replay deltas with the client's initial state (all slots available) and retain it across clicks.
    private static int missingSlots(EmbeddedChannel channel, int id, CraftingRecipeLogic logic, int missing)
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
}
