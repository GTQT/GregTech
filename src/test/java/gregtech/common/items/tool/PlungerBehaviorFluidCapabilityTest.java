package gregtech.common.items.tool;

import gregtech.api.modules.IModuleManager;
import gregtech.testutil.PlungerTestFixtures;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlungerBehaviorFluidCapabilityTest {

    private static IModuleManager previousModuleManager;
    private static Capability<IFluidHandlerItem> previousItemFluidCap;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        previousItemFluidCap = CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void tearDown() {
        CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY = previousItemFluidCap;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void simulatedFillDoesNotDamagePlunger() {
        ItemStack plunger = PlungerTestFixtures.plungerStack(64, 0, false);
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(plunger);
        assertNotNull(handler);

        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), false));
        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), false));
        assertEquals(0, handler.getContainer().getItemDamage());
        assertFalse(handler.getContainer().isEmpty());
    }

    @Test
    void realFillDamagesPlungerExactlyOnceAfterSimulation() {
        ItemStack plunger = PlungerTestFixtures.plungerStack(64, 0, false);
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(plunger);
        assertNotNull(handler);

        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), false));
        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertEquals(1, handler.getContainer().getItemDamage());
        assertNull(handler.drain(1000, false));
    }

    @Test
    void unbreakablePlungerAcceptsFluidWithoutDamageOrNbtChange() {
        ItemStack plunger = PlungerTestFixtures.plungerStack(64, 0, true);
        ItemStack before = plunger.copy();
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(plunger);
        assertNotNull(handler);

        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), false));
        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertEquals(0, handler.getContainer().getItemDamage());
        assertTrue(ItemStack.areItemStacksEqual(before, handler.getContainer()));
    }

    @Test
    void finalUsePlungerBreaksOnlyOnRealFill() {
        ItemStack plunger = PlungerTestFixtures.plungerStack(64, 64, false);
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(plunger);
        assertNotNull(handler);

        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), false));
        assertFalse(handler.getContainer().isEmpty());
        assertEquals(64, handler.getContainer().getItemDamage());

        assertEquals(1000, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertTrue(handler.getContainer().isEmpty());
    }
}
