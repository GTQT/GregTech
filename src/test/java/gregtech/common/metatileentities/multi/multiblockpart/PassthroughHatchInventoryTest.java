package gregtech.common.metatileentities.multi.multiblockpart;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

@ExtendWith(HeadlessMteTestExtension.class)
class PassthroughHatchInventoryTest {

    private static Capability<IItemHandler> previousItemCap;
    private static Capability<IFluidHandler> previousFluidCap;
    private static Capability<IControllable> previousControllableCap;
    private static Fluid testFluid;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCapabilities() {
        previousItemCap = CapabilityItemHandler.ITEM_HANDLER_CAPABILITY;
        previousFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        previousControllableCap = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;

        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
        testFluid = FluidRegistry.WATER;
        assertNotNull(testFluid);
    }

    @AfterAll
    static void tearDownCapabilities() {
        CapabilityItemHandler.ITEM_HANDLER_CAPABILITY = previousItemCap;
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = previousFluidCap;
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = previousControllableCap;
    }

    @ParameterizedTest
    @ValueSource(ints = { 1, 3 })
    void fluidHatchExposesNoItemInventoryOnAnySide(int tier) {
        MetaTileEntityPassthroughHatchFluid hatch = newFluidHatch(tier);
        hatch.setFrontFacing(EnumFacing.NORTH);

        assertEquals(0, hatch.getItemInventory().getSlots());
        for (EnumFacing side : EnumFacing.VALUES) {
            assertNull(hatch.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side));
        }
        assertNull(hatch.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
    }

    @Test
    void fluidHatchEnforcesFrontFillBackDrainAndNullSides() {
        MetaTileEntityPassthroughHatchFluid hatch = newFluidHatch(3);
        hatch.setFrontFacing(EnumFacing.NORTH);

        IFluidHandler front = hatch.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH);
        IFluidHandler back = hatch.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.SOUTH);
        assertNotNull(front);
        assertNotNull(back);

        assertEquals(2500, front.fill(new FluidStack(testFluid, 2500), true));
        assertNull(front.drain(1000, true));
        assertEquals(0, back.fill(new FluidStack(testFluid, 1000), true));

        FluidStack drained = back.drain(1000, true);
        assertNotNull(drained);
        assertSame(testFluid, drained.getFluid());
        assertEquals(1000, drained.amount);

        for (EnumFacing side : new EnumFacing[] { EnumFacing.UP, EnumFacing.DOWN, EnumFacing.EAST, EnumFacing.WEST }) {
            assertNull(hatch.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side));
        }
        assertNull(hatch.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null));
    }

    @Test
    void fluidHatchNbtRoundTripPreservesFluidAndWorkingState() {
        MetaTileEntityPassthroughHatchFluid original = newFluidHatch(3);
        original.setFrontFacing(EnumFacing.NORTH);
        IFluidHandler front = original.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH);
        assertNotNull(front);
        assertEquals(3500, front.fill(new FluidStack(testFluid, 3500), true));
        original.setWorkingEnabled(false);

        NBTTagCompound saved = original.writeToNBT(new NBTTagCompound());
        MetaTileEntityPassthroughHatchFluid reloaded = newFluidHatch(3);
        reloaded.readFromNBT(saved);

        assertFalse(reloaded.isWorkingEnabled());
        IFluidHandler back = reloaded.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.SOUTH);
        assertNotNull(back);
        FluidStack drained = back.drain(Integer.MAX_VALUE, true);
        assertNotNull(drained);
        assertSame(testFluid, drained.getFluid());
        assertEquals(3500, drained.amount);
    }

    @Test
    void itemHatchAcceptsFrontRejectsSideDrainsBackAndReloadsNbt() {
        MetaTileEntityPassthroughHatchItem original = newItemHatch(3);
        original.setFrontFacing(EnumFacing.NORTH);

        IItemHandler front = original.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.NORTH);
        IItemHandler back = original.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.SOUTH);
        assertNotNull(front);
        assertNotNull(back);
        assertTrue(front.insertItem(0, new ItemStack(Items.IRON_INGOT, 4), false).isEmpty());
        assertNull(original.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.EAST));
        assertNull(original.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));

        ItemStack partial = back.extractItem(0, 1, false);
        assertEquals(Items.IRON_INGOT, partial.getItem());
        assertEquals(1, partial.getCount());

        NBTTagCompound saved = original.writeToNBT(new NBTTagCompound());
        MetaTileEntityPassthroughHatchItem reloaded = newItemHatch(3);
        reloaded.readFromNBT(saved);

        IItemHandler reloadedBack = reloaded.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY,
                EnumFacing.SOUTH);
        assertNotNull(reloadedBack);
        ItemStack remaining = reloadedBack.extractItem(0, 64, false);
        assertEquals(Items.IRON_INGOT, remaining.getItem());
        assertEquals(3, remaining.getCount());
    }

    private static MetaTileEntityPassthroughHatchFluid newFluidHatch(int tier) {
        return new MetaTileEntityPassthroughHatchFluid(
                new ResourceLocation("gregtech", "test_fluid_passthrough_t" + tier), tier);
    }

    private static MetaTileEntityPassthroughHatchItem newItemHatch(int tier) {
        return new MetaTileEntityPassthroughHatchItem(
                new ResourceLocation("gregtech", "test_item_passthrough_t" + tier), tier);
    }
}
