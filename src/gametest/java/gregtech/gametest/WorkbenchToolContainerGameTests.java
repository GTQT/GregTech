package gregtech.gametest;

import gregtech.api.unification.OreDictUnifier;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.OrePrefix;
import gregtech.common.items.ToolItems;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.CapabilityItemHandler;

import java.io.IOException;

import static gregtech.gametest.WorkbenchSubstitutionGameTests.bench;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.click;
import static gregtech.gametest.WorkbenchSubstitutionGameTests.count;

public final class WorkbenchToolContainerGameTests {

    @GTGameTest(batch = "world.workbench")
    public static void paperWithToolbeltAndOneWaterSource(GTGameTestHelper test) throws IOException {
        paper(test, 1);
    }

    @GTGameTest(batch = "world.workbench")
    public static void paperWithToolbeltAndTwoWaterSources(GTGameTestHelper test) throws IOException {
        paper(test, 2);
    }

    private static void paper(GTGameTestHelper test, int sources) throws IOException {
        var bench = bench(test);
        var mallet = ToolItems.SOFT_MALLET.get(Materials.Wood);
        var belt = ToolItems.TOOLBELT.get(Materials.Steel);
        var tools = belt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        test.assertTrue(tools.insertItem(0, mallet.copy(), false).isEmpty(), "Belt setup");
        var internal = bench.getInternalInventory();
        internal.setStackInSlot(0, belt);
        internal.setStackInSlot(1, OreDictUnifier.get(OrePrefix.dust, Materials.Paper, 3));
        for (int i = 0; i < sources; i++) internal.setStackInSlot(i + 2, new ItemStack(Items.WATER_BUCKET));
        var grid = bench.getCraftingGrid();
        grid.setStackInSlot(1, mallet.copy());
        for (int i = 3; i <= 5; i++) grid.setStackInSlot(i, OreDictUnifier.get(OrePrefix.dust, Materials.Paper));
        grid.setStackInSlot(7, new ItemStack(Items.WATER_BUCKET));
        click(test, bench, new ItemStack(Items.PAPER, 2), false, true);
        test.assertEquals(belt.getItem(), internal.getStackInSlot(0).getItem(), "Returned belt");
        test.assertEquals(1, count(internal, new ItemStack(Items.BUCKET)), "Empty bucket");
        test.assertEquals(sources - 1, count(internal, new ItemStack(Items.WATER_BUCKET)), "Spare water");
        test.succeedWhen(() -> true);
    }
}
