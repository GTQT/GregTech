package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IWorkable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfaceStateAndSyncTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_cdi"), CoverDigitalInterface::new, ItemStack.EMPTY);

    @Test
    void proxySubscriptionsRejectProxyNullAndNonProxyModes() {
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.NORTH);
        assertTrue(cover.isProxy());
        assertFalse(cover.subProxyMode(CoverDigitalInterface.MODE.PROXY));
        assertFalse(cover.subProxyMode(null));
        assertFalse(cover.unSubProxyMode(CoverDigitalInterface.MODE.FLUID));
        assertTrue(cover.subProxyMode(CoverDigitalInterface.MODE.FLUID));
        assertTrue(cover.unSubProxyMode(CoverDigitalInterface.MODE.FLUID));
        assertFalse(cover.unSubProxyMode(CoverDigitalInterface.MODE.FLUID));

        cover.setMode(CoverDigitalInterface.MODE.ITEM);
        assertFalse(cover.subProxyMode(CoverDigitalInterface.MODE.FLUID));
        assertFalse(cover.unSubProxyMode(CoverDigitalInterface.MODE.FLUID));
    }

    @Test
    void setModePreservesSlotWhenNegativeResetsProxyAndHandlesClient() {
        CoverableView server = serverView(0L);
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, server, EnumFacing.NORTH);
        cover.subProxyMode(CoverDigitalInterface.MODE.ENERGY);
        cover.setMode(CoverDigitalInterface.MODE.FLUID, 3, EnumFacing.EAST);
        cover.setMode(CoverDigitalInterface.MODE.ITEM, -1, EnumFacing.SOUTH);
        assertEquals(CoverDigitalInterface.MODE.ITEM, cover.getMode());
        assertEquals(3, cover.slot);
        assertEquals(EnumFacing.SOUTH, cover.spin);

        cover.setMode(CoverDigitalInterface.MODE.PROXY);
        assertEquals(0, cover.proxyMode[CoverDigitalInterface.MODE.ENERGY.ordinal()]);

        CoverableView client = mock(CoverableView.class);
        when(client.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverDigitalInterface clientCover = new CoverDigitalInterface(DEF, client, EnumFacing.NORTH);
        clientCover.setMode(CoverDigitalInterface.MODE.MACHINE, -1, EnumFacing.WEST);
        assertEquals(0, clientCover.slot);
        verify(client).scheduleRenderUpdate();
    }

    @Test
    void nbtAndInvalidModeGuardRoundTripSafely() {
        CoverDigitalInterface src = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.UP);
        src.subProxyMode(CoverDigitalInterface.MODE.ITEM);
        NBTTagCompound tag = new NBTTagCompound();
        src.writeToNBT(tag);
        tag.setByte("cdiMode", (byte) 9);
        tag.setInteger("cdiSlot", 4);

        CoverDigitalInterface dst = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.UP);
        dst.readFromNBT(tag);
        assertEquals(CoverDigitalInterface.MODE.PROXY, dst.getMode());
        assertEquals(4, dst.slot);
        assertEquals(1, dst.proxyMode[1]);

        PacketBuffer badMode = new PacketBuffer(Unpooled.buffer());
        badMode.writeByte(-1);
        badMode.writeInt(2);
        badMode.writeByte(EnumFacing.EAST.getIndex());
        dst.readCustomData(GregtechDataCodes.UPDATE_COVER_MODE, badMode);
        assertEquals(CoverDigitalInterface.MODE.PROXY, dst.getMode());
        assertEquals(4, dst.slot);
    }

    @Test
    void syncAllInfoUpdatesEnergyRatesAndHandlesNullFluidSlotOnInitialSync() {
        CoverableView view = serverView(20L);
        List<Integer> codes = new ArrayList<>();
        List<PacketBuffer> payloads = new ArrayList<>();
        capturePackets(view, codes, payloads);

        IEnergyContainer energy = mock(IEnergyContainer.class);
        when(energy.getEnergyStored()).thenReturn(500L);
        when(energy.getEnergyCapacity()).thenReturn(1000L);
        when(energy.getInputPerSec()).thenReturn(120L);
        when(energy.getOutputPerSec()).thenReturn(40L);
        CoverDigitalInterface cover = withCaps(view, null, null, energy, null);
        cover.setMode(CoverDigitalInterface.MODE.ENERGY);
        cover.update();

        int idx = codes.indexOf(GregtechDataCodes.UPDATE_ENERGY_PER);
        assertTrue(idx >= 0);
        assertEquals(120L, payloads.get(idx).readLong());
        assertEquals(40L, payloads.get(idx).readLong());
        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        cover.writeInitialSyncData(init);
        CoverDigitalInterface reader = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.NORTH);
        reader.readInitialSyncData(init);
        assertEquals(CoverDigitalInterface.MODE.ENERGY, reader.getMode());
    }

    @Test
    void syncAllInfoHandlesItemsNegativeSlotFluidsAndMachinePackets() {
        CoverableView view = serverView(20L);
        List<Integer> codes = new ArrayList<>();
        List<PacketBuffer> payloads = new ArrayList<>();
        capturePackets(view, codes, payloads);
        IItemHandler items = mock(IItemHandler.class);
        when(items.getSlots()).thenReturn(1);
        when(items.getSlotLimit(0)).thenReturn(64);
        when(items.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 5));
        IFluidHandler fluids = mock(IFluidHandler.class);
        IFluidTankProperties tank = mock(IFluidTankProperties.class);
        when(tank.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 1000));
        when(tank.getCapacity()).thenReturn(4000);
        when(fluids.getTankProperties()).thenReturn(new IFluidTankProperties[] { tank });
        IWorkable machine = mock(IWorkable.class);
        when(machine.getMaxProgress()).thenReturn(100);
        when(machine.getProgress()).thenReturn(50);
        when(machine.isActive()).thenReturn(true);
        when(machine.isWorkingEnabled()).thenReturn(true);
        CoverDigitalInterface cover = withCaps(view, fluids, items, null, machine);
        cover.subProxyMode(CoverDigitalInterface.MODE.FLUID);
        cover.subProxyMode(CoverDigitalInterface.MODE.ITEM);
        cover.subProxyMode(CoverDigitalInterface.MODE.MACHINE);
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_FLUID));
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_ITEM));
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_MACHINE));
        verify(items, never()).getSlotLimit(-1);
    }

    private static CoverableView serverView(long timer) {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        when(view.getOffsetTimer()).thenReturn(timer);
        return view;
    }

    private static void capturePackets(CoverableView view, List<Integer> codes, List<PacketBuffer> payloads) {
        doAnswer(inv -> {
            PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
            Consumer<PacketBuffer> writer = inv.getArgument(2);
            writer.accept(buf);
            codes.add(inv.getArgument(1));
            payloads.add(buf);
            return null;
        }).when(view).writeCoverData(any(), anyInt(), any());
    }

    private static CoverDigitalInterface withCaps(CoverableView view, IFluidHandler f, IItemHandler i,
                                                  IEnergyContainer e, IWorkable m) {
        return new CoverDigitalInterface(DEF, view, EnumFacing.NORTH) {
            @Override public IFluidHandler getFluidCapability() { return f; }
            @Override public IItemHandler getItemCapability() { return i; }
            @Override public IEnergyContainer getEnergyCapability() { return e; }
            @Override public IWorkable getMachineCapability() { return m; }
        };
    }
}
