package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.CoverConveyor.TypeItemInfo;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.covers.filter.SmartItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverLogisticsAndSyncR3GapTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Fluid water;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        prevItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
        water = RecipeUnitTestFixtures.testFluid("gt_unit_s1_r3_water");
    }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(prevItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverDefinition def(String name) {
        return new CoverDefinition(new ResourceLocation("gregtech", name), (d, v, s) -> null, ItemStack.EMPTY);
    }

    @Test
    void conveyorExactReturnLogsUnreturnableAndNullModeReturnsZero() {
        ItemStackHandler noReturn = new ItemStackHandler(2) {
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean sim) {
                return (slot == 1 && !sim) ? ItemStack.EMPTY : super.extractItem(slot, amount, sim);
            }
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack s, boolean sim) {
                return s;
            }
        };
        noReturn.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        noReturn.setStackInSlot(1, new ItemStack(Items.STICK, 2));
        TypeItemInfo info = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0, 1, 0 }), 4);
        assertTrue(CoverConveyor.moveInventoryItemsExactDetailed(noReturn, new ItemStackHandler(1), info).aborted);

        CoverConveyor conv = new CoverConveyor(def("test_cnm"), mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        conv.conveyorMode = null;
        ItemStackHandler src = new ItemStackHandler(1);
        assertEquals(0, conv.doTransferItemsAny(src, src, 4));
        assertEquals(0, conv.doTransferItemsByGroup(src, src, java.util.Collections.emptyMap(), 4));
        assertTrue(conv.doCountDestinationInventoryItemsByMatchIndex(src, src).isEmpty());
        assertTrue(conv.doCountSourceInventoryItemsByType(src, src).isEmpty());
        assertFalse(conv.doTransferItemsExactDetailed(src, src, info).completed);
    }

    @Test
    void conveyorMoveExactAndUnreturnablePartialRemainderHandleEdgeCases() {
        CoverConveyor conv = new CoverConveyor(def("test_cme"), mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        TypeItemInfo info = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0 }), 4);
        assertTrue(conv.doTransferItemsExact(new ItemStackHandler(1), src, info));

        src.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        ItemStackHandler rejectInsert = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack s, boolean sim) {
                return s;
            }
        };
        ItemStackHandler partialTarget = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack s, boolean sim) {
                return sim ? ItemStack.EMPTY : new ItemStack(Items.STICK, 3);
            }
        };
        rejectInsert.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        assertTrue(CoverConveyor.moveInventoryItemsExactDetailed(rejectInsert, partialTarget, info).aborted);
    }

    @Test
    void roboticArmCoversUpdateSmartShortfallAndKeepExistingDest() {
        CoverableView view = mock(CoverableView.class);
        when(view.getOffsetTimer()).thenReturn(1L);
        CoverRoboticArm arm = new CoverRoboticArm(def("test_arm_r3"), view, EnumFacing.NORTH, 1, 64);
        arm.update();
        arm.setTransferMode(TransferMode.TRANSFER_EXACT);
        SmartItemFilter smart = new SmartItemFilter(new ItemStack(Items.PAPER));
        arm.getItemFilterContainer().setFilter(smart);
        arm.getItemFilterContainer().setTransferSize(4);
        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 2));
        ItemStackHandler dst = new ItemStackHandler(1);
        assertEquals(0, arm.doTransferExact(dst, src, 8));

        arm.setTransferMode(TransferMode.KEEP_EXACT);
        dst.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        src.setStackInSlot(0, new ItemStack(Items.STICK, 10));
        assertEquals(0, arm.doKeepExact(dst, src, 8, true));
    }

    @Test
    void regulatorHandlesThrowingContentsZeroFillAndFilterLimit() {
        CoverFluidRegulator reg = new CoverFluidRegulator(def("test_reg_r3"), mock(CoverableView.class),
                EnumFacing.NORTH, 1, 4000);
        IFluidHandler throwingContents = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[] { new FluidTankProperties(new FluidStack(water, 500), 1000) {
                    @Override public FluidStack getContents() { throw new IllegalStateException("boom"); }
                } };
            }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) { return null; }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        assertEquals(0, reg.doTransferExact(500, throwingContents, new FluidTank(1000), f -> true, 500));
        assertTrue(CoverFluidRegulator.collectDistinctFluids(throwingContents,
                IFluidTankProperties::canDrain, f -> true).isEmpty());

        FluidTank full = new FluidTank(new FluidStack(water, 1000), 1000);
        FluidTank src = new FluidTank(new FluidStack(water, 1000), 2000);
        reg.setTransferMode(TransferMode.KEEP_EXACT);
        SimpleFluidFilter ff = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        reg.getFluidFilterContainer().setFilter(ff);
        ff.getFilterReader().getFluidTank(0).setFluid(new FluidStack(water, 500));
        assertEquals(0, reg.doKeepExact(500, src, full, f -> true, 500, true));
    }

    @Test
    void regulatorKeepExactHandlesThrowingSimDrainSimFillAndRealDrain() {
        CoverFluidRegulator reg = new CoverFluidRegulator(def("test_reg_th"), mock(CoverableView.class),
                EnumFacing.NORTH, 1, 4000);
        FluidTank ok = new FluidTank(new FluidStack(water, 1000), 2000);
        FluidTank dst = new FluidTank(2000);
        IFluidHandler badSimDrain = new FluidTank(new FluidStack(water, 1000), 2000) {
            @Override public FluidStack drain(FluidStack r, boolean doDrain) {
                throw new IllegalStateException("sim drain fail");
            }
        };
        IFluidHandler badSimFill = new FluidTank(2000) {
            @Override public int fill(FluidStack r, boolean doFill) {
                throw new IllegalStateException("sim fill fail");
            }
        };
        IFluidHandler badRealDrain = new FluidTank(new FluidStack(water, 1000), 2000) {
            @Override public FluidStack drain(FluidStack r, boolean doDrain) {
                if (doDrain) throw new IllegalStateException("real drain fail");
                return super.drain(r, false);
            }
        };
        assertEquals(0, reg.doKeepExact(500, badSimDrain, dst, f -> true, 500, true));
        assertEquals(0, reg.doKeepExact(500, ok, badSimFill, f -> true, 500, true));
        assertEquals(0, reg.doKeepExact(500, badRealDrain, dst, f -> true, 500, true));
    }
}
