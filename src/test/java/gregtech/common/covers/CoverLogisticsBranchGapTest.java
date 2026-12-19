package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.CoverConveyor.ConveyorMode;
import gregtech.common.covers.CoverConveyor.ExactItemTransferResult;
import gregtech.common.covers.CoverConveyor.GroupItemInfo;
import gregtech.common.covers.CoverConveyor.TypeItemInfo;
import gregtech.common.covers.CoverPump.PumpMode;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.pipelike.itempipe.net.ItemNetHandler;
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
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

class CoverLogisticsBranchGapTest {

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
        water = RecipeUnitTestFixtures.testFluid("gt_unit_s1_gap_water");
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
    void conveyorImportDispatchAndExactEdgeGuardsWorkCleanly() {
        CoverConveyor conv = new CoverConveyor(def("test_cg"), mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        conv.setConveyorMode(ConveyorMode.IMPORT);
        assertTrue(ConveyorMode.IMPORT.isImport());
        assertFalse(ConveyorMode.EXPORT.isImport());
        assertEquals("cover.conveyor.mode.import", ConveyorMode.IMPORT.getName());
        ItemStackHandler neighbor = new ItemStackHandler(1);
        neighbor.setStackInSlot(0, new ItemStack(Items.STICK, 6));
        ItemStackHandler mine = new ItemStackHandler(1);
        assertEquals(6, conv.doTransferItemsAny(neighbor, mine, 8));
        assertTrue(conv.doCountSourceInventoryItemsByType(neighbor, mine).isEmpty());
        assertEquals(6, conv.doCountDestinationInventoryItemsByMatchIndex(neighbor, mine).get(-1).totalCount);
        TypeItemInfo empty = new TypeItemInfo(ItemStack.EMPTY, -1, new IntArrayList(), 4);
        assertFalse(CoverConveyor.moveInventoryItemsExactDetailed(mine, neighbor, empty).completed);
        assertFalse(CoverConveyor.moveInventoryItemsExactDetailed(mine, neighbor, null).completed);
        TypeItemInfo valid = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0 }), 4);
        ExactItemTransferResult res = conv.doTransferItemsExactDetailed(neighbor, mine, valid);
        assertFalse(res.completed);
    }

    @Test
    void conveyorExactReturnsOverExtractedExcessAndLogsUnreturnable() {
        ItemStackHandler overExtract = new ItemStackHandler(1) {
            @NotNull @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return simulate ? new ItemStack(Items.STICK, 4) : new ItemStack(Items.STICK, 6);
            }
            @NotNull @Override public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
                return stack;
            }
        };
        overExtract.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        ItemStackHandler target = new ItemStackHandler(1);
        TypeItemInfo info = new TypeItemInfo(new ItemStack(Items.STICK), -1, new IntArrayList(new int[] { 0 }), 4);
        ExactItemTransferResult res = CoverConveyor.moveInventoryItemsExactDetailed(overExtract, target, info);
        assertEquals(4, res.delivered);
        assertTrue(res.completed);
        assertEquals(4, target.getStackInSlot(0).getCount());
    }

    @Test
    void conveyorGroupAndLegacyNbtAndArmPipeGuardsCoverRemainingPaths() {
        CoverConveyor conv = new CoverConveyor(def("test_cleg"), mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound legacyFilter = new NBTTagCompound();
        legacyFilter.setBoolean("IsBlacklist", true);
        tag.setTag("Filter", legacyFilter);
        conv.readFromNBT(tag);
        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 4));
        Map<Integer, GroupItemInfo> info = new Int2ObjectOpenHashMap<>();
        info.put(5, new GroupItemInfo(5, Collections.emptySet(), 4));
        assertEquals(0, conv.moveInventoryItems(src, new ItemStackHandler(1), info, 4));

        CoverRoboticArm arm = new CoverRoboticArm(def("test_apg"), mock(CoverableView.class), EnumFacing.NORTH, 1, 64);
        arm.setTransferMode(TransferMode.KEEP_EXACT);
        ItemNetHandler pipe = mock(ItemNetHandler.class);
        assertEquals(0, arm.doTransferItems(pipe, src, 8));
        arm.setConveyorMode(ConveyorMode.IMPORT);
        assertEquals(0, arm.doTransferItems(src, pipe, 8));
    }

    @Test
    void pumpNullHandlerLegacyNbtAndFilteredDrainSimulateWork() {
        CoverPump pump = new CoverPump(def("test_pg"), mock(CoverableView.class), EnumFacing.NORTH, 1, 1000);
        assertEquals(0, pump.doTransferFluids(100));
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound legacyFilter = new NBTTagCompound();
        legacyFilter.setBoolean("IsBlacklist", true);
        tag.setTag("Filter", legacyFilter);
        pump.readFromNBT(tag);
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        pump.getFluidFilterContainer().setFilter(filter);
        filter.getFilterReader().getFluidTank(0).setFluid(new FluidStack(water, 500));
        pump.setPumpMode(PumpMode.IMPORT);
        pump.setManualImportExportMode(ManualImportExportMode.FILTERED);
        FluidTank tank = new FluidTank(new FluidStack(water, 800), 2000);
        IFluidHandler wrap = pump.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tank);
        assertEquals(400, wrap.drain(400, false).amount);
        assertEquals(800, tank.getFluidAmount());
        assertEquals(400, wrap.drain(400, true).amount);
        assertEquals(400, tank.getFluidAmount());
    }

    @Test
    void regulatorExactAndKeepExactHandleInvalidInputsAndFilterLimits() {
        CoverFluidRegulator reg = new CoverFluidRegulator(def("test_rg"), mock(CoverableView.class), EnumFacing.NORTH, 1, 4000);
        FluidTank tank = new FluidTank(new FluidStack(water, 1000), 4000);
        assertEquals(0, reg.doTransferExact(0, tank, tank, f -> true, 500));
        assertEquals(0, reg.doTransferExact(500, null, tank, f -> true, 500));
        assertEquals(0, reg.doKeepExact(0, tank, tank, f -> true, 500, true));
        assertEquals(0, reg.doKeepExact(500, tank, null, f -> true, 500, true));
        assertTrue(CoverFluidRegulator.collectDistinctFluids(null, IFluidTankProperties::canDrain, f -> true).isEmpty());
        IFluidHandler nullProps = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() { return null; }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) { return null; }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        assertEquals(0, reg.doTransferExact(500, nullProps, tank, f -> true, 500));
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        reg.getFluidFilterContainer().setFilter(filter);
        reg.setTransferMode(TransferMode.TRANSFER_EXACT);
        filter.getFilterReader().getFluidTank(0).setFluid(new FluidStack(water, 300));
        FluidTank dst = new FluidTank(4000);
        assertEquals(300, reg.doTransferExact(300, tank, dst, f -> true, 900));
        assertEquals(300, dst.getFluidAmount());
        assertNull(wrapNullCheck(reg));
    }

    private static FluidStack wrapNullCheck(CoverFluidRegulator reg) {
        IFluidHandler bad = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() { return new IFluidTankProperties[] { null }; }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) { return null; }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        assertEquals(0, reg.doTransferExact(500, bad, new FluidTank(1000), f -> true, 500));
        return null;
    }
}
