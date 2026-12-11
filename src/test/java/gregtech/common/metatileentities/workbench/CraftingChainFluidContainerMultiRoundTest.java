package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.common.crafting.GTShapedOreRecipe;
import gregtech.common.metatileentities.workbench.CraftingChainSolver.ChainResult;
import gregtech.common.metatileentities.workbench.CraftingRecipeMemory.MemorizedRecipe;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.shapeless;
import static gregtech.common.metatileentities.workbench.CraftingChainRoundAtomicityTest.stepOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class CraftingChainFluidContainerMultiRoundTest {

    private static Item fluidCell;

    @BeforeAll
    static void setUpClass() {
        AutoWorkbenchFluidReplaceTest.setUpClass();
        fluidCell = new Item() {
            { setMaxStackSize(16); }
            @Override public boolean hasContainerItem(@NotNull ItemStack stack) { return true; }
            @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack stack,
                                                                            @Nullable NBTTagCompound nbt) {
                return new GTFluidHandlerItemStack(stack, 4_000);
            }
        };
    }

    @AfterAll
    static void tearDownClass() {
        AutoWorkbenchFluidReplaceTest.tearDownClass();
    }

    @Test
    void rejectsWrongFluidSubRecipeAndCountsZeroDosesForMismatchedFluidContainer() {
        ItemStack water1k = cellWith(FluidRegistry.WATER, 1_000);
        ItemStack lava1k = cellWith(FluidRegistry.LAVA, 1_000);
        IRecipe demandLava = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "c2_lava"),
                new ItemStack(Items.BLAZE_ROD), "F", 'F', lava1k);
        IRecipe craftWrongCell = shapeless(water1k.copy(), Ingredient.fromItem(Items.SNOWBALL));
        IRecipe craftRightCell = shapeless(lava1k.copy(), Ingredient.fromItem(Items.COAL));
        MemorizedRecipe root = stepOf(demandLava, new ItemStack(Items.BLAZE_ROD), lava1k).recipe;
        MemorizedRecipe wrongMem = stepOf(craftWrongCell, water1k, new ItemStack(Items.SNOWBALL)).recipe;
        MemorizedRecipe rightMem = stepOf(craftRightCell, lava1k, new ItemStack(Items.COAL)).recipe;

        assertEquals(0, CraftingChainSolver.countContainerDoses(
                CraftingChainSolver.findReusableFluidIngredient(demandLava, lava1k), water1k));
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.SNOWBALL, 1));
        inv.setStackInSlot(1, new ItemStack(Items.COAL, 1));
        CraftingChainSolver solver = new CraftingChainSolver();
        assertFalse(solver.solve(root, Collections.singletonList(wrongMem), inv, m -> craftWrongCell.matches(m, null) ? craftWrongCell : demandLava, s -> 1).canExecute);
        ChainResult withRight = solver.solve(root, Arrays.asList(wrongMem, rightMem), inv,
                m -> m.getStackInSlot(0).getItem() == Items.COAL ? craftRightCell :
                        (m.getStackInSlot(0).getItem() == Items.SNOWBALL ? craftWrongCell : demandLava), s -> 1);
        assertTrue(withRight.canExecute);
        assertEquals(craftRightCell, withRight.steps.get(0).matchedRecipe);
    }

    @Test
    void sharedFluidLedgerPreventsDoubleCountingDifferentDoseSizesFromSingleDrum() {
        ItemStack water500 = cellWith(FluidRegistry.WATER, 500);
        ItemStack water1k = cellWith(FluidRegistry.WATER, 1_000);
        ItemStack water1500 = cellWith(FluidRegistry.WATER, 1_500);
        IRecipe child = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "c3_child"),
                new ItemStack(Items.CLAY_BALL), "AF", 'A', new ItemStack(Items.FLINT), 'F', water500);
        IRecipe parent = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "c3_parent"),
                new ItemStack(Items.BRICK), "BF", 'B', new ItemStack(Items.CLAY_BALL), 'F', water1k);
        MemorizedRecipe childMem = stepOf(child, new ItemStack(Items.CLAY_BALL), new ItemStack(Items.FLINT), water500).recipe;
        MemorizedRecipe parentMem = stepOf(parent, new ItemStack(Items.BRICK), new ItemStack(Items.CLAY_BALL), water1k).recipe;
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.FLINT, 1));
        inv.setStackInSlot(1, water1k.copy());

        CraftingChainSolver solver = new CraftingChainSolver();
        List<MemorizedRecipe> all = Collections.singletonList(childMem);
        java.util.function.Function<net.minecraft.inventory.InventoryCrafting, IRecipe> find =
                m -> m.getStackInSlot(0).getItem() == Items.FLINT ? child : parent;
        assertFalse(solver.solve(parentMem, all, inv, find, s -> s.getItem() == Items.FLINT ? 1 : 0).canExecute);
        inv.setStackInSlot(1, water1500.copy());
        assertTrue(solver.solve(parentMem, all, inv, find, s -> s.getItem() == Items.FLINT ? 1 : 0).canExecute);
    }

    @Test
    void multiRoundTwoSlotFluidDemandTracksPerContainerBalanceExactly() {
        ItemStack water1k = cellWith(FluidRegistry.WATER, 1_000);
        IRecipe makeOne = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "c4_two_slot"),
                new ItemStack(Items.PAPER, 1), "FF", 'F', water1k);
        IRecipe makeFinal = shapeless(new ItemStack(Items.BOOK),
                Ingredient.fromItem(Items.PAPER), Ingredient.fromItem(Items.PAPER));
        MemorizedRecipe paperMem = stepOf(makeOne, new ItemStack(Items.PAPER, 1), water1k, water1k).recipe;
        MemorizedRecipe bookMem = stepOf(makeFinal, new ItemStack(Items.BOOK),
                new ItemStack(Items.PAPER), new ItemStack(Items.PAPER)).recipe;
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, cellWith(FluidRegistry.WATER, 3_000));
        inv.setStackInSlot(1, cellWith(FluidRegistry.WATER, 1_000));

        CraftingChainSolver solver = new CraftingChainSolver();
        java.util.function.Function<net.minecraft.inventory.InventoryCrafting, IRecipe> find =
                m -> m.getStackInSlot(0).getItem() == Items.PAPER ? makeFinal : makeOne;
        assertFalse(solver.solve(bookMem, Collections.singletonList(paperMem), inv, find, s -> 0).canExecute);
        inv.setStackInSlot(1, cellWith(FluidRegistry.WATER, 2_000));
        assertTrue(solver.solve(bookMem, Collections.singletonList(paperMem), inv, find, s -> 0).canExecute);
    }

    private static ItemStack cellWith(Fluid fluid, int amount) {
        ItemStack stack = new ItemStack(fluidCell);
        stack.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(fluid, amount), true);
        return stack;
    }
}
