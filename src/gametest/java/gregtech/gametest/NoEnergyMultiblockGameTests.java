package gregtech.gametest;

import gregtech.api.capability.impl.MultiblockRecipeLogic;
import gregtech.api.metatileentity.multiblock.ui.MultiblockUIBuilder;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.unification.material.Materials;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.blocks.wood.BlockGregPlanks;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.MetaTileEntitySawMill;
import gregtech.common.metatileentities.multi.electric.MetaTileEntityVacuumFreezer;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.IItemHandler;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.text.LangKey;
import com.cleanroommc.modularui.drawable.text.RichText;
import com.cleanroommc.modularui.value.sync.ModularSyncManager;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.List;

public final class NoEnergyMultiblockGameTests {

    @GTGameTest(batch = "world", timeoutTicks = 300)
    public static void sawMillProcessesTwoLogsInOneUnpoweredCycle(GTGameTestHelper test) {
        BlockPos base = new BlockPos(8, 2, 6);
        MetaTileEntitySawMill mill = formSawMill(test, base);
        MultiblockRecipeLogic logic = mill.getRecipeMapWorkable();
        logic.setParallelLimit(2);
        test.insertItem(base.west(), EnumFacing.NORTH, 0, new ItemStack(Blocks.LOG, 2));
        test.fillFluid(base.south(4), EnumFacing.SOUTH, Materials.Water.getFluid(1000));
        Recipe recipe = mill.recipeMap.findRecipe(logic.getMaxVoltage(), mill.getInputInventory(),
                mill.getInputFluidInventory());
        test.assertTrue(recipe != null, "Missing water-cooled sawmill recipe");

        test.runAtTick(40, () -> {
            CrossRecipeParallelScheduler scheduler = logic.getCrossRecipeScheduler();
            test.assertTrue(scheduler != null, "Parallel scheduler did not start");
            test.assertEquals(2, scheduler.getRunningParallelCount(), "Both logs must run together");
            test.assertTrue(logic.getProgress() > 1, "Recipe did not advance");
            test.assertEquals(recipe.getDuration(), logic.getMaxProgress(), "Unexpected overclock");
            test.assertEquals(0L, mill.getEnergyContainer().getEnergyCapacity(), "Unexpected energy storage");
            test.assertEquals(0L, logic.getInfoProviderEUt(), "Unexpected power usage");
            checkParallelPower(test, logic, scheduler);
        });
        test.succeedWhen(() -> {
            int planks = count(mill.getOutputInventory(), Item.getItemFromBlock(Blocks.PLANKS));
            if (planks == 0) return false;
            test.assertEquals(12, planks, "First cycle must produce both sets of planks");
            test.assertEquals(0, count(mill.getInputInventory(), Item.getItemFromBlock(Blocks.LOG)), "Unconsumed logs");
            return true;
        });
    }

    private static void checkParallelPower(GTGameTestHelper test, MultiblockRecipeLogic logic,
                                           CrossRecipeParallelScheduler scheduler) {
        long scheduled = scheduler.getTotalEnergyConsumption();
        long reserved = scheduler.getTotalPowerReservation();
        test.assertTrue(scheduled > 0, "Expected a nonzero virtual power cost");
        assertPowerDisplay(test, logic, MetaTileEntities.SAW_MILL.getRecipeMapWorkable(), 0);
        test.assertEquals(scheduled, scheduler.getTotalEnergyConsumption(), "Display changed scheduler power");
        test.assertEquals(reserved, scheduler.getTotalPowerReservation(), "Display changed power reservation");

        // Replay the same running slot on an electric machine, where its EU/t must remain visible.
        MultiblockRecipeLogic electric = new MetaTileEntityVacuumFreezer(
                MetaTileEntities.VACUUM_FREEZER.metaTileEntityId).getRecipeMapWorkable();
        electric.setParallelLimit(2);
        electric.deserializeNBT(logic.serializeNBT());
        assertPowerDisplay(test, electric, MetaTileEntities.VACUUM_FREEZER.getRecipeMapWorkable(), scheduled);
    }

    private static MultiblockUIBuilder builder(boolean client) {
        MultiblockUIBuilder builder = new MultiblockUIBuilder();
        PanelSyncManager panel = new PanelSyncManager(new ModularSyncManager(client), true);
        builder.sync("display", panel);
        panel.initialize("main");
        return builder;
    }

    private static void assertPowerDisplay(GTGameTestHelper test, MultiblockRecipeLogic serverLogic,
                                           MultiblockRecipeLogic clientLogic, long expected) {
        MultiblockUIBuilder server = builder(false);
        MultiblockUIBuilder client = builder(true);
        server.structureFormed(true).addCrossRecipeOrProgressDisplay(serverLogic);
        ByteBuf data = Unpooled.buffer();
        try {
            server.getSyncer().writeBuffer(data);
            client.getSyncer().readBuffer(data);
        } finally {
            data.release();
        }
        client.structureFormed(false).addCrossRecipeOrProgressDisplay(clientLogic);
        List<LangKey> lines = new ArrayList<>();
        client.build(new RichText() {
            @Override
            public RichText addLine(IDrawable drawable) {
                lines.add((LangKey) drawable);
                return this;
            }

            @Override
            public RichText spaceLine(int space) {
                // MUI's spacer measures a client-only font. Only the translation arguments matter here.
                return this;
            }
        });
        test.assertEquals(2, lines.size(), "Expected a total and one parallel slot");
        test.assertEquals(2, lines.get(1).getArgsSupplier().get()[2], "Wrong slot parallel count");
        assertPower(test, lines.get(0), "status", expected);
        assertPower(test, lines.get(1), "slot_named", expected);
    }

    private static void assertPower(GTGameTestHelper test, LangKey line, String suffix, long expected) {
        test.assertEquals("gregtech.multiblock.cross_recipe_parallel." + suffix, line.getKeySupplier().get(),
                "Unexpected display line");
        Object[] args = line.getArgsSupplier().get();
        test.assertEquals(Long.toString(expected), ((IKey) args[args.length - 1]).get(), "Wrong EU/t on " + suffix);
    }

    private static MetaTileEntitySawMill formSawMill(GTGameTestHelper test, BlockPos base) {
        IBlockState frame = MetaBlocks.FRAMES.get(Materials.TreatedWood).getBlock(Materials.TreatedWood);
        IBlockState planks = MetaBlocks.PLANKS.getState(BlockGregPlanks.BlockType.TREATED_PLANK);
        for (int z = 0; z < 5; z++) {
            BlockPos row = base.south(z);
            for (int x : new int[] { -1, 1 }) {
                test.setBlock(row.add(x, 0, 0), MetaTileEntitySawMill.getCasingState());
                test.setBlock(row.add(x, 1, 0), frame);
            }
            if (z > 0 && z < 4) test.setBlock(row, planks);
            if (z == 1 || z == 3) {
                for (int x = -1; x <= 1; x++) test.setBlock(row.add(x, 2, 0), frame);
            }
        }
        test.placeMTE(base.west(), MetaTileEntities.ITEM_IMPORT_BUS[1], EnumFacing.NORTH);
        test.placeMTE(base.east(), MetaTileEntities.ITEM_EXPORT_BUS[1], EnumFacing.NORTH);
        test.placeMTE(base.south(4), MetaTileEntities.FLUID_IMPORT_HATCH[1], EnumFacing.SOUTH);
        MetaTileEntitySawMill mill = test.placeMTE(base, MetaTileEntities.SAW_MILL, EnumFacing.NORTH);
        test.formMultiblock(mill);
        return mill;
    }

    private static int count(IItemHandler inventory, Item item) {
        int total = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack.getItem() == item) total += stack.getCount();
        }
        return total;
    }
}
