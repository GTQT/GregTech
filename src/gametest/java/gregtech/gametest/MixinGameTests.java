package gregtech.gametest;

import gregtech.api.unification.material.Materials;
import gregtech.common.items.ToolItems;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.RecipeRepairItem;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayerFactory;

public final class MixinGameTests {

    @GTGameTest(batch = "mixins")
    public static void repairsToolsAndAppliesLateChiselMixin(GTGameTestHelper test) {
        InventoryCrafting grid = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(net.minecraft.entity.player.EntityPlayer player) {
                return true;
            }
        }, 2, 2);

        RecipeRepairItem repair = new RecipeRepairItem();
        ItemStack worn = ToolItems.PICKAXE.get(Materials.Steel);
        worn.setItemDamage(worn.getMaxDamage() * 3 / 4);
        grid.setInventorySlotContents(0, worn);
        grid.setInventorySlotContents(1, worn.copy());
        test.assertTrue(repair.matches(grid, test.world()), "The early mixin must match genuine GT steel pickaxes");
        ItemStack result = repair.getCraftingResult(grid);
        test.assertTrue(!result.isEmpty() && result.getItem() == worn.getItem(), "Repair must produce one GT tool");
        test.assertEquals(Materials.Steel, ToolItems.PICKAXE.getToolMaterial(result), "Repair lost GT tool material");
        test.assertTrue(result.getItemDamage() < worn.getItemDamage(), "Repair did not restore NBT durability");
        ForgeHooks.setCraftingPlayer(FakePlayerFactory.getMinecraft(test.world()));
        try {
            test.assertTrue(repair.getRemainingItems(grid).stream().allMatch(ItemStack::isEmpty),
                    "Inputs must be consumed so repair cannot duplicate GT tools");
        } finally {
            ForgeHooks.setCraftingPlayer(null);
        }

        grid.setInventorySlotContents(0, new ItemStack(Items.IRON_PICKAXE, 1, 150));
        grid.setInventorySlotContents(1, new ItemStack(Items.IRON_PICKAXE, 1, 150));
        test.assertTrue(repair.matches(grid, test.world()), "Vanilla tool repair must still match");
        test.assertEquals(Items.IRON_PICKAXE, repair.getCraftingResult(grid).getItem(), "Vanilla tool repair output");

        Block marble = Block.REGISTRY.getObject(new ResourceLocation("chisel", "marble2"));
        test.assertTrue(marble != Blocks.AIR, "Chisel's registered marble is required for the late mixin test");
        BlockPos marblePos = new BlockPos(8, 0, 8);
        test.setBlock(marblePos, marble.getDefaultState());
        test.assertEquals("pickaxe", marble.getHarvestTool(test.world().getBlockState(test.absolute(marblePos))),
                "The late Chisel constructor mixin must assign the harvest tool");
        test.succeedWhen(() -> true);
    }
}
