package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfacePacketsMutantTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_cdi_pkts_m"), CoverDigitalInterface::new, ItemStack.EMPTY);

    @Test
    void fluidSyncWritesCapacityAndContentsAndDetectsPropertyChanges() throws IOException {
        CoverableView view = serverView(20L);
        List<Integer> codes = new ArrayList<>();
        List<PacketBuffer> payloads = new ArrayList<>();
        capturePackets(view, codes, payloads);
        IFluidTankProperties tank = mock(IFluidTankProperties.class);
        when(tank.getCapacity()).thenReturn(4000);
        when(tank.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 500));
        when(tank.canFill()).thenReturn(true);
        when(tank.canDrain()).thenReturn(true);
        IFluidHandler fluids = mock(IFluidHandler.class);
        when(fluids.getTankProperties()).thenReturn(new IFluidTankProperties[] { tank });
        CoverDigitalInterface cover = withFluidItem(view, fluids, null);
        cover.setMode(CoverDigitalInterface.MODE.FLUID);
        cover.update();

        PacketBuffer first = payloads.get(codes.indexOf(GregtechDataCodes.UPDATE_FLUID));
        assertEquals(1, first.readVarInt());
        assertEquals(1, first.readVarInt());
        assertEquals(0, first.readVarInt());
        NBTTagCompound tag = first.readCompoundTag();
        assertEquals(4000, tag.getInteger("Capacity"));
        assertEquals(500, FluidStack.loadFluidStackFromNBT(tag).amount);
        first.release();
    }

    @Test
    void fluidSyncDetectsAmountFluidTypeNullTransitionAndFlags() {
        CoverableView view = serverView(20L);
        List<Integer> codes = new ArrayList<>();
        capturePackets(view, codes, new ArrayList<>());
        IFluidTankProperties tank = mock(IFluidTankProperties.class);
        when(tank.getCapacity()).thenReturn(4000);
        when(tank.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 500));
        when(tank.canFill()).thenReturn(true);
        when(tank.canDrain()).thenReturn(true);
        IFluidHandler fluids = mock(IFluidHandler.class);
        when(fluids.getTankProperties()).thenReturn(new IFluidTankProperties[] { tank });
        CoverDigitalInterface cover = withFluidItem(view, fluids, null);
        cover.setMode(CoverDigitalInterface.MODE.FLUID);
        cover.update();
        codes.clear();
        cover.update();
        assertTrue(codes.isEmpty());
        when(tank.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 900));
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_FLUID));
        codes.clear();
        when(tank.getContents()).thenReturn(new FluidStack(FluidRegistry.LAVA, 900));
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_FLUID));
        codes.clear();
        when(tank.getContents()).thenReturn(null);
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_FLUID));
    }

    @Test
    void itemSyncChecksSlotUpperBoundAndPopulatesEmptySlots() {
        CoverableView view = serverView(20L);
        List<Integer> codes = new ArrayList<>();
        capturePackets(view, codes, new ArrayList<>());
        IItemHandler items = mock(IItemHandler.class);
        when(items.getSlots()).thenReturn(2);
        when(items.getSlotLimit(0)).thenReturn(64);
        when(items.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 5));
        when(items.getStackInSlot(1)).thenReturn(ItemStack.EMPTY);
        CoverDigitalInterface cover = withFluidItem(view, null, items);
        cover.setMode(CoverDigitalInterface.MODE.ITEM, 2, EnumFacing.NORTH);
        cover.update();
        verify(items, never()).getSlotLimit(2);
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_ITEM));

        codes.clear();
        when(items.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 6));
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_ITEM));
    }

    @Test
    void readCustomDataDispatchesModeAndMachineRenderUpdate() {
        CoverableView client = mock(CoverableView.class);
        when(client.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, client, EnumFacing.NORTH);
        PacketBuffer modeBuf = new PacketBuffer(Unpooled.buffer());
        modeBuf.writeByte(CoverDigitalInterface.MODE.MACHINE.ordinal());
        modeBuf.writeInt(2);
        modeBuf.writeByte(EnumFacing.EAST.getIndex());
        cover.readCustomData(GregtechDataCodes.UPDATE_COVER_MODE, modeBuf);
        assertEquals(CoverDigitalInterface.MODE.MACHINE, cover.getMode());
        assertEquals(2, cover.slot);

        PacketBuffer machBuf = new PacketBuffer(Unpooled.buffer());
        machBuf.writeInt(10);
        machBuf.writeInt(20);
        machBuf.writeBoolean(true);
        machBuf.writeBoolean(true);
        cover.readCustomData(GregtechDataCodes.UPDATE_MACHINE, machBuf);
        verify(client, atLeast(2)).scheduleRenderUpdate();
        modeBuf.release();
        machBuf.release();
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

    private static CoverDigitalInterface withFluidItem(CoverableView view, IFluidHandler f, IItemHandler i) {
        return new CoverDigitalInterface(DEF, view, EnumFacing.NORTH) {
            @Override public IFluidHandler getFluidCapability() { return f; }
            @Override public IItemHandler getItemCapability() { return i; }
        };
    }
}
