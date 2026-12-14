package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.items.MetaItems;
import gregtech.common.items.ToolItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;

import java.io.IOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;

public final class WorkbenchFluidContainerGameTests {

    private enum Sources {
        EAST_ONLY,
        BOTH,
        WEST_ONLY
    }

    @GTGameTest(batch = "world.workbench")
    public static void useWaterCellWhenLockedSourceIsFiltered(GTGameTestHelper test) throws IOException {
        paper(test, Sources.EAST_ONLY);
    }

    @GTGameTest(batch = "world.workbench")
    public static void switchWaterCellSourceToFitEmptyCell(GTGameTestHelper test) throws IOException {
        paper(test, Sources.BOTH);
    }

    @GTGameTest(batch = "world.workbench")
    public static void keepFullCellWhenNoReturnSlotExists(GTGameTestHelper test) throws IOException {
        paper(test, Sources.WEST_ONLY);
    }

    @GTGameTest(batch = "world.workbench")
    public static void useCreosoteWhenLockedSourceIsFiltered(GTGameTestHelper test) throws IOException {
        torches(test, Sources.EAST_ONLY);
    }

    @GTGameTest(batch = "world.workbench")
    public static void switchCreosoteSourceToFitEmptyBucket(GTGameTestHelper test) throws IOException {
        torches(test, Sources.BOTH);
    }

    private static void paper(GTGameTestHelper test, Sources sources) throws IOException {
        var cell = MetaItems.FLUID_CELL.getStackForm();
        var handler = cell.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        test.assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), true), "Water setup");
        check(test, sources, handler.getContainer(), MetaItems.FLUID_CELL.getStackForm(), new ItemStack(Items.PAPER, 2));
    }

    private static void torches(GTGameTestHelper test, Sources sources) throws IOException {
        var bucket = FluidUtil.getFilledBucket(Materials.Creosote.getFluid(1000));
        check(test, sources, bucket, new ItemStack(Items.BUCKET), new ItemStack(Blocks.TORCH, 16));
    }

    private static MetaTileEntityQuantumChest lockedSource(GTGameTestHelper test, Sources sources, ItemStack full) {
        var west = test.placeMTE(BENCH.west(), MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        var stock = west.getTypeValue();
        for (int i = 0; i < 2; i++) {
            test.assertTrue(stock.insertItem(i, full.copy(), false).isEmpty(), "West setup");
        }
        var data = west.writeToNBT(new NBTTagCompound());
        data.setBoolean("IsLocked", true);
        data.setTag("LockedStack", full.serializeNBT());
        west.readFromNBT(data);
        if (sources == Sources.EAST_ONLY) {
            filter(west, EnumFacing.EAST, ItemFilterMode.FILTER_EXTRACT, new ItemStack(Items.STICK));
        }
        return west;
    }

    private static void prepareRecipe(MetaTileEntityWorkbench bench, ItemStack full, boolean paper) {
        var internal = bench.getInternalInventory();
        for (int i = 0; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Items.COAL, 64));
        var grid = bench.getCraftingGrid();
        if (paper) {
            var mallet = ToolItems.SOFT_MALLET.get(Materials.Wood);
            grid.setStackInSlot(1, mallet.copy());
            for (int i = 3; i <= 5; i++) grid.setStackInSlot(i, OreDictUnifier.get(OrePrefix.dust, Materials.Paper));
            grid.setStackInSlot(7, full.copy());
            internal.setStackInSlot(0, OreDictUnifier.get(OrePrefix.dust, Materials.Paper, 64));
            // The reusable tool has multiple sources too. It must not take the container retry.
            bench.getToolInventory().setStackInSlot(0, mallet.copy());
            bench.getToolInventory().setStackInSlot(1, mallet.copy());
        } else {
            grid.setStackInSlot(0, new ItemStack(Blocks.WOOL));
            grid.setStackInSlot(1, full.copy());
            grid.setStackInSlot(3, new ItemStack(Items.STICK));
            internal.setStackInSlot(0, new ItemStack(Blocks.WOOL, 64));
            internal.setStackInSlot(1, new ItemStack(Items.STICK, 64));
        }
    }

    private static void check(GTGameTestHelper test, Sources sources, ItemStack full, ItemStack empty,
                              ItemStack result) throws IOException {
        var west = lockedSource(test, sources, full);
        test.setBlock(BENCH.east(), Blocks.CHEST.getDefaultState());
        var east = (TileEntityChest) test.tile(BENCH.east());
        for (int i = 0; i < east.getSizeInventory(); i++) {
            east.setInventorySlotContents(i, new ItemStack(Items.COAL, 64));
        }
        if (sources != Sources.WEST_ONLY) east.setInventorySlotContents(0, full.copy());
        var bench = bench(test);
        boolean paper = result.getItem() == Items.PAPER;
        prepareRecipe(bench, full, paper);
        var internal = bench.getInternalInventory();
        var tools = bench.getToolInventory().serializeNBT();
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            for (int i = 0; i < 36; i++) player.inventory.setInventorySlotContents(i, new ItemStack(Items.COAL, 64));
            player.openContainer.detectAndSendChanges();
            clickOutput(output, id, player.connection);
            var cursor = player.inventory.getItemStack();
            if (sources == Sources.WEST_ONLY) {
                test.assertTrue(cursor.isEmpty(), "Unexpected output");
                test.assertEquals(64, internal.getStackInSlot(0).getCount(), "Lost paper dust");
                test.assertEquals(tools, bench.getToolInventory().serializeNBT(), "Tool changed");
            } else {
                test.assertTrue(ItemStack.areItemStacksEqual(result, cursor), "Wrong output: " + cursor);
                test.assertTrue(ItemStack.areItemStacksEqual(empty, east.getStackInSlot(0)), "Missing empty container");
                test.assertEquals(64 - (paper ? 3 : 1), internal.getStackInSlot(0).getCount(), "Wrong input count");
                if (!paper) test.assertEquals(63, internal.getStackInSlot(1).getCount(), "Wrong stick count");
            }
            for (int i = 0; i < 2; i++) {
                test.assertTrue(ItemStack.areItemStacksEqual(full, west.getTypeValue().getStackInSlot(i)), "West " + i);
            }
            var saved = west.writeToNBT(new NBTTagCompound());
            test.assertTrue(saved.getBoolean("IsLocked"), "Lock cleared");
            test.assertEquals(full.serializeNBT(), saved.getCompoundTag("LockedStack"), "Lock sample changed");
        });
        test.succeedWhen(() -> true);
    }
}
