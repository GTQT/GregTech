package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.items.metaitem.StandardMetaItem;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.filter.IFilter;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.common.covers.filter.SmartItemFilter;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverArmPumpRegulatorMutantTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IItemHandler> prevItemCap;
    private static Capability<IFluidHandler> prevFluidCap;
    private static ItemStack fluidFilterStack;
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
        water = RecipeUnitTestFixtures.testFluid("gt_unit_arm_pump_water");
        StandardMetaItem meta = new StandardMetaItem();
        meta.setRegistryName(new ResourceLocation("gt_issue12_pump_m", "meta_item"));
        meta.addItem(1, "fluid_filter").addComponents(IFilter.factory(SimpleFluidFilter::new));
        ForgeRegistries.ITEMS.register(meta);
        fluidFilterStack = new ItemStack(meta, 1, 1);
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
    void roboticArmSmartFilterMultiplierAppliesOnlyToWhitelistAndChecksHalfBoundary() {
        assertEquals(10, CoverRoboticArm.smartFilterAmount(10, 19, 40, 4));
        assertEquals(20, CoverRoboticArm.smartFilterAmount(10, 20, 40, 4));

        SmartItemFilter fixed = new SmartItemFilter(new ItemStack(Items.PAPER)) {
            @Override public int getTransferLimit(ItemStack stack, int globalTransferLimit) {
                return stack.getItem() == Items.STICK ? 2 : 0;
            }
        };
        CoverRoboticArm arm = new CoverRoboticArm(def("test_arm_sm"), mock(CoverableView.class),
                EnumFacing.NORTH, 1, 64);
        arm.setTransferMode(TransferMode.TRANSFER_EXACT);
        arm.getItemFilterContainer().setFilter(fixed);
        arm.getItemFilterContainer().setTransferSize(4);

        ItemStackHandler src = new ItemStackHandler(1);
        src.setStackInSlot(0, new ItemStack(Items.STICK, 8));
        ItemStackHandler dst = new ItemStackHandler(1);
        assertEquals(8, arm.doTransferExact(dst, src, 16));

        fixed.setBlacklistFilter(true);
        src.setStackInSlot(0, new ItemStack(Items.COAL, 8));
        dst.setStackInSlot(0, ItemStack.EMPTY);
        assertEquals(4, arm.doTransferExact(dst, src, 16));
    }

    @Test
    void roboticArmReadInitialSyncDataAppliesTransferModeMaxSize() {
        CoverRoboticArm arm = new CoverRoboticArm(def("test_arm_sync_m"), mock(CoverableView.class),
                EnumFacing.NORTH, 1, 64);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        buf.writeInt(64);
        buf.writeInt(5);
        buf.writeByte(CoverConveyor.ConveyorMode.EXPORT.ordinal());
        buf.writeByte(DistributionMode.INSERT_FIRST.ordinal());
        buf.writeByte(ManualImportExportMode.DISABLED.ordinal());
        arm.getItemFilterContainer().writeInitialSyncData(buf);
        buf.writeByte(TransferMode.KEEP_EXACT.ordinal());
        arm.readInitialSyncData(buf);
        assertEquals(TransferMode.KEEP_EXACT.maxStackSize, arm.getItemFilterContainer().getMaxTransferSize());
        buf.release();
    }

    @Test
    void pumpSettersMarkDirtyLegacyNbtLoadsAndWrapperEnforcesGuards() {
        CoverableView view = mock(CoverableView.class);
        CoverPump pump = new CoverPump(def("test_pump_m"), view, EnumFacing.NORTH, 1, 4000);
        pump.setTransferRate(1000);
        pump.adjustTransferRate(500);
        pump.setBucketMode(CoverPump.BucketMode.BUCKET);
        pump.setManualImportExportMode(ManualImportExportMode.FILTERED);
        verify(view, times(4)).markDirty();

        CoverPump src = new CoverPump(def("test_pump_leg"), mock(CoverableView.class), EnumFacing.NORTH, 1, 4000);
        src.getFluidFilterContainer().setFilterStack(fluidFilterStack.copy());
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        tag.getCompoundTag("Filter").setBoolean("IsBlacklist", true);
        CoverPump loaded = new CoverPump(def("test_pump_leg2"), mock(CoverableView.class), EnumFacing.NORTH, 1, 4000);
        loaded.readFromNBT(tag);
        assertTrue(loaded.getFluidFilterContainer().isBlacklistFilter());

        FluidTank tank = new FluidTank(new FluidStack(water, 1000), 4000);
        IFluidHandler wrapped = pump.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tank);
        pump.setManualImportExportMode(ManualImportExportMode.DISABLED);
        pump.setPumpMode(CoverPump.PumpMode.EXPORT);
        assertEquals(0, wrapped.fill(new FluidStack(water, 100), true));
        pump.setPumpMode(CoverPump.PumpMode.IMPORT);
        assertNull(wrapped.drain(new FluidStack(water, 100), true));
    }

    @Test
    void regulatorHaltsWindowOnAbortedAny() {
        CoverableView view = mock(CoverableView.class);
        CoverFluidRegulator reg = new CoverFluidRegulator(def("test_reg_m"), view, EnumFacing.EAST, 1, 2000);
        IFluidHandler badSrc = mock(IFluidHandler.class);
        when(badSrc.getTankProperties()).thenReturn(null);
        TileEntity neighbor = new TileEntity() {
            @SuppressWarnings("unchecked") @Override public <T> T getCapability(Capability<T> cap, EnumFacing facing) {
                return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? (T) badSrc : null;
            }
        };
        when(view.getNeighbor(EnumFacing.EAST)).thenReturn(neighbor);
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.EAST))
                .thenReturn(new FluidTank(4000));
        when(view.getOffsetTimer()).thenReturn(1L);
        reg.setPumpMode(CoverPump.PumpMode.IMPORT);
        reg.doTransferFluidsInternal(new FluidTank(4000), badSrc, 1000);
        reg.update();
        verify(badSrc, times(1)).getTankProperties();
    }

    @Test
    void regulatorExactStopsAtZeroRemaining() {
        AtomicInteger propsRead = new AtomicInteger();
        IFluidTankProperties t0 = new FluidTank(new FluidStack(water, 1000), 4000).getTankProperties()[0];
        IFluidTankProperties t1 = mock(IFluidTankProperties.class);
        when(t1.getContents()).thenAnswer(inv -> {
            propsRead.incrementAndGet();
            return new FluidStack(water, 1000);
        });
        IFluidHandler twoTanks = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[] { t0, t1 };
            }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) { return r.copy(); }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
        CoverFluidRegulator exact = new CoverFluidRegulator(def("test_reg_ex"), mock(CoverableView.class),
                EnumFacing.EAST, 1, 2000);
        assertEquals(500, exact.doTransferExact(500, twoTanks, new FluidTank(4000), f -> true, 500));
        assertEquals(0, propsRead.get());
    }
}
