package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.ItemHandlerList;
import gregtech.api.capability.impl.ItemHandlerProxy;
import gregtech.api.modules.IModuleManager;
import gregtech.api.util.DummyContainer;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static gregtech.common.metatileentities.workbench.AutoWorkbenchAndCraftingConsumptionTest.consume;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkbenchRemainingAndProxySafetyTest {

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
    void extractOnlyProxySlotRoutesReturnedContainerToWorkbenchStorage() {
        Item filledBucket = new Item().setContainerItem(Items.BUCKET).setMaxStackSize(1);
        ItemStackHandler machineExport = new ItemStackHandler(1);
        machineExport.setStackInSlot(0, new ItemStack(filledBucket));
        ItemHandlerProxy proxy = new ItemHandlerProxy(new ItemStackHandler(0), machineExport);
        ItemStackHandler workbenchChest = new ItemStackHandler(1);
        ItemHandlerList combined = new ItemHandlerList(proxy, workbenchChest);

        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(new ItemStack(filledBucket), 1);
        assertTrue(consume(combined, required, null, null));
        assertTrue(machineExport.getStackInSlot(0).isEmpty());
        assertSame(Items.BUCKET, workbenchChest.getStackInSlot(0).getItem());
    }

    @Test
    void vanillaInvWrapperAndRecipeRemainingItemsPreventExtraContainerDuplication() {
        Item filled = new Item().setContainerItem(Items.BUCKET);
        InventoryBasic chest = new InventoryBasic("test", false, 1);
        chest.setInventorySlotContents(0, new ItemStack(filled, 1));
        InvWrapper wrapper = new InvWrapper(chest);

        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(new ItemStack(filled), 1);
        InventoryCrafting matrix = new InventoryCrafting(new DummyContainer(), 3, 3);
        matrix.setInventorySlotContents(0, new ItemStack(filled));

        assertTrue(consume(wrapper, required, recipeStub(new ItemStack(Items.BREAD), true), matrix));
        assertTrue(chest.getStackInSlot(0).isEmpty());

        chest.setInventorySlotContents(0, new ItemStack(filled, 1));
        assertTrue(consume(wrapper, required, recipeStub(new ItemStack(Items.BREAD), false), matrix));
        assertSame(Items.BUCKET, chest.getStackInSlot(0).getItem());
    }

    @Test
    void rejectsOversizedNbtCellAndPrefersExactNbtMatchBeforeFallback() {
        Item cell = new Item().setMaxStackSize(1);
        ItemStack cell1000 = taggedStack(cell, 1000);
        ItemStack cell8000 = taggedStack(cell, 8000);
        InventoryCrafting matrix = new InventoryCrafting(new DummyContainer(), 3, 3);
        matrix.setInventorySlotContents(0, cell1000.copy());
        IRecipe exact1000Recipe = recipeStub(new ItemStack(Items.CLAY_BALL), true);
        when(exact1000Recipe.getCraftingResult(any(InventoryCrafting.class))).thenAnswer(call -> {
            InventoryCrafting inv = call.getArgument(0);
            NBTTagCompound tag = inv.getStackInSlot(0).getTagCompound();
            return tag != null && tag.getInteger("Amount") == 1000 ? new ItemStack(Items.CLAY_BALL) : ItemStack.EMPTY;
        });
        var required = CraftingChainSolver.createMissingItemsMap();
        required.put(cell1000.copy(), 1);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, cell8000.copy());
        assertFalse(consume(inv, required, exact1000Recipe, matrix));
        assertEquals(8000, inv.getStackInSlot(0).getTagCompound().getInteger("Amount"));
        inv.setStackInSlot(1, cell1000.copy());
        assertTrue(consume(inv, required, exact1000Recipe, matrix));
        assertEquals(8000, inv.getStackInSlot(0).getTagCompound().getInteger("Amount"));
        assertTrue(inv.getStackInSlot(1).isEmpty());
    }

    private static ItemStack taggedStack(Item item, int amount) {
        ItemStack stack = new ItemStack(item);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Amount", amount);
        stack.setTagCompound(tag);
        return stack;
    }

    @Test
    void autoWorkbenchHonorsRecipeRemainingItemsAndOverflow() {
        MetaTileEntityAutoWorkbench bench = new MetaTileEntityAutoWorkbench(
                new ResourceLocation("gregtech", "test_auto_workbench_ext"), 1);
        Item containerItem = new Item().setContainerItem(new Item().setMaxStackSize(1)).setMaxStackSize(1);
        bench.getBenchInventory().setStackInSlot(0, new ItemStack(containerItem));
        bench.getBenchInventory().setStackInSlot(1, new ItemStack(containerItem));
        for (int s = 9; s < 17; s++) {
            bench.getBenchInventory().setStackInSlot(s, new ItemStack(Items.FLINT));
        }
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
    void autoWorkbenchExternalHandlersAndLastDurabilityPointBehaveCorrectly() {
        MetaTileEntityAutoWorkbench bench = new MetaTileEntityAutoWorkbench(
                new ResourceLocation("gregtech", "test_auto_workbench_ext"), 1);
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

        IItemHandler sideCap = bench.getExternalItemHandler(EnumFacing.UP);
        IItemHandler outCap = bench.getExternalItemHandler(bench.getOutputFacing());
        assertNotNull(sideCap);
        assertNotNull(outCap);
        assertEquals(1, outCap.insertItem(0, new ItemStack(Items.STICK), true).getCount());
        assertSame(tool, outCap.extractItem(9, 1, true).getItem());
        assertSame(Items.CAKE, outCap.extractItem(18, 1, false).getItem());
    }

    private static IRecipe recipeStub(ItemStack output, boolean consumeContainers) {
        IRecipe recipe = mock(IRecipe.class);
        when(recipe.matches(any(InventoryCrafting.class), any())).thenReturn(true);
        when(recipe.getCraftingResult(any(InventoryCrafting.class))).thenAnswer(c -> output.copy());
        when(recipe.getRecipeOutput()).thenReturn(output);
        when(recipe.getRemainingItems(any(InventoryCrafting.class))).thenAnswer(call -> {
            InventoryCrafting inv = call.getArgument(0);
            if (consumeContainers) return NonNullList.withSize(inv.getSizeInventory(), ItemStack.EMPTY);
            return net.minecraftforge.common.ForgeHooks.defaultRecipeGetRemainingItems(inv);
        });
        return recipe;
    }
}
