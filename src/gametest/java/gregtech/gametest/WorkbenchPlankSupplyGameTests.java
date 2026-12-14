package gregtech.gametest;

import gregtech.api.cover.CoverDefinition;
import gregtech.common.metatileentities.MetaTileEntities;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.stats.StatList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import java.io.IOException;
import java.io.UncheckedIOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.QuantumWorkbenchGameTests.CONTROLLER;
import static gregtech.gametest.QuantumWorkbenchGameTests.checkTemplate;
import static gregtech.gametest.QuantumWorkbenchGameTests.enableCreative;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class WorkbenchPlankSupplyGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void creativeSupplyExceedsTemplate(GTGameTestHelper test) {
        creativePlanks(test, 64);
    }

    @GTGameTest(batch = "world.workbench")
    public static void twoRoutesCannotMultiplyCreativeLimit(GTGameTestHelper test) {
        creativePlanks(test, 1);
    }

    @GTGameTest(batch = "world.workbench")
    public static void inactiveCreativeTemplateCannotSupplyPlanks(GTGameTestHelper test) {
        creativePlanks(test, 0);
    }

    private static void creativePlanks(GTGameTestHelper test, int limit) {
        test.world().resetUpdateEntityTick();
        var controller = test.placeMTE(CONTROLLER, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var chest = test.placeMTE(CONTROLLER.east(), MetaTileEntities.CREATIVE_CHEST, EnumFacing.NORTH);
        test.placeMTE(CONTROLLER.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH)
                .getEnergyContainer().setEnergyStored(10_000);
        controller.rebuildNetwork();
        test.succeedWhen(() -> {
            if (!controller.isPowered()) return false;
            var template = new ItemStack(Blocks.PLANKS);
            enableCreative(chest, template);
            var data = chest.writeToNBT(new NBTTagCompound());
            data.setBoolean("Active", limit > 0);
            data.setInteger("ItemsPerCycle", limit == 0 ? 64 : limit);
            chest.readFromNBT(data);
            var bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            bench.getCraftingGrid().setStackInSlot(0, template.copy());
            bench.getCraftingGrid().setStackInSlot(3, template.copy());
            try {
                withWorkbench(test, BENCH, (player, output, id, channel) -> {
                    test.assertEquals(1, bench.getConnectedInventory().getSlots(), "Duplicate creative source");
                    test.assertEquals(1, bench.getConnectedInventory().getStackInSlot(0).getCount(), "Display count");
                    test.assertEquals(limit, bench.getCraftingRecipeLogic().countItemInInventory(template), "Supply");
                    var result = limit >= 2 ? output.getIngredient().copy() : ItemStack.EMPTY;
                    if (limit >= 2) test.assertEquals(Items.STICK, result.getItem(), "Preview");
                    clickOutput(output, id, player.connection);
                    test.assertTrue(ItemStack.areItemStacksEqual(result, player.inventory.getItemStack()), "Sticks");
                    checkTemplate(test, chest, template);
                });
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return true;
        });
    }

    @GTGameTest(batch = "world.workbench")
    public static void failedShiftWithSharedBoardDoesNotCreditSticks(GTGameTestHelper test) throws IOException {
        var first = enderLink(test, EnumFacing.NORTH);
        var second = enderLink(test, EnumFacing.SOUTH);
        var birch = new ItemStack(Blocks.PLANKS, 1, 2);
        test.assertTrue(first.getStackInSlot(0).isEmpty(), "Channel already occupied");
        try {
            test.assertTrue(first.insertItem(0, birch.copy(), false).isEmpty(), "Cannot load plank");
            test.assertTrue(ItemStack.areItemStacksEqual(birch, second.getStackInSlot(0)), "Different channels");
            var bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            bench.getCraftingGrid().setStackInSlot(0, new ItemStack(Blocks.PLANKS));
            bench.getCraftingGrid().setStackInSlot(3, new ItemStack(Blocks.PLANKS));
            withWorkbench(test, BENCH, (player, output, id, channel) -> {
                var stat = StatList.getCraftStats(Items.STICK);
                int before = player.getStatFile().readStat(stat);
                clickOutput(output, id, player.connection, true);
                test.assertEquals(0, bench.getItemsCrafted(), "Cannot consume the same board twice");
                test.assertTrue(ItemStack.areItemStacksEqual(birch, first.getStackInSlot(0)), "Lost board");
                test.assertTrue(player.inventory.isEmpty(), "Unexpected product");
                test.assertEquals(before, player.getStatFile().readStat(stat), "Credited a failed craft");

                test.assertTrue(first.insertItem(0, birch.copy(), false).isEmpty(), "Cannot add second board");
                clickOutput(output, id, player.connection, true);
                test.assertEquals(2, bench.getItemsCrafted(), "Two real boards should make one batch");
                test.assertEquals(before + 2, player.getStatFile().readStat(stat), "Wrong successful craft credit");
                test.assertTrue(first.getStackInSlot(0).isEmpty(), "Unconsumed boards");
            });
        } finally {
            first.extractItem(0, 2, false);
        }
        test.succeedWhen(() -> true);
    }

    private static IItemHandler enderLink(GTGameTestHelper test, EnumFacing side) {
        var buffer = test.placeMTE(BENCH.offset(side), MetaTileEntities.BUFFER[0], EnumFacing.NORTH);
        var definition = CoverDefinition.getCoverById(new ResourceLocation("gregtech", "ender_item_link"));
        var cover = definition.createCover(buffer, side.getOpposite());
        buffer.addCover(side.getOpposite(), cover);
        cover.onAttachment(buffer, side.getOpposite(), FakePlayerFactory.getMinecraft(test.world()), ItemStack.EMPTY);
        return cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
    }
}
