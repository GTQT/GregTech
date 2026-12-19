package gregtech.common.covers.detector;

import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandlerModifiable;

import io.netty.buffer.Unpooled;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDetectorFluidTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_fluid"), CoverDetectorFluid::new, ItemStack.EMPTY);
    private static final CoverDefinition ADV_DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_det_fluid_adv"), CoverDetectorFluidAdvanced::new, ItemStack.EMPTY);
    private static Capability<IFluidHandler> prevFluidCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevFluidCap = CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY;
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY = prevFluidCap;
    }

    @Test
    void fluidDetectorHandlesOverflowAcrossLargeTanksAndZeroCapacity() {
        CoverableView view = mock(CoverableView.class);
        IFluidHandler handler = mock(IFluidHandler.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        CoverDetectorFluid cover = new CoverDetectorFluid(DEF, view, EnumFacing.NORTH);

        assertFalse(cover.canAttach(view, EnumFacing.NORTH));
        when(view.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)).thenReturn(true);
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)).thenReturn(handler);
        assertTrue(cover.canAttach(view, EnumFacing.NORTH));

        IFluidTankProperties t1 = tank(FluidRegistry.WATER, Integer.MAX_VALUE, Integer.MAX_VALUE);
        IFluidTankProperties t2 = tank(FluidRegistry.WATER, 0, Integer.MAX_VALUE);
        when(handler.getTankProperties()).thenReturn(new IFluidTankProperties[] { t1, t2 });
        cover.update();
        assertEquals(7, cover.getRedstoneSignalOutput());

        when(handler.getTankProperties()).thenReturn(new IFluidTankProperties[0]);
        cover.update();
        assertEquals(7, cover.getRedstoneSignalOutput());
    }

    @Test
    void advancedFluidDetectorComputesContinuousAndLatchedSignals() {
        CoverableView view = mock(CoverableView.class);
        IFluidHandler handler = mock(IFluidHandler.class);
        when(view.getOffsetTimer()).thenReturn(20L);
        when(view.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)).thenReturn(handler);
        CoverDetectorFluidAdvanced cover = new CoverDetectorFluidAdvanced(ADV_DEF, view, EnumFacing.EAST);

        cover.setMinValue(1000L);
        cover.setMaxValue(5000L);
        IFluidTankProperties[] w3000 = new IFluidTankProperties[] { tank(FluidRegistry.WATER, 3000, 10000) };
        IFluidTankProperties[] w6000 = new IFluidTankProperties[] { tank(FluidRegistry.WATER, 6000, 10000) };
        when(handler.getTankProperties()).thenReturn(w3000);
        cover.update();
        assertEquals(8, cover.getRedstoneSignalOutput());

        cover.setLatched(true);
        assertTrue(cover.isLatched());
        when(handler.getTankProperties()).thenReturn(w6000);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());

        when(handler.getTankProperties()).thenReturn(w3000);
        cover.update();
        assertEquals(0, cover.getRedstoneSignalOutput());
    }

    @Test
    void advancedFluidDetectorNbtRestoresSignalAndDropsFilterOnRemoval() {
        CoverableView view = mock(CoverableView.class);
        AtomicReference<IItemHandlerModifiable> dropped = new AtomicReference<>();
        CoverDetectorFluidAdvanced src = new CoverDetectorFluidAdvanced(ADV_DEF, view, EnumFacing.SOUTH) {
            @Override
            protected void dropInventoryContents(@NotNull IItemHandlerModifiable inventory) {
                dropped.set(inventory);
            }
        };
        src.setMinValue(2000L);
        src.setMaxValue(8000L);
        src.setLatched(true);
        src.setRedstoneSignalOutput(15);

        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        CoverDetectorFluidAdvanced dst = new CoverDetectorFluidAdvanced(ADV_DEF, view, EnumFacing.SOUTH);
        dst.readFromNBT(tag);
        assertEquals(2000L, dst.getMinValue());
        assertEquals(8000L, dst.getMaxValue());
        assertTrue(dst.isLatched());
        assertEquals(15, dst.getRedstoneSignalOutput());
        src.onRemoval();
        assertSame(src.fluidFilter, dropped.get());
    }

    @Test
    void advancedFluidDetectorReadsLegacyIntNbtAndSyncs() {
        CoverableView view = mock(CoverableView.class);
        CoverDetectorFluidAdvanced dst = new CoverDetectorFluidAdvanced(ADV_DEF, view, EnumFacing.SOUTH);
        NBTTagCompound intTag = new NBTTagCompound();
        intTag.setInteger("min", 100);
        intTag.setInteger("max", 900);
        dst.readFromNBT(intTag);
        assertEquals(100L, dst.getMinValue());
        assertEquals(900L, dst.getMaxValue());

        dst.setMinValue(2000L);
        dst.setMaxValue(8000L);
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        dst.writeInitialSyncData(buf);
        CoverDetectorFluidAdvanced synced = new CoverDetectorFluidAdvanced(ADV_DEF, view, EnumFacing.SOUTH);
        synced.readInitialSyncData(buf);
        assertEquals(8000L, synced.getMaxValue());
    }

    @Test
    void fluidDetectorsSkipOffIntervalAndNullHandler() {
        CoverableView view = mock(CoverableView.class);
        when(view.getOffsetTimer()).thenReturn(5L);
        CoverDetectorFluid normal = new CoverDetectorFluid(DEF, view, EnumFacing.NORTH);
        normal.setRedstoneSignalOutput(3);
        normal.update();
        when(view.getOffsetTimer()).thenReturn(20L);
        normal.update();
        assertEquals(3, normal.getRedstoneSignalOutput());

        CoverDetectorFluidAdvanced adv = new CoverDetectorFluidAdvanced(ADV_DEF, view, EnumFacing.NORTH);
        adv.setRedstoneSignalOutput(4);
        adv.update();
        assertEquals(4, adv.getRedstoneSignalOutput());
        when(view.getOffsetTimer()).thenReturn(5L);
        adv.update();
        assertEquals(4, adv.getRedstoneSignalOutput());
    }

    private static IFluidTankProperties tank(Fluid fluid, int amount, int cap) {
        IFluidTankProperties prop = mock(IFluidTankProperties.class);
        when(prop.getContents()).thenReturn(amount > 0 ? new FluidStack(fluid, amount) : null);
        when(prop.getCapacity()).thenReturn(cap);
        return prop;
    }
}
