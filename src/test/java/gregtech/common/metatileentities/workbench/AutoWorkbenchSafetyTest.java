package gregtech.common.metatileentities.workbench;

import gregtech.api.items.toolitem.IGTToolDefinition;
import gregtech.api.items.toolitem.ItemGTTool;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AutoWorkbenchSafetyTest {

    private static IModuleManager previousModuleManager;

    @BeforeAll
    static void initialize() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void savesAndDropsOnlyTheRealMachineInventory() {
        var original = newBench("test_auto_workbench");
        original.getTemplateInventory().setStackInSlot(0, new ItemStack(Items.PAPER));
        original.getPreviewInventory().setStackInSlot(0, new ItemStack(Items.BOOK));
        original.getBenchInventory().setStackInSlot(0, new ItemStack(Items.STICK));
        original.getBenchInventory().setStackInSlot(12, new ItemStack(Items.BUCKET));
        original.getBenchInventory().setStackInSlot(18, new ItemStack(Items.BREAD));
        var loaded = newBench("test_auto_workbench");
        loaded.readFromNBT(original.writeToNBT(new NBTTagCompound()));
        assertSame(Items.BUCKET, loaded.getBenchInventory().getStackInSlot(12).getItem());
        assertSame(Items.PAPER, loaded.getTemplateInventory().getStackInSlot(0).getItem());
        assertSame(Items.BOOK, loaded.getPreviewInventory().getStackInSlot(0).getItem());
        List<ItemStack> dropped = new ArrayList<>();
        loaded.clearMachineInventory(dropped);
        assertEquals(3, dropped.size());
        assertTrue(dropped.stream().anyMatch(stack -> stack.getItem() == Items.STICK));
        assertTrue(dropped.stream().anyMatch(stack -> stack.getItem() == Items.BUCKET));
        assertTrue(dropped.stream().anyMatch(stack -> stack.getItem() == Items.BREAD));
        assertTrue(loaded.getTemplateInventory().getStackInSlot(0).isEmpty());
        assertTrue(loaded.getPreviewInventory().getStackInSlot(0).isEmpty());
    }

    @Test
    void honorsRecipeRemainingItemsAndAbortsOnBufferOverflow() {
        var bench = newBench("test_auto_workbench_overflow");
        Item containerItem = new Item().setContainerItem(new Item().setMaxStackSize(1)).setMaxStackSize(1);
        bench.getBenchInventory().setStackInSlot(0, new ItemStack(containerItem));
        bench.getBenchInventory().setStackInSlot(1, new ItemStack(containerItem));
        for (int s = 9; s < 17; s++) bench.getBenchInventory().setStackInSlot(s, new ItemStack(Items.FLINT));
        ItemStack[] grid = new ItemStack[9];
        grid[0] = new ItemStack(containerItem);
        grid[1] = new ItemStack(containerItem);
        assertTrue(bench.tryConsumeAndReturn(grid, recipeStub(new ItemStack(Items.CAKE), false),
                new ItemStack(Items.CAKE)).isEmpty());
        assertEquals(1, bench.getBenchInventory().getStackInSlot(0).getCount());
        assertEquals(1, bench.getBenchInventory().getStackInSlot(1).getCount());

        ItemStack crafted = bench.tryConsumeAndReturn(grid, recipeStub(new ItemStack(Items.CAKE), true),
                new ItemStack(Items.CAKE));
        assertSame(Items.CAKE, crafted.getItem());
        assertTrue(bench.getBenchInventory().getStackInSlot(17).isEmpty());
    }

    @Test
    void externalHandlersAndLastDurabilityPointBehaveCorrectly() {
        var bench = newBench("test_auto_workbench_ext");
        Item tool = new Item().setMaxStackSize(1).setMaxDamage(5);
        bench.getBenchInventory().setStackInSlot(0, new ItemStack(tool, 1, 4));
        bench.getBenchInventory().setStackInSlot(18, new ItemStack(Items.CAKE));
        ItemStack[] grid = new ItemStack[9];
        grid[0] = new ItemStack(tool, 1, 4);
        IRecipe toolRecipe = recipeStub(new ItemStack(Items.STICK), true);
        NonNullList<ItemStack> rem = NonNullList.withSize(9, ItemStack.EMPTY);
        rem.set(0, new ItemStack(tool, 1, 5));
        when(toolRecipe.getRemainingItems(any(InventoryCrafting.class))).thenReturn(rem);
        assertSame(Items.STICK, bench.tryConsumeAndReturn(grid, toolRecipe, new ItemStack(Items.STICK)).getItem());
        assertEquals(5, bench.getBenchInventory().getStackInSlot(9).getItemDamage());

        IItemHandler outCap = bench.getExternalItemHandler(bench.getOutputFacing());
        assertEquals(1, outCap.insertItem(0, new ItemStack(Items.STICK), true).getCount());
        assertSame(tool, outCap.extractItem(9, 1, true).getItem());
        assertSame(Items.CAKE, outCap.extractItem(18, 1, false).getItem());
    }

    @Test
    void gtToolConsumesFinalDurabilityUseInsteadOfStallingInBuffer() {
        var bench = newBench("test_auto_workbench_gt_tool");
        ItemGTTool gtTool = createTestGtTool("test_bench_gt_tool");
        bench.getBenchInventory().setStackInSlot(9, gtToolStack(gtTool, "iron", 8));
        ItemStack[] grid = new ItemStack[9];
        grid[0] = gtToolStack(gtTool, "iron", 0);
        ItemStack crafted = bench.tryConsumeAndReturn(grid, recipeStub(new ItemStack(Items.STICK), false),
                new ItemStack(Items.STICK));
        assertSame(Items.STICK, crafted.getItem());
        assertTrue(bench.getBenchInventory().getStackInSlot(9).isEmpty());
    }

    @Test
    void modeZeroRetainsReusableToolsAndTankRefillableBuckets() {
        var bench = newBench("test_auto_workbench_retain");
        ItemGTTool gtTool = createTestGtTool("test_bench_retain_tool");
        Item cell = RecipeUnitTestFixtures.fluidContainerItem(1000);
        ItemStack waterCell = new ItemStack(cell);
        waterCell.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(FluidRegistry.WATER, 1000), true);
        bench.getTemplateInventory().setStackInSlot(0, gtToolStack(gtTool, "iron", 0));
        bench.getTemplateInventory().setStackInSlot(1, waterCell);
        bench.getBenchInventory().setStackInSlot(9, gtToolStack(gtTool, "iron", 4));
        bench.getBenchInventory().setStackInSlot(10, new ItemStack(cell));
        IItemHandler outCap = bench.getExternalItemHandler(bench.getOutputFacing());
        IItemHandler sideCap = bench.getExternalItemHandler(EnumFacing.UP);
        assertTrue(outCap.extractItem(9, 1, true).isEmpty());
        assertTrue(sideCap.extractItem(9, 1, true).isEmpty());
        assertSame(cell, outCap.extractItem(10, 1, true).getItem());
        bench.getTank().fill(new FluidStack(FluidRegistry.WATER, 500), true);
        assertTrue(outCap.extractItem(10, 1, true).isEmpty());
        assertTrue(sideCap.extractItem(10, 1, true).isEmpty());
    }

    private static MetaTileEntityAutoWorkbench newBench(String path) {
        return new MetaTileEntityAutoWorkbench(new ResourceLocation("gregtech", path), 1);
    }

    private static ItemGTTool createTestGtTool(String name) {
        IGTToolDefinition stats = mock(IGTToolDefinition.class);
        when(stats.getToolDamagePerCraft(any(ItemStack.class))).thenReturn(2);
        return new ItemGTTool("gregtech", name, -1, stats, null, false,
                Collections.emptySet(), "testBenchTool", Collections.emptyList(), null) {
            @Override
            public int getMaxDamage(ItemStack stack) { return 9; }
            @Override
            public int getDamage(ItemStack stack) {
                return stack.hasTagCompound() ? stack.getTagCompound().getCompoundTag("GT.Tool").getInteger("Durability") : 0;
            }
            @Override
            public boolean hasContainerItem(ItemStack stack) { return true; }
            @Override
            public ItemStack getContainerItem(ItemStack stack) {
                int next = getDamage(stack) + 2;
                return next > getMaxDamage(stack) ? ItemStack.EMPTY : gtToolStack(this, "iron", next);
            }
        };
    }

    private static ItemStack gtToolStack(ItemGTTool tool, String material, int durability) {
        ItemStack stack = new ItemStack(tool);
        NBTTagCompound toolTag = new NBTTagCompound();
        toolTag.setString("Material", material);
        toolTag.setInteger("Durability", durability);
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("GT.Tool", toolTag);
        stack.setTagCompound(root);
        return stack;
    }

    private static IRecipe recipeStub(ItemStack output, boolean consumeContainers) {
        IRecipe recipe = mock(IRecipe.class);
        when(recipe.matches(any(InventoryCrafting.class), any())).thenReturn(true);
        when(recipe.getCraftingResult(any(InventoryCrafting.class))).thenAnswer(c -> output.copy());
        when(recipe.getRecipeOutput()).thenReturn(output);
        when(recipe.getRemainingItems(any(InventoryCrafting.class))).thenAnswer(call -> {
            InventoryCrafting inv = call.getArgument(0);
            if (consumeContainers) return NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY);
            return ForgeHooks.defaultRecipeGetRemainingItems(inv);
        });
        return recipe;
    }
}
