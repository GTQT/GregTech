package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;
import gregtech.gametest.WorkbenchBackpackChecks.Backpack;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;

import java.io.IOException;
import java.io.UncheckedIOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.QuantumWorkbenchGameTests.CONTROLLER;
import static gregtech.gametest.QuantumWorkbenchGameTests.checkTemplate;
import static gregtech.gametest.QuantumWorkbenchGameTests.enableCreative;
import static gregtech.gametest.QuantumWorkbenchGameTests.filter;
import static gregtech.gametest.WorkbenchBackpackChecks.checkBackpack;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;

public final class QuantumWorkbenchReturnGameTests {

    private enum Supply {
        CREATIVE,
        LOCKED_VIRTUAL,
        LOCKED_BOTH
    }

    @GTGameTest(batch = "world")
    public static void lockedChestReturnsThreeBucketsFromCake(GTGameTestHelper test) {
        checkReturns(test, Supply.LOCKED_BOTH, false, Backpack.UNUSED);
    }

    @GTGameTest(batch = "world")
    public static void creativeMilkReturnsBucketFromChocolateCoin(GTGameTestHelper test) {
        checkReturns(test, Supply.CREATIVE, false, Backpack.UNUSED);
    }

    @GTGameTest(batch = "world")
    public static void lastLockedVirtualBucketViaProxy(GTGameTestHelper test) {
        checkReturns(test, Supply.LOCKED_VIRTUAL, false, Backpack.UNUSED);
    }

    @GTGameTest(batch = "world")
    public static void lastLockedVirtualBucketViaDirectChest(GTGameTestHelper test) {
        checkReturns(test, Supply.LOCKED_VIRTUAL, true, Backpack.UNUSED);
    }

    @GTGameTest(batch = "world")
    public static void creativeMilkViaDirectChest(GTGameTestHelper test) {
        checkReturns(test, Supply.CREATIVE, true, Backpack.UNUSED);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftReturnsBucketBeforeHotbarSwap(GTGameTestHelper test) {
        checkReturns(test, Supply.LOCKED_VIRTUAL, true, Backpack.SHIFT_SWAP);
    }

    @GTGameTest(batch = "world.workbench")
    public static void shiftThenSwapReturnedBucketCorrectsBothSlots(GTGameTestHelper test) {
        checkReturns(test, Supply.LOCKED_VIRTUAL, true, Backpack.SWAP_BUCKET);
    }

    @GTGameTest(batch = "world.workbench")
    public static void returnBucketIntoEmptyBackpack(GTGameTestHelper test) {
        checkReturns(test, Supply.LOCKED_VIRTUAL, true, Backpack.EMPTY);
    }

    @GTGameTest(batch = "world.workbench")
    public static void mergeBucketInLastBackpackSlot(GTGameTestHelper test) {
        checkReturns(test, Supply.LOCKED_VIRTUAL, true, Backpack.MERGE);
    }

    @GTGameTest(batch = "world.workbench")
    public static void fullBackpackKeepsMilkAndIngredients(GTGameTestHelper test) {
        checkReturns(test, Supply.LOCKED_VIRTUAL, true, Backpack.FULL);
    }

    private static void checkReturns(GTGameTestHelper test, Supply supply, boolean direct, Backpack backpack) {
        boolean creative = supply == Supply.CREATIVE;
        boolean cake = supply == Supply.LOCKED_BOTH;
        var controller = test.placeMTE(CONTROLLER, MetaTileEntities.QUANTUM_STORAGE_CONTROLLER, EnumFacing.NORTH);
        var proxy = direct ? null : test.placeMTE(CONTROLLER.east(), MetaTileEntities.QUANTUM_STORAGE_PROXY,
                EnumFacing.NORTH);
        var power = test.placeMTE(CONTROLLER.west(), MetaTileEntities.ENERGY_INPUT_HATCH[2], EnumFacing.NORTH);
        power.getEnergyContainer().setEnergyStored(10_000);
        if (!direct) test.placeMTE(CONTROLLER.up(), MetaTileEntities.QUANTUM_STORAGE_EXTENDER, EnumFacing.NORTH);
        var chest = test.placeMTE(direct ? CONTROLLER.east() : CONTROLLER.up(2),
                creative ? MetaTileEntities.CREATIVE_CHEST : MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        controller.rebuildNetwork();
        test.succeedWhen(() -> {
            if (!controller.isPowered()) return false;
            ItemStack milk = new ItemStack(Items.MILK_BUCKET);
            filter(controller, EnumFacing.SOUTH, ItemFilterMode.FILTER_EXTRACT, milk.copy());
            if (proxy != null) {
                filter(proxy, EnumFacing.WEST, ItemFilterMode.FILTER_INSERT, new ItemStack(Items.BUCKET));
            }
            if (creative) {
                enableCreative(chest, milk);
            } else {
                if (cake) chest.getExportItems().setStackInSlot(0, milk.copy());
                var left = chest.getTypeValue().insertItem(1, new ItemStack(Items.MILK_BUCKET, cake ? 2 : 1), false);
                test.assertTrue(left.isEmpty(), "Failed to load virtual milk");
                NBTTagCompound data = chest.writeToNBT(new NBTTagCompound());
                data.setBoolean("IsLocked", true);
                data.setTag("LockedStack", milk.serializeNBT());
                chest.readFromNBT(data);
            }
            var bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
            var matrix = !cake ? new ItemStack[] { OreDictUnifier.get(OrePrefix.dust, Materials.Cocoa),
                    OreDictUnifier.get(OrePrefix.foil, Materials.Gold), milk, new ItemStack(Items.SUGAR) } :
                    new ItemStack[] { milk, milk, milk, new ItemStack(Items.SUGAR), new ItemStack(Items.EGG),
                            new ItemStack(Items.SUGAR), new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT),
                            new ItemStack(Items.WHEAT) };
            for (int i = 0; i < matrix.length; i++) {
                bench.getCraftingGrid().setStackInSlot(i, matrix[i].copy());
                if (matrix[i].getItem() != Items.MILK_BUCKET) {
                    bench.getInternalInventory().setStackInSlot(i, matrix[i].copy());
                }
            }
            try {
                if (backpack != Backpack.UNUSED) {
                    checkBackpack(test, bench, backpack);
                } else {
                    checkCraft(test, bench, cake ? new ItemStack(Items.CAKE) : MetaItems.COIN_CHOCOLATE.getStackForm(),
                            cake ? 3 : 1);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (backpack == Backpack.FULL) {
                test.assertTrue(ItemStack.areItemStacksEqual(milk, chest.getTypeValue().getStackInSlot(1)), "Milk");
                test.assertTrue(chest.getTypeValue().getStackInSlot(0).isEmpty(), "Changed export slot");
            } else if (creative) checkTemplate(test, chest, milk);
            else {
                test.assertTrue(chest.getTypeValue().getStackInSlot(0).isEmpty(), "Export not consumed");
                test.assertTrue(chest.getTypeValue().getStackInSlot(1).isEmpty(), "Virtual milk not consumed");
            }
            return true;
        });
    }

    private static void checkCraft(GTGameTestHelper test, MetaTileEntityWorkbench bench, ItemStack result,
                                   int expectedBuckets) throws IOException {
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            var logic = bench.getCraftingRecipeLogic();
            logic.detectAndSendChanges(false);
            test.assertEquals(expectedBuckets, logic.countItemInInventory(new ItemStack(Items.MILK_BUCKET)), "Milk");
            test.assertTrue(logic.attemptMatchRecipe(), "Missing ingredients");
            test.assertTrue(ItemStack.areItemStacksEqual(result, output.getIngredient()), "Preview");
            WorkbenchGameTests.clickOutput(output, id, player.connection);
            test.assertTrue(ItemStack.areItemStacksEqual(result, player.inventory.getItemStack()), "Output");
            test.assertEquals(1, bench.getItemsCrafted(), "Craft count");
            var internal = bench.getInternalInventory();
            int buckets = 0;
            for (int i = 0; i < internal.getSlots(); i++) {
                ItemStack stack = internal.getStackInSlot(i);
                if (stack.isEmpty()) continue;
                test.assertEquals(Items.BUCKET, stack.getItem(), "Unconsumed ingredient");
                buckets += stack.getCount();
            }
            test.assertEquals(expectedBuckets, buckets, "Buckets returned to workbench");
            test.assertTrue(player.inventory.mainInventory.stream().allMatch(ItemStack::isEmpty), "Extra returns");
        });
    }
}
