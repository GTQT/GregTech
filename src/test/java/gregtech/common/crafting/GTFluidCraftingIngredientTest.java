package gregtech.common.crafting;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.templates.FluidHandlerItemStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GTFluidCraftingIngredientTest {

    private static ICapabilityProvider capProvider(IFluidHandlerItem handler) {
        return new ICapabilityProvider() {
            @Override public boolean hasCapability(@NotNull Capability<?> cap, @Nullable EnumFacing facing) { return cap == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY; }
            @SuppressWarnings("unchecked")
            @Override public <T> @Nullable T getCapability(@NotNull Capability<T> cap, @Nullable EnumFacing facing) { return cap == CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY ? (T) handler : null; }
        };
    }

    private static final class TankItem extends Item {
        @Override public boolean hasContainerItem(ItemStack stack) { return true; }
        @Override public ItemStack getContainerItem(ItemStack stack) { return new ItemStack(Items.GLASS_BOTTLE); }
        @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) { return capProvider(new FluidHandlerItemStack(s, 1000)); }
    }

    private static final class ContainerOnlyItem extends Item {
        @Override public boolean hasContainerItem(ItemStack stack) { return true; }
        @Override public ItemStack getContainerItem(ItemStack stack) { return new ItemStack(Items.GLASS_BOTTLE); }
    }

    private static final class MockFluidItem extends Item {
        private final IFluidHandlerItem handler;
        private MockFluidItem(IFluidHandlerItem handler) { this.handler = handler; }
        @Override public boolean hasContainerItem(ItemStack stack) { return true; }
        @Override public ItemStack getContainerItem(ItemStack stack) { return new ItemStack(Items.GLASS_BOTTLE); }
        @Override public @Nullable ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) { return capProvider(handler); }
    }

    private static IModuleManager prevModules;
    private static TankItem tankItem;
    private static ContainerOnlyItem containerOnly;
    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void init() {
        prevModules = RecipeUnitTestFixtures.initHeadless();
        tankItem = new TankItem();
        containerOnly = new ContainerOnlyItem();
        water = RecipeUnitTestFixtures.testFluid("s3_fci_water");
        oil = RecipeUnitTestFixtures.testFluid("s3_fci_oil");
    }

    @AfterAll
    static void restore() {
        RecipeUnitTestFixtures.restoreModuleManager(prevModules);
    }

    private static ItemStack filled(Fluid fluid, int amount) {
        ItemStack s = new ItemStack(tankItem);
        s.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .fill(new FluidStack(fluid, amount), true);
        return s;
    }

    @Test
    void ctorRejectsStackWithoutFluidCapabilityAndMarksNotSimple() {
        assertThrows(IllegalArgumentException.class,
                () -> new GTFluidCraftingIngredient(new ItemStack(Items.STICK)));
        GTFluidCraftingIngredient ing = new GTFluidCraftingIngredient(filled(water, 500));
        assertFalse(ing.isSimple());
    }

    @Test
    void emptyContainerIngredientReturnsFalseWithoutNpe() {
        GTFluidCraftingIngredient emptyIng = new GTFluidCraftingIngredient(new ItemStack(tankItem));
        assertFalse(emptyIng.apply(filled(water, 500)));
        assertEquals(Items.GLASS_BOTTLE, emptyIng.drainMatchedContainer(filled(water, 500)).getItem());
    }

    @Test
    void applyChecksNullEmptyNoCapInsufficientWrongFluidAndMultiStack() {
        GTFluidCraftingIngredient ing = new GTFluidCraftingIngredient(filled(water, 500));
        assertFalse(ing.apply(null));
        assertFalse(ing.apply(ItemStack.EMPTY));
        assertFalse(ing.apply(new ItemStack(Items.STICK)));
        assertFalse(ing.apply(filled(water, 250)));
        assertFalse(ing.apply(filled(oil, 500)));
        assertTrue(ing.apply(filled(water, 1000)));
        ItemStack multi = filled(water, 500);
        multi.setCount(3);
        assertTrue(ing.apply(multi));
    }

    @Test
    void drainMatchedContainerHandlesEmptyMismatchAndSuccessfulDrain() {
        GTFluidCraftingIngredient ing = new GTFluidCraftingIngredient(filled(water, 500));
        assertFalse(GTFluidCraftingIngredient.hasSupportedContainer(ItemStack.EMPTY));
        assertFalse(GTFluidCraftingIngredient.hasSupportedContainer(new ItemStack(Items.STICK)));
        assertTrue(GTFluidCraftingIngredient.hasSupportedContainer(new ItemStack(containerOnly)));
        assertTrue(ing.drainMatchedContainer(ItemStack.EMPTY).isEmpty());
        assertTrue(ing.drainMatchedContainer(new ItemStack(Items.STICK)).isEmpty());
        assertEquals(Items.GLASS_BOTTLE, ing.drainMatchedContainer(new ItemStack(containerOnly)).getItem());
        assertEquals(Items.GLASS_BOTTLE, ing.drainMatchedContainer(filled(oil, 500)).getItem());

        ItemStack stacked = filled(water, 500);
        stacked.setCount(3);
        ItemStack rem = ing.drainMatchedContainer(stacked);
        assertEquals(tankItem, rem.getItem());
        assertEquals(1, rem.getCount());
        assertEquals(3, stacked.getCount());
        FluidStack after = rem.getCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null)
                .drain(1000, false);
        assertTrue(after == null || after.amount == 0);
    }

    @Test
    void applyRejectsNonFluidContainerWrongFluidAndMismatchedNbt() {
        GTFluidCraftingIngredient ing = new GTFluidCraftingIngredient(filled(water, 500));
        assertFalse(ing.apply(new ItemStack(containerOnly)));

        IFluidHandlerItem wrongFluid = mock(IFluidHandlerItem.class);
        when(wrongFluid.drain(any(FluidStack.class), eq(false))).thenReturn(new FluidStack(oil, 500));
        assertFalse(ing.apply(new ItemStack(new MockFluidItem(wrongFluid))));

        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("k", "v");
        IFluidHandlerItem wrongTag = mock(IFluidHandlerItem.class);
        when(wrongTag.drain(any(FluidStack.class), eq(false))).thenReturn(new FluidStack(water, 500, tag));
        assertFalse(ing.apply(new ItemStack(new MockFluidItem(wrongTag))));
    }

    private static ItemStack mockContainer(FluidStack sim, FluidStack act, ItemStack container) {
        IFluidHandlerItem h = mock(IFluidHandlerItem.class);
        when(h.drain(any(FluidStack.class), eq(false))).thenReturn(sim);
        when(h.drain(any(FluidStack.class), eq(true))).thenReturn(act);
        when(h.getContainer()).thenReturn(container);
        return new ItemStack(new MockFluidItem(h));
    }

    @Test
    void drainMatchedContainerFallsBackOnPartialSimulatedOrActualDrain() {
        GTFluidCraftingIngredient ing = new GTFluidCraftingIngredient(filled(water, 500));
        FluidStack ok = new FluidStack(water, 500);
        assertEquals(Items.GLASS_BOTTLE, ing.drainMatchedContainer(mockContainer(null, null, ItemStack.EMPTY)).getItem());
        assertEquals(Items.GLASS_BOTTLE, ing.drainMatchedContainer(
                mockContainer(new FluidStack(water, 250), null, ItemStack.EMPTY)).getItem());
        assertEquals(Items.GLASS_BOTTLE, ing.drainMatchedContainer(mockContainer(ok, null, ItemStack.EMPTY)).getItem());
        assertEquals(Items.GLASS_BOTTLE, ing.drainMatchedContainer(
                mockContainer(ok, new FluidStack(water, 250), ItemStack.EMPTY)).getItem());
        assertEquals(Items.GLASS_BOTTLE, ing.drainMatchedContainer(
                mockContainer(ok, new FluidStack(oil, 500), ItemStack.EMPTY)).getItem());
    }

    @Test
    void drainMatchedContainerReturnsEmptyWhenResultContainerIsNullOrEmpty() {
        GTFluidCraftingIngredient ing = new GTFluidCraftingIngredient(filled(water, 500));
        FluidStack ok = new FluidStack(water, 500);
        assertTrue(ing.drainMatchedContainer(mockContainer(ok, ok, null)).isEmpty());
        assertTrue(ing.drainMatchedContainer(mockContainer(ok, ok, ItemStack.EMPTY)).isEmpty());
    }
}
