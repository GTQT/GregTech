package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.capability.IWorkable;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfaceSyncMutantTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_cdi_sync_m"), CoverDigitalInterface::new, ItemStack.EMPTY);

    @Test
    void subAndUnSubProxyModeMarkDirtyAndProxyToProxyPreservesCounts() {
        CoverableView view = serverView(0L);
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH);
        assertTrue(cover.subProxyMode(CoverDigitalInterface.MODE.FLUID));
        verify(view, times(1)).markDirty();
        assertTrue(cover.unSubProxyMode(CoverDigitalInterface.MODE.FLUID));
        verify(view, times(2)).markDirty();

        assertTrue(cover.subProxyMode(CoverDigitalInterface.MODE.ITEM));
        cover.setMode(CoverDigitalInterface.MODE.PROXY, 3, EnumFacing.EAST);
        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertEquals(1, tag.getInteger("cdi1"));
    }

    @Test
    void nbtPersistsAndRestoresAllFourProxyModeCounters() {
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.NORTH);
        NBTTagCompound in = new NBTTagCompound();
        in.setByte("cdiMode", (byte) CoverDigitalInterface.MODE.PROXY.ordinal());
        in.setInteger("cdi0", 2);
        in.setInteger("cdi1", 3);
        in.setInteger("cdi2", 4);
        in.setInteger("cdi3", 5);
        cover.readFromNBT(in);

        NBTTagCompound out = new NBTTagCompound();
        cover.writeToNBT(out);
        assertEquals(2, out.getInteger("cdi0"));
        assertEquals(3, out.getInteger("cdi1"));
        assertEquals(4, out.getInteger("cdi2"));
        assertEquals(5, out.getInteger("cdi3"));
    }

    @Test
    void syncAllInfoEnergyAndMachineChangesEmitPackets() {
        CoverableView view = serverView(20L);
        List<Integer> codes = new ArrayList<>();
        capturePackets(view, codes);
        IEnergyContainer energy = mock(IEnergyContainer.class);
        when(energy.getEnergyStored()).thenReturn(250L);
        when(energy.getEnergyCapacity()).thenReturn(1000L);
        when(energy.getInputPerSec()).thenReturn(60L);
        when(energy.getOutputPerSec()).thenReturn(30L);
        IWorkable machine = mock(IWorkable.class);
        when(machine.getProgress()).thenReturn(10);
        when(machine.getMaxProgress()).thenReturn(100);
        when(machine.isActive()).thenReturn(true);
        when(machine.isWorkingEnabled()).thenReturn(true);

        CoverDigitalInterface cover = withCaps(view, energy, machine);
        cover.subProxyMode(CoverDigitalInterface.MODE.ENERGY);
        cover.subProxyMode(CoverDigitalInterface.MODE.MACHINE);
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_ENERGY));
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_ENERGY_PER));
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_MACHINE));
    }

    @Test
    void syncAllInfoDetectsSubsequentEnergyAndMachineDeltas() {
        CoverableView view = serverView(20L);
        List<Integer> codes = new ArrayList<>();
        capturePackets(view, codes);
        IEnergyContainer energy = mock(IEnergyContainer.class);
        when(energy.getEnergyStored()).thenReturn(250L);
        when(energy.getEnergyCapacity()).thenReturn(1000L);
        IWorkable machine = mock(IWorkable.class);
        when(machine.getProgress()).thenReturn(10);
        when(machine.isActive()).thenReturn(true);
        CoverDigitalInterface cover = withCaps(view, energy, machine);
        cover.subProxyMode(CoverDigitalInterface.MODE.ENERGY);
        cover.subProxyMode(CoverDigitalInterface.MODE.MACHINE);
        cover.update();
        codes.clear();
        when(energy.getEnergyStored()).thenReturn(500L);
        when(machine.getProgress()).thenReturn(20);
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_ENERGY));
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_MACHINE));
        assertFalse(codes.contains(GregtechDataCodes.UPDATE_ITEM));
    }

    @Test
    void syncAllInfoDetectsEnergyCapacityOnlyAndMachineTickTwentySync() {
        CoverableView view = serverView(20L);
        List<Integer> codes = new ArrayList<>();
        capturePackets(view, codes);
        IEnergyContainer energy = mock(IEnergyContainer.class);
        when(energy.getEnergyStored()).thenReturn(0L);
        when(energy.getEnergyCapacity()).thenReturn(500L);
        IWorkable machine = mock(IWorkable.class);
        when(machine.isActive()).thenReturn(true);

        CoverDigitalInterface cover = withCaps(view, energy, machine);
        cover.setMode(CoverDigitalInterface.MODE.MACHINE);
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_ENERGY));

        codes.clear();
        when(energy.getEnergyCapacity()).thenReturn(800L);
        when(view.getOffsetTimer()).thenReturn(1L);
        cover.update();
        assertFalse(codes.contains(GregtechDataCodes.UPDATE_ENERGY));
        when(view.getOffsetTimer()).thenReturn(20L);
        cover.update();
        assertTrue(codes.contains(GregtechDataCodes.UPDATE_ENERGY));
    }

    private static CoverableView serverView(long timer) {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        when(view.getOffsetTimer()).thenReturn(timer);
        return view;
    }

    private static void capturePackets(CoverableView view, List<Integer> codes) {
        doAnswer(inv -> {
            PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
            Consumer<PacketBuffer> writer = inv.getArgument(2);
            writer.accept(buf);
            codes.add(inv.getArgument(1));
            buf.release();
            return null;
        }).when(view).writeCoverData(any(), anyInt(), any());
    }

    private static CoverDigitalInterface withCaps(CoverableView view, IEnergyContainer e, IWorkable m) {
        return new CoverDigitalInterface(DEF, view, EnumFacing.NORTH) {
            @Override public IEnergyContainer getEnergyCapability() { return e; }
            @Override public IWorkable getMachineCapability() { return m; }
        };
    }
}
