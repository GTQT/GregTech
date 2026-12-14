package gregtech.gametest;

import gregtech.api.unification.material.Materials;
import gregtech.common.items.ToolItems;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.value.sync.SyncHandler;
import io.netty.channel.embedded.EmbeddedChannel;

import java.io.IOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.readUpdate;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchSharedResourceGameTests.remember;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;

public final class WorkbenchIdlePreviewGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void sawInSecondMatchingToolbeltIsAvailableInPreview(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        var saw = ToolItems.SAW.get(Materials.Steel);
        var belt = ToolItems.TOOLBELT.get(Materials.Steel);
        var tools = belt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        test.assertTrue(tools.insertItem(0, saw.copy(), false).isEmpty(), "Belt setup");
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, ToolItems.TOOLBELT.get(Materials.Steel));
        internal.setStackInSlot(1, oak(4));
        internal.setStackInSlot(2, belt);
        var grid = bench.getCraftingGrid();
        grid.setStackInSlot(0, saw.copy());
        grid.setStackInSlot(3, oak(1));
        grid.setStackInSlot(6, oak(1));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var sync = output.getSyncHandler();
            sync.detectAndSendChanges(true);
            int missing = lastMissingCount(channel, id, sync);
            clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(new ItemStack(Items.STICK, 4),
                    player.inventory.getItemStack()), "Second belt could not supply the saw");
            test.assertEquals(0, missing, "Preview missed the saw in the second belt");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void missingIronSkipsAlternativeTrialsUntilResupplied(GTGameTestHelper test) throws IOException {
        var bench = bench(test);
        remember(test, bench, oak(2), new ItemStack(Blocks.LOG));
        remember(test, bench, new ItemStack(Items.STICK, 2), oak(1), ItemStack.EMPTY, ItemStack.EMPTY, oak(1));
        bench.getCraftingGrid().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
        bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Items.STICK));
        bench.getCraftingGrid().setStackInSlot(6, new ItemStack(Blocks.PLANKS));

        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            test.assertEquals(new ItemStack(Blocks.TRIPWIRE_HOOK).getItem(), output.getIngredient().getItem(), "Hook");
            var logic = bench.getCraftingRecipeLogic();
            var original = logic.getAvailableHandlers();
            var inventory = new CountingInventory();
            inventory.setStackInSlot(0, new ItemStack(Blocks.LOG, 4));
            inventory.setStackInSlot(2, ToolItems.TOOLBELT.get(Materials.Steel));
            for (int i = 4; i < inventory.getSlots(); i++) {
                inventory.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));
            }
            try {
                logic.updateInventory(inventory);
                var sync = output.getSyncHandler();
                sync.detectAndSendChanges(true);
                inventory.transfers = 0;
                for (int tick = 0; tick < 30; tick++) sync.detectAndSendChanges(false);
                test.assertEquals(3, inventory.transfers, "Only check access to the log once per poll");
                test.assertTrue(lastMissingCount(channel, id, sync) > 0, "No missing ingredient hint");
                inventory.setStackInSlot(1, new ItemStack(Items.IRON_INGOT));
                for (int tick = 0; tick < 10; tick++) sync.detectAndSendChanges(false);
                test.assertEquals(0, lastMissingCount(channel, id, sync), "Resupply did not clear the hint");
                test.assertEquals(4, inventory.getStackInSlot(0).getCount(), "Preview consumed the logs");
                test.assertEquals(1, inventory.getStackInSlot(1).getCount(), "Preview consumed the iron");
            } finally {
                logic.updateInventory(original);
            }
        });
        test.succeedWhen(() -> true);
    }

    private static int lastMissingCount(EmbeddedChannel channel, int id, SyncHandler sync) throws IOException {
        int missing = -1;
        for (var packet = readUpdate(channel, id, sync.getKey(), 6); packet != null;
                packet = readUpdate(channel, id, sync.getKey(), 6)) {
            try {
                missing = packet.readVarInt();
            } finally {
                packet.release();
            }
        }
        return missing;
    }

    private static final class CountingInventory extends ItemStackHandler {

        private int transfers;

        CountingInventory() {
            super(2000);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!simulate || slot > 1 || amount != 1) throw new AssertionError("Unexpected extraction");
            transfers++;
            return super.extractItem(slot, amount, simulate);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            throw new AssertionError("Unexpected insertion");
        }
    }
}
