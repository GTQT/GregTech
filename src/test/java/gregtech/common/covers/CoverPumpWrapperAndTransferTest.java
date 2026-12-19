package gregtech.common.covers;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.CoverPump.PumpMode;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.testutil.QueuedUnloadTestWorld;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverPumpWrapperAndTransferTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Capability<IControllable> prevControlCap;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_pump_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_pump_lava");
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
        prevControlCap = GregtechTileCapabilities.CAPABILITY_CONTROLLABLE;
        if (GregtechTileCapabilities.CAPABILITY_CONTROLLABLE == null) {
            GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        GregtechTileCapabilities.CAPABILITY_CONTROLLABLE = prevControlCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverPump createPump(CoverableView view, PumpMode mode, ManualImportExportMode manual) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_pump_wrap"),
                (d, v, s) -> null, ItemStack.EMPTY);
        CoverPump pump = new CoverPump(def, view, EnumFacing.EAST, 1, 1000);
        pump.setPumpMode(mode);
        pump.setManualImportExportMode(manual);
        return pump;
    }

    @Test
    void wrapperFillChecksFilteredModeBeforeTestingInputFluid() {
        AtomicInteger filterCalls = new AtomicInteger();
        CoverPump pump = createPump(mock(CoverableView.class), PumpMode.IMPORT, ManualImportExportMode.UNFILTERED);
        pump.getFluidFilterContainer().setFilter(new SimpleFluidFilter(new ItemStack(Items.PAPER)) {
            @Override public boolean testFluid(FluidStack stack) {
                filterCalls.incrementAndGet();
                return stack != null && stack.getFluid() == water;
            }
        });
        FluidTank tank = new FluidTank(4000);
        IFluidHandler wrap = pump.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tank);

        assertEquals(500, wrap.fill(new FluidStack(lava, 500), true));
        assertEquals(0, filterCalls.get());
        tank.setFluid(null);

        pump.setManualImportExportMode(ManualImportExportMode.FILTERED);
        assertEquals(0, wrap.fill(new FluidStack(lava, 500), true));
        assertEquals(1, filterCalls.get());
        assertEquals(500, wrap.fill(new FluidStack(water, 500), true));
        assertEquals(2, filterCalls.get());
    }

    @Test
    void wrapperDrainHandlesDisabledFilteredAndSimulatePaths() {
        FluidTank tank = new FluidTank(new FluidStack(water, 2000), 4000);
        CoverPump pump = createPump(mock(CoverableView.class), PumpMode.IMPORT, ManualImportExportMode.DISABLED);
        IFluidHandler wrap = pump.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tank);
        assertNull(wrap.drain(new FluidStack(water, 500), true));
        assertNull(wrap.drain(500, true));

        pump.getFluidFilterContainer().setFilter(new SimpleFluidFilter(new ItemStack(Items.PAPER)) {
            @Override public boolean testFluid(FluidStack stack) { return stack != null && stack.getFluid() == lava; }
        });
        pump.setManualImportExportMode(ManualImportExportMode.FILTERED);
        assertNull(wrap.drain(new FluidStack(water, 500), true));
        assertNull(wrap.drain(500, true));

        pump.setManualImportExportMode(ManualImportExportMode.UNFILTERED);
        assertEquals(500, wrap.drain(500, false).amount);
        assertEquals(2000, tank.getFluidAmount());
        assertEquals(500, wrap.drain(500, true).amount);
        assertEquals(1500, tank.getFluidAmount());
    }

    @Test
    void getCapabilityCachesRebindsAndReturnsControllable() {
        CoverPump pump = createPump(mock(CoverableView.class), PumpMode.EXPORT, ManualImportExportMode.UNFILTERED);
        FluidTank tankA = new FluidTank(4000);
        FluidTank tankB = new FluidTank(4000);

        assertNull(pump.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null));
        IFluidHandler wrapA1 = pump.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tankA);
        IFluidHandler wrapA2 = pump.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tankA);
        IFluidHandler wrapB = pump.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tankB);
        assertSame(wrapA1, wrapA2);
        assertNotSame(wrapA1, wrapB);
        assertSame(pump, pump.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null));
        assertEquals("fallback", pump.getCapability(null, "fallback"));
    }

    @Test
    void updateTransfersFluidAndResetsQuotaAtTickTwenty() {
        long[] timer = { 1L };
        FluidTank myTank = new FluidTank(new FluidStack(water, 2000), 4000);
        FluidTank neighborTank = new FluidTank(4000);
        CoverableView view = mock(CoverableView.class);
        when(view.getOffsetTimer()).thenAnswer(inv -> timer[0]);
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.EAST)).thenReturn(myTank);
        QueuedUnloadTestWorld world = new QueuedUnloadTestWorld(false);
        TileEntity neighbor = new TileEntity() {
            @SuppressWarnings("unchecked")
            @Override public <T> T getCapability(Capability<T> cap, EnumFacing facing) {
                return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? (T) neighborTank : null;
            }
        };
        world.putTile(new BlockPos(1, 0, 0), neighbor);
        when(view.getNeighbor(EnumFacing.EAST)).thenReturn(neighbor);

        CoverPump pump = createPump(view, PumpMode.EXPORT, ManualImportExportMode.UNFILTERED);
        pump.update();
        assertEquals(1000, neighborTank.getFluidAmount());
        assertEquals(0, pump.fluidLeftToTransferLastSecond);
        timer[0] = 20L;
        pump.update();
        assertEquals(1000, pump.fluidLeftToTransferLastSecond);
    }

    @Test
    void doTransferFluidsInternalHandlesImportAndExport() {
        CoverPump pump = createPump(mock(CoverableView.class), PumpMode.IMPORT, ManualImportExportMode.UNFILTERED);
        FluidTank myTank = new FluidTank(4000);
        FluidTank other = new FluidTank(new FluidStack(water, 800), 4000);

        assertEquals(500, pump.doTransferFluidsInternal(myTank, other, 500));
        assertEquals(500, myTank.getFluidAmount());
        pump.setPumpMode(PumpMode.EXPORT);
        assertEquals(300, pump.doTransferFluidsInternal(myTank, other, 300));
        assertEquals(200, myTank.getFluidAmount());
        assertEquals(600, other.getFluidAmount());
    }
}
