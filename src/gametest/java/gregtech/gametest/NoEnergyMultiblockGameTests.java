package gregtech.gametest;

import gregtech.api.capability.impl.MultiblockRecipeLogic;
import gregtech.api.recipes.Recipe;
import gregtech.api.recipes.logic.CrossRecipeParallelScheduler;
import gregtech.api.unification.material.Materials;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.blocks.wood.BlockGregPlanks;
import gregtech.common.metatileentities.MetaTileEntities;
import gregtech.common.metatileentities.multi.MetaTileEntitySawMill;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.IItemHandler;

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
        });
        test.succeedWhen(() -> {
            int planks = count(mill.getOutputInventory(), Item.getItemFromBlock(Blocks.PLANKS));
            if (planks == 0) return false;
            test.assertEquals(12, planks, "First cycle must produce both sets of planks");
            test.assertEquals(0, count(mill.getInputInventory(), Item.getItemFromBlock(Blocks.LOG)), "Unconsumed logs");
            return true;
        });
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
