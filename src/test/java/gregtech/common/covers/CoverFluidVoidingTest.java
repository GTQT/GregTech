package gregtech.common.covers;

import gregtech.api.capability.GregtechTileCapabilities;
import gregtech.api.capability.IControllable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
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

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CoverFluidVoidingTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Capability<IControllable> prevControlCap;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_fv_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_fv_lava");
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

    private static CoverFluidVoiding createVoiding(CoverableView view) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_fluid_void"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverFluidVoiding(def, view, EnumFacing.NORTH);
    }

    private static CoverFluidVoidingAdvanced createAdvanced(CoverableView view) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_fluid_void_adv"),
                (d, v, s) -> null, ItemStack.EMPTY);
        return new CoverFluidVoidingAdvanced(def, view, EnumFacing.NORTH);
    }

    @Test
    void nullFluidTankGuardsNullAndZeroAndBasicVoidingHonorsTickAndFilter() {
        FluidTank tank = new FluidTank(new FluidStack(water, 1000), 4000);
        CoverableView view = mock(CoverableView.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH)).thenReturn(tank);
        CoverFluidVoiding cover = createVoiding(view);

        assertEquals(0, cover.nullFluidTank.fill(null, true));
        assertEquals(0, cover.nullFluidTank.fill(new FluidStack(water, 0), true));
        assertEquals(500, cover.nullFluidTank.fill(new FluidStack(water, 500), true));
        assertFalse(cover.createPumpModeRow());
        assertFalse(cover.createThroughputRow());
        assertSame(cover.nullFluidTank, cover.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null));
        assertSame(cover, cover.getCapability(GregtechTileCapabilities.CAPABILITY_CONTROLLABLE, null));
        assertEquals("fb", cover.getCapability(null, "fb"));

        cover.update();
        assertEquals(1000, tank.getFluidAmount());
        cover.setWorkingEnabled(true);
        cover.update();
        assertEquals(0, tank.getFluidAmount());
    }

    private static IFluidHandler nonCopyingHandler(FluidStack backing, AtomicInteger drained) {
        return new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() {
                return new IFluidTankProperties[] { null, new FluidTankProperties(backing, 4000) };
            }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Override public FluidStack drain(FluidStack r, boolean doDrain) {
                if (doDrain) drained.addAndGet(r.amount);
                return r;
            }
            @Override public FluidStack drain(int maxDrain, boolean doDrain) { return null; }
        };
    }

    @Test
    void voidOverflowUsesGetTransferAmountHonorsPredicateAndDoesNotMutateSource() {
        FluidStack backing = new FluidStack(water, 1000);
        AtomicInteger drained = new AtomicInteger();
        IFluidHandler nonCopying = nonCopyingHandler(backing, drained);
        CoverableView view = mock(CoverableView.class);
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.NORTH))
                .thenReturn(nonCopying);
        CoverFluidVoidingAdvanced cover = createAdvanced(view);
        cover.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        cover.getFluidFilterContainer().setTransferSize(400);

        cover.doTransferFluids();
        assertEquals(1000, backing.amount);
        assertEquals(600, drained.get());
        drained.set(0);
        cover.voidOverflow(nonCopying, f -> f.getFluid() == lava, 100);
        assertEquals(0, drained.get());
        cover.voidOverflow(mock(IFluidHandler.class), f -> true, 100);
        cover.voidOverflow(null, f -> true, 100);
    }

    @Test
    void voidOverflowWithFilterKeepsConfiguredAmountAndSkipsBelowThreshold() {
        FluidTank waterTank = new FluidTank(new FluidStack(water, 1200), 4000);
        CoverFluidVoidingAdvanced cover = createAdvanced(mock(CoverableView.class));
        cover.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        cover.getFluidFilterContainer().setFilter(filter);
        filter.getFilterReader().getFluidTank(0).setFluid(new FluidStack(water, 500));

        cover.voidOverflow(waterTank, cover.getFluidFilterContainer()::test, 100);
        assertEquals(500, waterTank.getFluidAmount());
        cover.voidOverflow(waterTank, cover.getFluidFilterContainer()::test, 100);
        assertEquals(500, waterTank.getFluidAmount());
    }

    @Test
    void advancedFluidVoidingSyncsModeAndMigratesLegacyTransferAmount() {
        CoverFluidVoidingAdvanced src = createAdvanced(mock(CoverableView.class));
        src.setVoidingMode(VoidingMode.VOID_OVERFLOW);
        src.getFluidFilterContainer().setTransferSize(900);

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        tag.getCompoundTag("Filter").removeTag("TransferStackSize");
        tag.setInteger("TransferAmount", 750);
        CoverFluidVoidingAdvanced loaded = createAdvanced(mock(CoverableView.class));
        loaded.readFromNBT(tag);
        assertEquals(VoidingMode.VOID_OVERFLOW, loaded.getVoidingMode());
        assertEquals(750, loaded.getTransferAmount());

        CoverFluidVoidingAdvanced syncDst = createAdvanced(mock(CoverableView.class));
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        try {
            src.writeInitialSyncData(buf);
            syncDst.readInitialSyncData(buf);
            assertEquals(VoidingMode.VOID_OVERFLOW, syncDst.getVoidingMode());
            assertEquals(VoidingMode.VOID_OVERFLOW.maxStackSize,
                    syncDst.getFluidFilterContainer().getMaxTransferSize());
        } finally {
            buf.release();
        }
    }
}
