package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.covers.ItemFilterMode;
import gregtech.common.items.MetaItems;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.storage.MetaTileEntityQuantumChest;
import gregtech.common.metatileentities.workbench.MetaTileEntityWorkbench;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import java.io.IOException;

import static gregtech.gametest.QuantumWorkbenchGameTests.BENCH;
import static gregtech.gametest.WorkbenchGameTests.clickOutput;
import static gregtech.gametest.WorkbenchGameTests.withWorkbench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;

public final class WorkbenchContainerSpaceGameTests {

    private static MetaTileEntityWorkbench cakeBench(GTGameTestHelper test) {
        var bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        var internal = bench.getInternalInventory();
        Item[] recipe = { Items.MILK_BUCKET, Items.MILK_BUCKET, Items.MILK_BUCKET, Items.SUGAR, Items.EGG,
                Items.SUGAR, Items.WHEAT, Items.WHEAT, Items.WHEAT };
        for (int i = 0; i < recipe.length; i++) bench.getCraftingGrid().setStackInSlot(i, new ItemStack(recipe[i]));
        for (int i = 0; i < 17; i++) {
            internal.setStackInSlot(i, new ItemStack(i >= 3 && i < 9 ? recipe[i] : Items.REDSTONE, 5));
        }
        return bench;
    }

    @GTGameTest(batch = "world.workbench")
    public static void freeTwoMilkSlotsBesideCreativeSupply(GTGameTestHelper test) throws IOException {
        fullCake(test, true, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void freeTwoMilkSlotsBesideLargerChest(GTGameTestHelper test) throws IOException {
        fullCake(test, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void skipVisibleButBlockedMilkWhenReturningBuckets(GTGameTestHelper test) throws IOException {
        fullCake(test, false, true);
    }

    private static void fullCake(GTGameTestHelper test, boolean creative, boolean filtered) throws IOException {
        var blocked = filtered ? milkChest(test, BENCH.up(), 1, false) : null;
        if (blocked != null) {
            QuantumWorkbenchGameTests.filter(blocked, EnumFacing.DOWN, ItemFilterMode.FILTER_EXTRACT,
                    new ItemStack(Items.STICK));
        }
        var west = creative ? test.placeMTE(BENCH.west(), MetaTileEntities.CREATIVE_CHEST, EnumFacing.NORTH) :
                milkChest(test, BENCH.west(), 4, false);
        var milk = new ItemStack(Items.MILK_BUCKET);
        if (creative) {
            QuantumWorkbenchGameTests.enableCreative(west, milk);
            var data = west.writeToNBT(new NBTTagCompound());
            data.setInteger("ItemsPerCycle", 64);
            west.readFromNBT(data);
        }
        var east = milkChest(test, BENCH.east(), 2, false);
        var bench = cakeBench(test);
        bench.getInternalInventory().setStackInSlot(17, new ItemStack(Items.REDSTONE, 64));
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            for (int i = 0; i < 36; i++) {
                player.inventory.setInventorySlotContents(i, new ItemStack(Items.REDSTONE, 64));
            }
            player.openContainer.detectAndSendChanges();
            clickOutput(output, id, player.connection);
            test.assertEquals(Items.CAKE, player.inventory.getItemStack().getItem(), "No cake");
            if (blocked != null) test.assertEquals(1, count(blocked.getTypeValue(), milk), "Blocked milk");
            test.assertEquals(creative ? 1 : 3, count(west.getTypeValue(), milk), "West milk");
            test.assertEquals(0, count(east.getTypeValue(), milk), "East milk");
            test.assertEquals(3, count(east.getTypeValue(), new ItemStack(Items.BUCKET)), "East buckets");
        });
        test.succeedWhen(() -> true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void takeLastMilkFromSecondChestToFitBucket(GTGameTestHelper test) throws IOException {
        checkCoin(test, false, false);
    }

    @GTGameTest(batch = "world.workbench")
    public static void keepOriginalSourceWhenBackpackFitsBucket(GTGameTestHelper test) throws IOException {
        checkCoin(test, false, true);
    }

    @GTGameTest(batch = "world.workbench")
    public static void rejectCoinWhenOnlyEmptyChestWouldBeLocked(GTGameTestHelper test) throws IOException {
        checkCoin(test, true, false);
    }

    private static void checkCoin(GTGameTestHelper test, boolean locked, boolean room) throws IOException {
        var west = milkChest(test, BENCH.west(), 2, false);
        var east = milkChest(test, BENCH.east(), 1, locked);
        var bench = test.placeMTE(BENCH, MetaTileEntities.WORKBENCH, EnumFacing.NORTH);
        ItemStack[] inputs = { OreDictUnifier.get(OrePrefix.dust, Materials.Cocoa),
                OreDictUnifier.get(OrePrefix.foil, Materials.Gold), new ItemStack(Items.MILK_BUCKET),
                new ItemStack(Items.SUGAR) };
        var internal = bench.getInternalInventory();
        for (int i = 0; i < internal.getSlots(); i++) internal.setStackInSlot(i, new ItemStack(Items.COAL, 64));
        for (int i = 0; i < inputs.length; i++) {
            bench.getCraftingGrid().setStackInSlot(i, inputs[i].copy());
            if (i == 2) continue;
            var stock = inputs[i].copy();
            stock.setCount(2);
            internal.setStackInSlot(i, stock);
        }
        withWorkbench(test, BENCH, (player, output, id, channel) -> {
            for (int i = 0; i < (room ? 35 : 36); i++) {
                player.inventory.setInventorySlotContents(i, new ItemStack(Items.COAL, 64));
            }
            player.openContainer.detectAndSendChanges();
            clickOutput(output, id, player.connection);
            int crafts = locked ? 0 : 1;
            var expected = locked ? ItemStack.EMPTY : MetaItems.COIN_CHOCOLATE.getStackForm();
            test.assertTrue(ItemStack.areItemStacksEqual(expected, player.inventory.getItemStack()), "Coin");
            var milk = new ItemStack(Items.MILK_BUCKET);
            test.assertEquals(room ? 1 : 2, count(west.getTypeValue(), milk), "Wrong source");
            test.assertEquals(room ? 1 : 1 - crafts, count(east.getTypeValue(), milk), "Milk");
            test.assertEquals(room ? 1 : 0, count(new PlayerMainInvWrapper(player.inventory),
                    new ItemStack(Items.BUCKET)), "Player bucket");
            test.assertEquals(room ? 0 : crafts, count(east.getTypeValue(), new ItemStack(Items.BUCKET)), "Bucket");
            test.assertEquals(2 - crafts, count(internal, new ItemStack(Items.SUGAR)), "Sugar");
        });
        test.succeedWhen(() -> true);
    }

    private static MetaTileEntityQuantumChest milkChest(GTGameTestHelper test, BlockPos pos, int count, boolean lock) {
        var chest = test.placeMTE(pos, MetaTileEntities.QUANTUM_CHEST[0], EnumFacing.NORTH);
        for (int i = 0; i < count; i++) {
            var left = chest.getTypeValue().insertItem(i == 0 ? 0 : 1, new ItemStack(Items.MILK_BUCKET), false);
            test.assertTrue(left.isEmpty(), "Milk setup");
        }
        if (lock) {
            NBTTagCompound data = chest.writeToNBT(new NBTTagCompound());
            data.setBoolean("IsLocked", true);
            data.setTag("LockedStack", new ItemStack(Items.MILK_BUCKET).serializeNBT());
            chest.readFromNBT(data);
        }
        return chest;
    }
}
