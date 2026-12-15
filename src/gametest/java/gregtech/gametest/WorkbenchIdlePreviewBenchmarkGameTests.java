package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.api.util.GTLog;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.cleanroommc.modularui.value.sync.SyncHandler;
import io.netty.channel.embedded.EmbeddedChannel;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.readUpdate;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchSharedResourceGameTests.remember;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;

public final class WorkbenchIdlePreviewBenchmarkGameTests {

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkGroup1SoloSteelSaw(GTGameTestHelper test) throws IOException {
        runGroup(test, "G1_solo_steel_saw", 2000, ToolItems.SAW.get(Materials.Steel), false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkGroup2ToolbeltSteelSaw(GTGameTestHelper test) throws IOException {
        runGroup(test, "G2_belt_steel_saw", 2000, belt(test, ToolItems.SAW.get(Materials.Steel)), false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkGroup3ToolbeltSawAndPickaxe(GTGameTestHelper test) throws IOException {
        runGroup(test, "G3_belt_saw_pick", 2000,
                belt(test, ToolItems.SAW.get(Materials.Steel), ToolItems.PICKAXE.get(Materials.Steel)), false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkGroup4ToolbeltSawAndLvScrewdriver(GTGameTestHelper test) throws IOException {
        runGroup(test, "G4_belt_saw_lv_screwdriver", 2000,
                belt(test, ToolItems.SAW.get(Materials.Steel), ToolItems.SCREWDRIVER_LV.get(Materials.Steel, 100_000L)),
                false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkGroup5ToolbeltSawAndLvDrill(GTGameTestHelper test) throws IOException {
        runGroup(test, "G5_belt_saw_lv_drill", 2000,
                belt(test, ToolItems.SAW.get(Materials.Steel), ToolItems.DRILL_LV.get(Materials.Steel, 100_000L)),
                false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkGroup6ToolbeltLvBuzzsaw(GTGameTestHelper test) throws IOException {
        runGroup(test, "G6_belt_lv_buzzsaw", 2000,
                belt(test, ToolItems.BUZZSAW_LV.get(Materials.Steel, 100_000L)), false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkGroup7SoloLvBuzzsaw(GTGameTestHelper test) throws IOException {
        runGroup(test, "G7_solo_lv_buzzsaw", 2000, ToolItems.BUZZSAW_LV.get(Materials.Steel, 100_000L), false);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkGroup8SteelSawAndOneQuarterSmallCoal(GTGameTestHelper test) throws IOException {
        runGroup(test, "G8_saw_1of4_small_coal", 2000, ToolItems.SAW.get(Materials.Steel), true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkSmallInventory54Slots(GTGameTestHelper test) throws IOException {
        runGroup(test, "S54_saw_1of4_small_coal", 54, ToolItems.SAW.get(Materials.Steel), true);
    }

    @GTGameTest(batch = "world.workbench_idle")
    public static void benchmarkSmallInventory135Slots(GTGameTestHelper test) throws IOException {
        runGroup(test, "S135_saw_1of4_small_coal", 135, ToolItems.SAW.get(Materials.Steel), true);
    }

    static ItemStack belt(GTGameTestHelper test, ItemStack... tools) {
        ItemStack belt = ToolItems.TOOLBELT.get(Materials.Steel);
        IItemHandler cap = belt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        for (int i = 0; i < tools.length; i++) {
            test.assertTrue(cap.insertItem(i, tools[i].copy(), false).isEmpty(), "Belt setup slot " + i);
        }
        return belt;
    }

    static int drainMissingPacket(EmbeddedChannel channel, int id, SyncHandler sync) throws IOException {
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

    private static void runGroup(GTGameTestHelper test, String label, int slots, ItemStack tool,
                                 boolean withOneSmallCoal) throws IOException {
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
            test.assertEquals(Item.getItemFromBlock(Blocks.TORCH), output.getIngredient().getItem(), "Target recipe");
            var logic = bench.getCraftingRecipeLogic();
            var original = logic.getAvailableHandlers();
            var inv = new CountingInventory(slots);
            inv.setStackInSlot(0, new ItemStack(Blocks.LOG, 4));
            inv.setStackInSlot(2, tool.copy());
            if (withOneSmallCoal) inv.setStackInSlot(3, small.copy());
            for (int i = 4; i < slots; i++) inv.setStackInSlot(i, new ItemStack(Blocks.COBBLESTONE, 64));
            inv.armed = true;
            try {
                logic.updateInventory(inv);
                var sync = output.getSyncHandler();
                sync.detectAndSendChanges(true);
                logic.detectAndSendChanges(true);
                int initialMissing = drainMissingPacket(channel, id, sync);
                test.assertTrue(initialMissing > 0, label + " initial missing expected > 0, got " + initialMissing);

                inv.reset();
                for (int t = 0; t < 30; t++) sync.detectAndSendChanges(false);
                logBench(label, slots, "outputSync30", inv);
                long maxOutputSimExtracts = withOneSmallCoal ? 12L : 6L;
                test.assertTrue(inv.simExtracts <= maxOutputSimExtracts,
                        label + " outputSync simExtracts exceeded " + maxOutputSimExtracts + ": " + inv.simExtracts);
                test.assertEquals(0L, inv.fillerSimExtracts, label + " outputSync fillerSimExtracts");
                test.assertEquals(0L, inv.simInserts, label + " outputSync simInserts");
                test.assertEquals(0L, inv.realWrites, label + " outputSync realWrites");

                inv.reset();
                for (int t = 0; t < 30; t++) logic.detectAndSendChanges(false);
                logBench(label, slots, "logicSync30", inv);
                long maxLogicSimExtracts = tool.getItem() == ToolItems.TOOLBELT ? 60L : 0L;
                test.assertTrue(inv.simExtracts <= maxLogicSimExtracts,
                        label + " logicSync simExtracts exceeded " + maxLogicSimExtracts + ": " + inv.simExtracts);
                test.assertEquals(0L, inv.fillerSimExtracts, label + " logicSync fillerSimExtracts");
                test.assertEquals(0L, inv.simInserts, label + " logicSync simInserts");
                test.assertEquals(0L, inv.realWrites, label + " logicSync realWrites");

                inv.setUnarmed(1, dust.copy());
                int refilledMissing = -1;
                for (int t = 0; t < 10; t++) {
                    sync.detectAndSendChanges(false);
                    int pkt = drainMissingPacket(channel, id, sync);
                    if (pkt >= 0) refilledMissing = pkt;
                }
                test.assertEquals(0, refilledMissing, label + " refill did not clear missing within 10 ticks");
                test.assertEquals(0L, inv.realWrites, label + " refill preview realWrites");
                test.assertEquals(4, inv.getStackInSlot(0).getCount(), label + " preview consumed logs");
                test.assertTrue(ItemStack.areItemStacksEqual(dust, inv.getStackInSlot(1)),
                        label + " preview consumed dust");
            } finally {
                logic.updateInventory(original);
            }

            var internal = bench.getInternalInventory();
            for (int i = 0; i < internal.getSlots(); i++) internal.setStackInSlot(i, ItemStack.EMPTY);
            internal.setStackInSlot(0, new ItemStack(Blocks.LOG, 4));
            internal.setStackInSlot(1, dust.copy());
            internal.setStackInSlot(2, tool.copy());
            if (withOneSmallCoal) internal.setStackInSlot(3, small.copy());
            player.inventory.setItemStack(ItemStack.EMPTY);
            clickOutput(output, id, player.connection);
            test.assertEquals(Item.getItemFromBlock(Blocks.TORCH), player.inventory.getItemStack().getItem(),
                    label + " real craft failed");
            if (withOneSmallCoal) {
                test.assertTrue(ItemStack.areItemStacksEqual(small, internal.getStackInSlot(3)),
                        label + " consumed 1/4 small coal when full coal was supplied");
            }
        });
        test.succeedWhen(() -> true);
    }

    private static void logBench(String label, int slots, String phase, CountingInventory inv) {
        GTLog.logger.info(
                "BENCH_IDLE_PREVIEW group={} slots={} phase={} reads={} fillerReads={} simExtracts={} directSimExtracts={} fillerSimExtracts={} simInserts={} realWrites={}",
                label, slots, phase, inv.reads, inv.fillerReads, inv.simExtracts, inv.directSimExtracts,
                inv.fillerSimExtracts, inv.simInserts, inv.realWrites);
    }

    static final class CountingInventory extends ItemStackHandler {

        private final int fillerStart;
        long reads, fillerReads, simExtracts, directSimExtracts, fillerSimExtracts, simInserts, realWrites;
        boolean armed;

        CountingInventory(int size) {
            this(size, 4);
        }

        CountingInventory(int size, int fillerStart) {
            super(size);
            this.fillerStart = fillerStart;
        }

        void reset() {
            reads = fillerReads = simExtracts = directSimExtracts = fillerSimExtracts = simInserts = realWrites = 0;
        }

        void setUnarmed(int slot, ItemStack stack) {
            boolean prev = armed;
            armed = false;
            try {
                setStackInSlot(slot, stack);
            } finally {
                armed = prev;
            }
        }

        @Override
        public @NotNull ItemStack getStackInSlot(int slot) {
            reads++;
            if (slot >= fillerStart) fillerReads++;
            return super.getStackInSlot(slot);
        }

        @Override
        public @NotNull ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (simulate) {
                simExtracts++;
                if (slot >= fillerStart) fillerSimExtracts++;
                else directSimExtracts++;
            } else if (armed) {
                realWrites++;
            }
            return super.extractItem(slot, amount, simulate);
        }

        @Override
        public @NotNull ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
            if (simulate) simInserts++;
            else if (armed) realWrites++;
            return super.insertItem(slot, stack, simulate);
        }

        @Override
        public void setStackInSlot(int slot, @NotNull ItemStack stack) {
            if (armed) realWrites++;
            super.setStackInSlot(slot, stack);
        }
    }
}
