package gregtech.common.covers;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.api.modules.IModuleManager;
import gregtech.common.covers.filter.BaseFilter;
import gregtech.common.covers.filter.SimpleFluidFilter;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CoverFluidFilterCoverTest {

    private static IModuleManager prevModuleManager;
    private static Capability<IFluidHandler> prevFluidCap;
    private static Fluid water;
    private static Fluid lava;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void init() {
        prevModuleManager = RecipeUnitTestFixtures.initHeadless();
        water = RecipeUnitTestFixtures.testFluid("gt_unit_ff_water");
        lava = RecipeUnitTestFixtures.testFluid("gt_unit_ff_lava");
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        if (CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY == null) {
            CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
        }
    }

    @AfterAll
    static void restore() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
        RecipeUnitTestFixtures.restoreModuleManager(prevModuleManager);
    }

    private static CoverFluidFilter createCover(CoverableView view, EnumFacing side) {
        CoverDefinition def = new CoverDefinition(new ResourceLocation("gregtech", "test_fluid_filter_cov"),
                (d, v, s) -> null, new ItemStack(Items.PAPER));
        return new CoverFluidFilter(def, view, side, "cover.fluid_filter.title", null);
    }

    @Test
    void getPickItemCopiesStackAndCanAttachUsesParameterSide() {
        CoverableView view = mock(CoverableView.class);
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.SOUTH))
                .thenReturn(new FluidTank(1000));
        CoverFluidFilter cover = createCover(view, EnumFacing.NORTH);
        cover.onAttachment(view, EnumFacing.NORTH, null, new ItemStack(Items.PAPER, 4));

        ItemStack picked = cover.getPickItem();
        assertNotSame(cover.getFilterContainer().getFilterStack(), picked);
        picked.setCount(32);
        assertEquals(1, cover.getFilterContainer().getFilterStack().getCount());
        assertFalse(cover.canAttach(view, EnumFacing.NORTH));
        assertTrue(cover.canAttach(view, EnumFacing.SOUTH));
        assertTrue(cover.canPipePassThrough());
        assertSame(BaseFilter.ERROR_FILTER, cover.getFilter());
    }

    @Test
    void nbtRoundTripPreservesFilterModeAndAllowFlow() {
        CoverableView view = mock(CoverableView.class);
        CoverFluidFilter src = createCover(view, EnumFacing.NORTH);
        src.setFilterMode(FluidFilterMode.FILTER_DRAIN);
        src.allowFlow = true;
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);

        CoverFluidFilter dst = createCover(view, EnumFacing.NORTH);
        dst.readFromNBT(tag);
        assertEquals(FluidFilterMode.FILTER_DRAIN, dst.getFilterMode());
        assertTrue(dst.allowFlow);
        verify(view, atLeastOnce()).markDirty();
    }

    @Test
    void initialSyncHandlesValidAndCorruptPacketCleanly() {
        CoverableView view = mock(CoverableView.class);
        when(view.getPos()).thenReturn(new BlockPos(2, 3, 4));
        CoverFluidFilter dst = createCover(view, EnumFacing.NORTH);
        PacketBuffer corrupt = new PacketBuffer(Unpooled.buffer()) {
            @Override public ItemStack readItemStack() throws IOException {
                throw new IOException("corrupt fluid filter");
            }
        };
        try {
            corrupt.writeByte(FluidFilterMode.FILTER_BOTH.ordinal());
            corrupt.writeBoolean(false);
            corrupt.writeBoolean(true);
            dst.readInitialSyncData(corrupt);
            assertEquals(FluidFilterMode.FILTER_BOTH, dst.getFilterMode());
            assertFalse(dst.allowFlow);
        } finally {
            corrupt.release();
        }
    }

    @Test
    void filteredWrapperHandlesDrainIntNullAndZeroAmountSafely() {
        CoverFluidFilter cover = createCover(mock(CoverableView.class), EnumFacing.NORTH);
        SimpleFluidFilter filter = new SimpleFluidFilter(new ItemStack(Items.PAPER));
        cover.getFilterContainer().setFilter(filter);
        filter.getFilterReader().getFluidTank(0).setFluid(new FluidStack(water, 1000));
        cover.setFilterMode(FluidFilterMode.FILTER_DRAIN);

        FluidTank tank = new FluidTank(4000);
        IFluidHandler wrap = cover.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, tank);
        assertNull(wrap.drain(500, true));
        assertEquals(0, wrap.fill(new FluidStack(water, 500), true));
        cover.allowFlow = true;
        assertEquals(500, wrap.fill(new FluidStack(lava, 500), true));
        assertNull(wrap.drain(500, true));
        tank.setFluid(new FluidStack(water, 500));
        assertEquals(200, wrap.drain(new FluidStack(water, 200), true).amount);
        cover.setFilterMode(FluidFilterMode.FILTER_FILL);
        assertEquals(300, wrap.drain(300, true).amount);
        cover.allowFlow = false;
        assertEquals(500, wrap.fill(new FluidStack(water, 500), true));
        assertNull(wrap.drain(new FluidStack(water, 500), true));
    }

    @Test
    void getCapabilityHandlesNonFluidHandlerNullCacheAndRebind() {
        CoverFluidFilter cover = createCover(mock(CoverableView.class), EnumFacing.NORTH);
        FluidTank a = new FluidTank(1000);
        FluidTank b = new FluidTank(1000);

        assertNull(cover.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null));
        IFluidHandler w1 = cover.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, a);
        IFluidHandler w2 = cover.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, a);
        IFluidHandler w3 = cover.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, b);
        assertSame(w1, w2);
        assertNotSame(w1, w3);
        assertEquals("fallback", cover.getCapability(null, "fallback"));
    }
}
