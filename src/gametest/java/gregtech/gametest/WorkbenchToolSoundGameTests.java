package gregtech.gametest;

import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.transfer.transaction.Transaction;
import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.ConfigHolder;
import gregtech.common.items.ToolItems;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.io.IOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchSharedResourceGameTests.remember;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.click;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.oak;
import static net.minecraft.item.ItemStack.EMPTY;

public final class WorkbenchToolSoundGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void noHammerSoundWhenCobblestoneDoesNotFit(GTGameTestHelper test) throws IOException {
        piston(test, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void fourHammerUsesPlayOnceAfterPistonCommits(GTGameTestHelper test) throws IOException {
        piston(test, true);
    }

    private static void piston(GTGameTestHelper test, boolean hasRoom) throws IOException {
        var bench = bench(test);
        var hammer = readyHammer();
        var cobble = new ItemStack(Blocks.COBBLESTONE);
        var bronze = OreDictUnifier.get(OrePrefix.ingot, Materials.Bronze);
        var redstone = new ItemStack(Items.REDSTONE);
        remember(test, bench, cobble, hammer, EMPTY, EMPTY, new ItemStack(Blocks.STONE));
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, hammer.copy());
        internal.setStackInSlot(1, new ItemStack(Blocks.STONE, 4));
        internal.setStackInSlot(2, oak(3));
        internal.setStackInSlot(3, bronze.copy());
        internal.setStackInSlot(4, redstone.copy());
        if (!hasRoom) {
            for (int i = 5; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Items.FEATHER, 64));
        }
        ItemStack[] grid = { oak(1), oak(1), oak(1), cobble, bronze, cobble, cobble, redstone, cobble };
        for (int i = 0; i < grid.length; i++) bench.getCraftingGrid().setStackInSlot(i, grid[i].copy());

        try (SoundCounter sounds = new SoundCounter()) {
            click(test, bench, new ItemStack(Blocks.PISTON), false, hasRoom);
            test.assertEquals(hasRoom ? 0 : 4, count(internal, new ItemStack(Blocks.STONE)), "Stone");
            test.assertEquals(0, count(internal, cobble), "Leftover cobblestone");
            if (!hasRoom) {
                test.assertTrue(ItemStack.areItemStacksEqual(hammer, internal.getStackInSlot(0)), "Hammer changed");
            }
            test.assertEquals(hasRoom ? 1 : 0, sounds.events, "Hammer sounds");
            test.assertTrue(!sounds.duringTransaction, "Played before final commit");
        }
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void abortedUsesStaySilentAndDoNotDelayNormalCrafting(GTGameTestHelper test) throws IOException {
        bench(test);
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var previous = ForgeHooks.getCraftingPlayer();
            var hammer = readyHammer();
            try (SoundCounter sounds = new SoundCounter()) {
                ForgeHooks.setCraftingPlayer(player);
                try (Transaction outer = Transaction.openOuter(); Transaction child = outer.openNested()) {
                    hammer.getItem().getContainerItem(hammer);
                    child.abort();
                    outer.commit();
                }
                test.assertEquals(0, sounds.events, "Aborted step played on outer commit");
                try (Transaction outer = Transaction.openOuter(); Transaction child = outer.openNested()) {
                    hammer.getItem().getContainerItem(hammer);
                    child.commit();
                    outer.abort();
                }
                test.assertEquals(0, sounds.events, "Committed step played on outer abort");
                var returned = hammer.getItem().getContainerItem(hammer);
                test.assertEquals(1, sounds.events, "Normal crafting must play immediately");
                returned.getItem().getContainerItem(returned);
                test.assertEquals(1, sounds.events, "Repeated use ignored the cooldown");
            } finally {
                ForgeHooks.setCraftingPlayer(previous);
            }
        });
        test.succeedWhen(() -> true);
    }

    private static ItemStack readyHammer() {
        var hammer = ToolItems.HARD_HAMMER.get(Materials.Steel);
        ToolHelper.getToolTag(hammer).setInteger(ToolHelper.LAST_CRAFTING_USE_KEY,
                (int) System.currentTimeMillis() - 5000);
        return hammer;
    }

    public static final class SoundCounter implements AutoCloseable {

        private final boolean previous = ConfigHolder.client.toolCraftingSounds;
        private int events;
        private boolean duringTransaction;

        SoundCounter() {
            MinecraftForge.EVENT_BUS.register(this);
            ConfigHolder.client.toolCraftingSounds = true;
        }

        @SubscribeEvent
        public void listen(PlaySoundAtEntityEvent event) {
            if (event.getSound() == SoundEvents.BLOCK_ANVIL_LAND) {
                events++;
                duringTransaction |= Transaction.isOpen();
            }
        }

        @Override
        public void close() {
            ConfigHolder.client.toolCraftingSounds = previous;
            MinecraftForge.EVENT_BUS.unregister(this);
        }
    }
}
