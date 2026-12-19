package gregtech.api.capability.impl;

import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fluids.capability.templates.EmptyFluidHandler;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidHandlerItemStackTest {

    private static Fluid water;
    private static Fluid oil;

    @BeforeAll
    static void init() {
        Bootstrap.register();
        water = RecipeUnitTestFixtures.testFluid("item_stack_fluid_water");
        oil = RecipeUnitTestFixtures.testFluid("item_stack_fluid_oil");
    }

    @Test
    void gtFluidHandlerItemStackFiltersAndClearsEmptyTag() {
        ItemStack stack = new ItemStack(new Item());
        GTFluidHandlerItemStack handler = new GTFluidHandlerItemStack(stack, 1000)
                .setFilter(f -> f != null && f.getFluid() == water);

        assertEquals(0, handler.fill(new FluidStack(oil, 500), true));
        assertEquals(500, handler.fill(new FluidStack(water, 500), true));
        IFluidTankProperties prop = handler.getTankProperties()[0];
        assertSame(handler.getTankProperties(), handler.getTankProperties());
        assertEquals(500, prop.getContents().amount);
        assertEquals(1000, prop.getCapacity());
        assertTrue(prop.canFillFluidType(new FluidStack(water, 1)));
        assertFalse(prop.canFillFluidType(new FluidStack(oil, 1)));
        assertTrue(prop.canDrainFluidType(new FluidStack(water, 1)));
        assertNotNull(handler.getFilter());

        assertEquals(500, handler.drain(500, true).amount);
        assertNull(stack.getTagCompound());
        handler.setCanFill(false).setCanDrain(false);
        assertFalse(handler.canFill());
        assertFalse(handler.canDrain());
    }

    @Test
    void gtSimpleFluidHandlerItemStackIsAllOrNothingAndClearsEmptyTag() {
        ItemStack stack = new ItemStack(new Item());
        GTSimpleFluidHandlerItemStack handler = new GTSimpleFluidHandlerItemStack(stack, 1000)
                .setFilter(f -> f != null && f.getFluid() == water);

        assertEquals(0, handler.fill(new FluidStack(water, 500), true));
        assertEquals(0, handler.fill(new FluidStack(oil, 1000), true));
        assertEquals(1000, handler.fill(new FluidStack(water, 1000), true));
        IFluidTankProperties prop = handler.getTankProperties()[0];
        assertEquals(1000, prop.getContents().amount);
        assertEquals(1000, prop.getCapacity());
        assertTrue(prop.canFillFluidType(new FluidStack(water, 1)));
        assertFalse(prop.canFillFluidType(new FluidStack(oil, 1)));
        assertTrue(prop.canDrainFluidType(new FluidStack(water, 1)));
        assertNull(handler.drain(500, true));
        assertEquals(1000, handler.drain(1000, true).amount);
        assertNull(stack.getTagCompound());
        assertNotNull(handler.getFilter());
        assertFalse(handler.setCanFill(false).canFill());
        assertFalse(handler.setCanDrain(false).canDrain());
    }

    @Test
    void voidDelegateProxyAndFilteredFluidHandlersPreserveContracts() {
        ItemStack stack = new ItemStack(new Item());
        VoidFluidHandlerItemStack voider = new VoidFluidHandlerItemStack(stack, 500);
        assertNull(voider.getFluid());
        assertSame(EmptyFluidHandler.EMPTY_TANK_PROPERTIES_ARRAY, voider.getTankProperties());
        assertEquals(500, voider.fill(new FluidStack(water, 900), true));
        assertEquals(0, voider.fill(null, true));
        assertEquals(0, voider.fill(new FluidStack(water, 0), true));
        assertNull(voider.drain(100, true));
        assertNull(voider.drain(new FluidStack(water, 100), true));
        assertTrue(voider.canFillFluidType(new FluidStack(water, 1)));
        assertFalse(voider.canDrainFluidType(new FluidStack(water, 1)));

        FilteredFluidHandler filtered = new FilteredFluidHandler(new FluidStack(water, 100), 1000)
                .setFilter(f -> f != null && f.getFluid() == water);
        assertFalse(filtered.canFillFluidType(new FluidStack(oil, 1)));
        assertTrue(filtered.canFillFluidType(new FluidStack(water, 1)));
        FluidHandlerDelegate delegate = new FluidHandlerDelegate(filtered);
        assertEquals(200, delegate.fill(new FluidStack(water, 200), true));
        assertEquals(100, delegate.drain(new FluidStack(water, 100), true).amount);
        assertEquals(50, delegate.drain(50, true).amount);
        assertEquals(1, delegate.getTankProperties().length);

        FluidTank in = new FluidTank(1000);
        FluidTank out = new FluidTank(new FluidStack(oil, 200), 1000);
        FluidHandlerProxy proxy = new FluidHandlerProxy(in, out);
        assertEquals(300, proxy.fill(new FluidStack(water, 300), true));
        assertEquals(100, proxy.drain(100, true).amount);
    }

    @Test
    void fluidItemHandlersExposeFlagsAfterDisableAndPreserveNonEmptyNbt() {
        ItemStack stackA = new ItemStack(new Item());
        GTFluidHandlerItemStack normal = new GTFluidHandlerItemStack(stackA, 1000);
        assertEquals(500, normal.fill(new FluidStack(water, 500), true));
        stackA.getTagCompound().setString("keep", "yes");
        assertEquals(500, normal.drain(500, true).amount);
        assertTrue(stackA.getTagCompound().hasKey("keep"));
        IFluidTankProperties normalProp = normal.getTankProperties()[0];
        assertTrue(normalProp.canFill() && normalProp.canDrain());
        assertTrue(normalProp.canFillFluidType(new FluidStack(oil, 1)));
        normal.setCanFill(false).setCanDrain(false);
        assertFalse(normalProp.canFill() || normalProp.canDrain() || normalProp.canFillFluidType(new FluidStack(oil, 1)));

        ItemStack stackB = new ItemStack(new Item());
        GTSimpleFluidHandlerItemStack simple = new GTSimpleFluidHandlerItemStack(stackB, 1000);
        assertSame(simple.getTankProperties(), simple.getTankProperties());
        assertEquals(1000, simple.fill(new FluidStack(water, 1000), true));
        stackB.getTagCompound().setString("keep", "yes");
        assertEquals(1000, simple.drain(1000, true).amount);
        assertTrue(stackB.getTagCompound().hasKey("keep"));
        IFluidTankProperties simpleProp = simple.getTankProperties()[0];
        assertTrue(simpleProp.canFill() && simpleProp.canDrain());
        assertTrue(simpleProp.canFillFluidType(new FluidStack(oil, 1)));
        simple.setCanFill(false).setCanDrain(false);
        assertFalse(simpleProp.canFill() || simpleProp.canDrain() || simpleProp.canFillFluidType(new FluidStack(oil, 1)));
    }

    @Test
    void voidAndFilteredFluidConstructorsHandleNullAndDisabledFill() {
        VoidFluidHandlerItemStack defaultVoid = new VoidFluidHandlerItemStack(new ItemStack(new Item()));
        defaultVoid.setFluid(new FluidStack(water, 250));
        assertNull(defaultVoid.getFluid());
        assertEquals(Integer.MAX_VALUE, defaultVoid.fill(new FluidStack(water, Integer.MAX_VALUE), true));

        FilteredFluidHandler byFluid = new FilteredFluidHandler(water, 200, 1000);
        assertEquals(200, byFluid.getFluidAmount());
        assertTrue(byFluid.canFillFluidType(new FluidStack(oil, 1)));
        byFluid.setCanFill(false);
        assertFalse(byFluid.canFillFluidType(new FluidStack(water, 1)));
    }
}
