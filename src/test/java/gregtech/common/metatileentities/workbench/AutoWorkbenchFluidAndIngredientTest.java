package gregtech.common.metatileentities.workbench;

import gregtech.api.capability.impl.GTFluidHandlerItemStack;
import gregtech.api.capability.impl.GTSimpleFluidHandlerItemStack;
import gregtech.api.util.GTUtility;
import gregtech.common.crafting.GTFluidCraftingIngredient;
import gregtech.common.crafting.GTShapedOreRecipe;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.ItemStackHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoWorkbenchFluidAndIngredientTest {

    private static Fluid water, lava;

    @BeforeAll
    static void bootstrap() { Bootstrap.register(); water = FluidRegistry.WATER; lava = FluidRegistry.LAVA; }

    @Test
    void modeZeroFillsLarge64kCellWithOnlyRequired1000mBAndCraftsViaIngredientApply() {
        Item largeCellItem = createFluidCellItem(64_000, false, 64);
        Item bucketLikeItem = createFluidCellItem(1_000, true, 1);
        ItemStack filled1000Template = fillCell(new ItemStack(bucketLikeItem), water, 1_000);

        IRecipe recipe = new GTShapedOreRecipe(false, new ResourceLocation("gregtech", "test_wet_dust"),
                new ItemStack(Items.CLAY_BALL, 2), "FI", 'F', filled1000Template, 'I', Items.IRON_INGOT);

        ItemStackHandler template = new ItemStackHandler(9);
        template.setStackInSlot(0, filled1000Template);
        template.setStackInSlot(1, new ItemStack(Items.IRON_INGOT));

        IRecipe found = AutoWorkbenchLogic.findMatchingModeZeroRecipe(template,
                inv -> recipe.matches(inv, null) ? recipe : null);
        assertNotNull(found);
        Ingredient[] slotIngs = AutoWorkbenchLogic.mapModeZeroIngredients(found, template);
        assertTrue(slotIngs[0] instanceof GTFluidCraftingIngredient);

        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        bench.setStackInSlot(0, new ItemStack(largeCellItem, 1));
        bench.setStackInSlot(1, new ItemStack(Items.IRON_INGOT, 2));
        FluidTank tank = new FluidTank(16_000);
        tank.fill(new FluidStack(water, 16_000), true);

        assertTrue(AutoWorkbenchLogic.isValidForModeZeroGrid(bench.getStackInSlot(0), template, slotIngs));
        assertFalse(AutoWorkbenchLogic.isValidForModeZeroGrid(new ItemStack(Items.QUARTZ), template, slotIngs));

        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, found, template);
        assertEquals(15_000, tank.getFluidAmount());
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, found, template);
        assertEquals(15_000, tank.getFluidAmount());

        ItemStack[] grid = { ItemStack.EMPTY, template.getStackInSlot(1),
                null, null, null, null, null, null, null };
        ItemStack crafted = AutoWorkbenchLogic.tryExecuteCraft(
                bench, 0, grid, slotIngs, found, null, ItemStack.EMPTY, UnaryOperator.identity());
        assertEquals(2, crafted.getCount());
        assertTrue(bench.getStackInSlot(0).isEmpty());
        assertEquals(largeCellItem, bench.getStackInSlot(9).getItem());

        bench.setStackInSlot(18, ItemStack.EMPTY);
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, found, template);
        assertEquals(14_000, tank.getFluidAmount());
        assertEquals(largeCellItem, bench.getStackInSlot(0).getItem());
    }

    @Test
    void fluidFillingCoversSimpleContainerFallbackStackingWrongFluidAndFullGrid() {
        Item simple2kItem = createFluidCellItem(2_000, true, 2);
        Item largeCellItem = createFluidCellItem(64_000, false, 16);
        ItemStackHandler template = new ItemStackHandler(9);
        template.setStackInSlot(0, fillCell(new ItemStack(largeCellItem), water, 1_000));
        template.setStackInSlot(1, new ItemStack(largeCellItem));
        template.setStackInSlot(2, new ItemStack(Items.STICK));
        template.setStackInSlot(3, fillCell(new ItemStack(largeCellItem), lava, 1_000));

        IRecipe nullFluidIngRecipe = Mockito.mock(IRecipe.class);
        GTFluidCraftingIngredient nullFluidIng = Mockito.mock(GTFluidCraftingIngredient.class);
        GTFluidCraftingIngredient lavaFluidIng = Mockito.mock(GTFluidCraftingIngredient.class);
        Mockito.when(lavaFluidIng.getFluidStack()).thenReturn(new FluidStack(lava, 1_000));
        Mockito.when(nullFluidIngRecipe.getIngredients())
                .thenReturn(NonNullList.from(Ingredient.EMPTY, nullFluidIng, lavaFluidIng));
        IRecipe emptyIngsRecipe = Mockito.mock(IRecipe.class);
        Mockito.when(emptyIngsRecipe.getIngredients()).thenReturn(NonNullList.create());
        assertEquals(1_000, AutoWorkbenchLogic.resolveRequiredFluidAmount(
                emptyIngsRecipe, template, new FluidStack(water, 1_000)));

        ItemStackHandler bench = new ItemStackHandler(AutoWorkbenchLogic.BENCH_SLOT_COUNT);
        FluidTank tank = new FluidTank(16_000);
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, nullFluidIngRecipe, template);
        tank.setFluid(new FluidStack(water, 0));
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, nullFluidIngRecipe, template);
        tank.setFluid(new FluidStack(water, 1_000));
        bench.setStackInSlot(0, new ItemStack(simple2kItem, 1));
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, nullFluidIngRecipe, template);
        assertEquals(1_000, tank.getFluidAmount());
        tank.drain(500, true);
        bench.setStackInSlot(0, new ItemStack(largeCellItem, 1));
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, nullFluidIngRecipe, template);
        assertEquals(500, tank.getFluidAmount());

        tank.fill(new FluidStack(water, 5_500), true);
        bench.setStackInSlot(0, fillCell(new ItemStack(largeCellItem), lava, 1_000));
        bench.setStackInSlot(1, new ItemStack(createVoidFluidItem()));
        bench.setStackInSlot(2, new ItemStack(simple2kItem, 2));
        bench.setStackInSlot(5, new ItemStack(simple2kItem, 1));
        bench.setStackInSlot(6, new ItemStack(simple2kItem, 1));
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 0, nullFluidIngRecipe, template);
        assertEquals(0, tank.getFluidAmount());
        assertEquals(2, bench.getStackInSlot(3).getCount());
        assertEquals(1, bench.getStackInSlot(4).getCount());
        assertEquals(1, bench.getStackInSlot(2).getCount());

        tank.fill(new FluidStack(water, 2_000), true);
        for (int s = 0; s < 9; s++) bench.setStackInSlot(s, new ItemStack(Items.FLINT, 64));
        bench.setStackInSlot(9, new ItemStack(simple2kItem, 1));
        AutoWorkbenchLogic.fillFluidContainers(bench, tank, 1, null, template);
        assertEquals(2_000, tank.getFluidAmount());
    }

    private static ItemStack fillCell(ItemStack empty, Fluid fluid, int amount) {
        ItemStack copy = GTUtility.copy(1, empty);
        IFluidHandlerItem h = copy.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
        h.fill(new FluidStack(fluid, amount), true);
        return h.getContainer();
    }

    private static Item createVoidFluidItem() {
        IFluidHandlerItem h = Mockito.mock(IFluidHandlerItem.class);
        Mockito.when(h.fill(Mockito.any(), Mockito.eq(true))).thenReturn(1_000);
        Mockito.when(h.getContainer()).thenReturn(ItemStack.EMPTY);
        return new Item() {
            @SuppressWarnings("unchecked")
            @Nullable @Override public ICapabilityProvider initCapabilities(ItemStack s, @Nullable NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(@NotNull Capability<?> c, @Nullable EnumFacing f) { return true; }
                    @Nullable @Override public <T> T getCapability(@NotNull Capability<T> c, @Nullable EnumFacing f) { return (T) h; }
                };
            }
        };
    }

    private static Item createFluidCellItem(int capacity, boolean simple, int maxStack) {
        return new Item() {
            { setMaxStackSize(maxStack); }
            @Override public boolean hasContainerItem(ItemStack stack) { return true; }
            @NotNull @Override public ItemStack getContainerItem(@NotNull ItemStack stack) {
                ItemStack copy = GTUtility.copy(1, stack);
                IFluidHandlerItem h = FluidUtil.getFluidHandler(copy);
                if (h != null) h.drain(1_000, true);
                return h != null ? h.getContainer().copy() : ItemStack.EMPTY;
            }
            @Nullable @Override public ICapabilityProvider initCapabilities(ItemStack stack, @Nullable NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(@NotNull Capability<?> cap, @Nullable EnumFacing f) {
                        return cap == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
                    }
                    // Headless tests never run @CapabilityInject, so the capability key may be null: avoid cast().
                    @SuppressWarnings("unchecked")
                    @Nullable @Override public <T> T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing f) {
                        if (cap != CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY) return null;
                        return (T) (simple ? new GTSimpleFluidHandlerItemStack(stack, capacity) :
                                new GTFluidHandlerItemStack(stack, capacity));
                    }
                };
            }
        };
    }
}
