package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.common.crafting.GTFluidCraftingIngredient;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoWorkbenchStrayAndCacheTest {

    @BeforeAll
    static void bootstrap() {
        Bootstrap.register();
    }

    @Test
    void recipeCacheAndEqualityBranchesKillEmptyAndInvalidationMutants() {
        AutoWorkbenchLogic.RecipeLookupCache cache = new AutoWorkbenchLogic.RecipeLookupCache();
        IRecipe recipe = Mockito.mock(IRecipe.class);
        Mockito.when(recipe.getCraftingResult(Mockito.any())).thenReturn(new ItemStack(Items.IRON_NUGGET, 9));
        IRecipe recipe2 = Mockito.mock(IRecipe.class);
        Mockito.when(recipe2.getCraftingResult(Mockito.any())).thenReturn(new ItemStack(Items.DIAMOND, 2));

        ItemStack[] grid = { null, ItemStack.EMPTY, new ItemStack(Items.IRON_INGOT), null, null, null, null, null, null };
        assertSame(recipe, cache.findRecipe(grid, inv -> recipe));
        assertEquals(9, cache.findOutput(grid, inv -> null).getCount());

        ItemStack[] allEmpty = { ItemStack.EMPTY, null, null, null, null, null, null, null, null };
        assertTrue(cache.findOutput(allEmpty, inv -> recipe2).isEmpty());
        assertNull(cache.findRecipe(allEmpty, inv -> recipe2));

        grid[0] = new ItemStack(Items.STICK);
        assertEquals(2, cache.findOutput(grid, inv -> recipe2).getCount());
        grid[2] = new ItemStack(Items.GOLD_INGOT);
        assertTrue(cache.findOutput(grid, inv -> null).isEmpty());

        ItemStack tagged = new ItemStack(Items.STICK);
        tagged.setTagCompound(new NBTTagCompound());
        assertFalse(AutoWorkbenchLogic.areStacksEqual(null, tagged));
        assertFalse(AutoWorkbenchLogic.areStacksEqual(tagged, null));
        assertFalse(AutoWorkbenchLogic.areStacksEqual(ItemStack.EMPTY, tagged));
        assertFalse(AutoWorkbenchLogic.areStacksEqual(tagged, ItemStack.EMPTY));
        assertFalse(AutoWorkbenchLogic.areStacksEqual(new ItemStack(Items.COAL), tagged));
        assertFalse(AutoWorkbenchLogic.areStacksEqual(new ItemStack(Items.DYE, 1, 1), new ItemStack(Items.DYE, 1, 2)));
        assertTrue(AutoWorkbenchLogic.areStacksEqual(
                new ItemStack(Items.DYE, 1, OreDictionary.WILDCARD_VALUE), new ItemStack(Items.DYE, 1, 2)));
        assertTrue(AutoWorkbenchLogic.areStacksEqual(
                new ItemStack(Items.DYE, 1, 2), new ItemStack(Items.DYE, 1, OreDictionary.WILDCARD_VALUE)));
        assertFalse(AutoWorkbenchLogic.areStacksEqual(new ItemStack(Items.STICK), tagged));
    }

    @Test
    void modeZeroStrayValidationAndCraftGuardsCoverAllContainerAndZeroLimitSlotArms() {
        Item cell = createCell(1_000, true);
        Item noContainerCell = createCell(1_000, false);
        ItemStack filledWater = new ItemStack(cell);
        filledWater.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(FluidRegistry.WATER, 1_000), true);

        ItemStackHandler tmpl = new ItemStackHandler(9);
        tmpl.setStackInSlot(0, filledWater);
        assertTrue(AutoWorkbenchLogic.matchesPhantomTemplateOrEmptyContainer(null, tmpl));
        assertTrue(AutoWorkbenchLogic.matchesPhantomTemplateOrEmptyContainer(ItemStack.EMPTY, tmpl));
        assertTrue(AutoWorkbenchLogic.matchesPhantomTemplateOrEmptyContainer(filledWater, tmpl));
        assertTrue(AutoWorkbenchLogic.matchesPhantomTemplateOrEmptyContainer(new ItemStack(cell), tmpl));

        GTFluidCraftingIngredient nullFluidIng = Mockito.mock(GTFluidCraftingIngredient.class);
        GTFluidCraftingIngredient waterIng = Mockito.mock(GTFluidCraftingIngredient.class);
        Mockito.when(waterIng.getFluidStack()).thenReturn(new FluidStack(FluidRegistry.WATER, 1_000));
        Ingredient[] ings = { nullFluidIng, waterIng, Ingredient.fromItem(Items.COAL),
                null, null, null, null, null, null };

        ItemStackHandler emptyTmpl = new ItemStackHandler(9);
        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(filledWater, tmpl, ings));
        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(new ItemStack(Items.COAL), emptyTmpl, ings));
        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(new ItemStack(cell), emptyTmpl, ings));
        Item nonFluidContainer = new Item().setContainerItem(Items.BUCKET);
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(new ItemStack(nonFluidContainer), emptyTmpl, ings));
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(new ItemStack(noContainerCell), emptyTmpl, ings));
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(filledWater, emptyTmpl, ings));
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(new ItemStack(Items.STICK), emptyTmpl, ings));

        assertTrue(AutoWorkbenchLogic.getContainerForFilledItem(null).isEmpty());
        assertTrue(AutoWorkbenchLogic.getContainerForFilledItem(ItemStack.EMPTY).isEmpty());
        assertTrue(AutoWorkbenchLogic.getContainerForFilledItem(new ItemStack(Items.STICK)).isEmpty());
        assertTrue(AutoWorkbenchLogic.getContainerForFilledItem(new ItemStack(cell)).isEmpty());
        assertTrue(AutoWorkbenchLogic.getContainerForFilledItem(createZeroDrainStack()).isEmpty());

        ItemStackHandler customLimitBench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT) {
            @Override public int getSlotLimit(int slot) { return slot == 9 ? 0 : (slot <= 11 && slot >= 10 ? 1 : 64); }
        };
        customLimitBench.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT));
        ItemStack[] goldGrid = { new ItemStack(Items.GOLD_INGOT), null, null, null, null, null, null, null, null };
        IRecipe twoReturn = Mockito.mock(IRecipe.class);
        Mockito.when(twoReturn.matches(Mockito.any(), Mockito.any())).thenReturn(true);
        Mockito.when(twoReturn.getCraftingResult(Mockito.any())).thenReturn(new ItemStack(Items.STICK));
        Mockito.when(twoReturn.getRemainingItems(Mockito.any()))
                .thenReturn(NonNullList.from(ItemStack.EMPTY, new ItemStack(Items.BUCKET, 2)));
        assertEquals(Items.STICK, AutoWorkbenchLogic.tryExecuteCraft(
                customLimitBench, 1, goldGrid, null, twoReturn, null, ItemStack.EMPTY, UnaryOperator.identity()).getItem());
        assertTrue(customLimitBench.getStackInSlot(9).isEmpty());
        assertEquals(1, customLimitBench.getStackInSlot(10).getCount());
        assertEquals(1, customLimitBench.getStackInSlot(11).getCount());
    }

    private static ItemStack createZeroDrainStack() {
        IFluidHandlerItem h = Mockito.mock(IFluidHandlerItem.class);
        Mockito.when(h.drain(Mockito.anyInt(), Mockito.eq(true))).thenReturn(new FluidStack(FluidRegistry.WATER, 0));
        return new ItemStack(new Item() {
            @SuppressWarnings("unchecked")
            @Nullable @Override public ICapabilityProvider initCapabilities(ItemStack s, @Nullable NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return true; }
                    @Nullable @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) {
                        return (T) h;
                    }
                };
            }
        });
    }

    private static Item createCell(int capacity, boolean hasContainer) {
        return new Item() {
            @Override public boolean hasContainerItem(ItemStack stack) { return hasContainer; }
            @SuppressWarnings("unchecked")
            @Nullable @Override public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(@NotNull Capability<?> cap, @Nullable EnumFacing f) {
                        return cap == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                    }
                    @Nullable @Override public <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing f) {
                        return cap == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ?
                                (T) new GTFluidHandlerItemStack(stack, capacity) : null;
                    }
                };
            }
        };
    }
}
