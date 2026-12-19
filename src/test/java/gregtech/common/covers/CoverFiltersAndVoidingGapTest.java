package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.covers.filter.SimpleItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverFiltersAndVoidingGapTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
        water = RecipeUnitTestFixtures.testFluid("gt_unit_s1_fvgap_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_s1_fvgap_lava");
    }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverDefinition def(String name) {
        return new CoverDefinition(new ResourceLocation("gregtech", name), (d, v, s) -> null, new ItemStack(Items.PAPER));
    }

    @Test
    void itemFilterHandlesLegacyBlacklistFilterBothAndGetFilter() {
        CoverItemFilter cover = new CoverItemFilter(def("test_ifg"), mock(CoverableView.class),
                EnumFacing.NORTH, "t", null);
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setBoolean("IsBlacklist", true);
        cover.readFromNBT(legacy);
        assertEquals(ItemFilterMode.FILTER_INSERT, cover.getFilterMode());

        SimpleItemFilter filter = new SimpleItemFilter(new ItemStack(Items.PAPER));
        cover.getFilterContainer().setFilter(filter);
        filter.getFilterReader().setStackInSlot(0, new ItemStack(Items.STICK));
        assertEquals(filter, cover.getFilter());
        cover.setFilterMode(ItemFilterMode.FILTER_BOTH);
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        inv.setStackInSlot(1, new ItemStack(Items.COAL, 2));
        IItemHandler wrap = cover.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, inv);
        assertTrue(wrap.isItemValid(0, new ItemStack(Items.STICK)));
        assertFalse(wrap.isItemValid(0, new ItemStack(Items.COAL)));
        assertTrue(wrap.extractItem(1, 1, false).isEmpty());
        assertEquals(1, wrap.extractItem(0, 1, false).getCount());
    }

    @Test
    void fluidFilterHandlesLegacyBlacklistFilterBothAndZeroDrain() {
        CoverFluidFilter cover = new CoverFluidFilter(def("test_ffg"), mock(CoverableView.class),
                EnumFacing.NORTH, "t", null);
        NBTTagCompound legacy = new NBTTagCompound();
        legacy.setBoolean("IsBlacklist", true);
        cover.readFromNBT(legacy);
        assertEquals(FluidFilterMode.FILTER_FILL, cover.getFilterMode());

        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        cover.getFilterContainer().setFilter(filter);
        filter.getFilterReader().getFluidTank(0).setFluid(new FluidStack(water, 1000));
        assertEquals(filter, cover.getFilter());
        cover.setFilterMode(FluidFilterMode.FILTER_BOTH);
        FluidTank zeroDrain = new FluidTank(new FluidStack(water, 500), 2000) {
            @Override public FluidStack drain(int maxDrain, boolean doDrain) {
                return doDrain ? super.drain(maxDrain, true) : new FluidStack(water, 0);
            }
        };
        IFluidHandler wrap = cover.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, zeroDrain);
        assertNull(wrap.drain(100, true));
        assertEquals(0, wrap.fill(new FluidStack(lava, 100), true));
        assertEquals(100, wrap.fill(new FluidStack(water, 100), true));
    }

    @Test
    void voidingCoversHandleNullCapabilityEmptySlotsAndVoidAnyMode() {
        CoverableView view = mock(CoverableView.class);
        when(view.getOffsetTimer()).thenReturn(21L);
        CoverItemVoiding iv = new CoverItemVoiding(def("test_ivg"), view, EnumFacing.NORTH);
        iv.setWorkingEnabled(true);
        iv.update();
        iv.doTransferItems();
        ItemStackHandler inv = new ItemStackHandler(2);
        inv.setStackInSlot(1, new ItemStack(Items.STICK, 4));
        iv.voidAny(inv);
        assertTrue(inv.getStackInSlot(1).isEmpty());

        CoverItemVoidingAdvanced iva = new CoverItemVoidingAdvanced(def("test_ivag"), view, EnumFacing.NORTH);
        iva.doTransferItems();
        when(view.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.NORTH)).thenReturn(inv);
        inv.setStackInSlot(0, new ItemStack(Items.COAL, 5));
        iva.doTransferItems();
        assertTrue(inv.getStackInSlot(0).isEmpty());

        CoverFluidVoiding fv = new CoverFluidVoiding(def("test_fvg"), view, EnumFacing.NORTH);
        fv.setWorkingEnabled(true);
        fv.update();
        fv.doTransferFluids();
        SimpleFluidFilter ff = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        fv.getFluidFilterContainer().setFilter(ff);
        ff.getFilterReader().getFluidTank(0).setFluid(new FluidStack(water, 100));
        assertEquals(0, fv.nullFluidTank.fill(new FluidStack(lava, 100), true));
    }

    @Test
    void advancedFluidVoidingHandlesBlacklistVoidAnyAndNullHandler() {
        CoverableView view = mock(CoverableView.class);
        CoverFluidVoidingAdvanced fva = new CoverFluidVoidingAdvanced(def("test_fvag"), view, EnumFacing.NORTH);
        fva.doTransferFluids();
        FluidTank waterTank = new FluidTank(new FluidStack(water, 1200), 4000);
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH))
                .thenReturn(waterTank);
        fva.doTransferFluids();
        assertEquals(0, waterTank.getFluidAmount());

        fva.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        fva.getFluidFilterContainer().setFilter(filter);
        filter.setBlacklistFilter(true);
        filter.getFilterReader().getFluidTank(0).setFluid(new FluidStack(lava, 100));
        waterTank.setFluid(new FluidStack(water, 1000));
        fva.getFluidFilterContainer().setTransferSize(350);
        fva.voidOverflow(waterTank, fva.getFluidFilterContainer()::test, 350);
        assertEquals(350, waterTank.getFluidAmount());
        fva.voidOverflow(waterTank, null, 350);
    }
}
