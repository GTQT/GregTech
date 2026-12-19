package gregtech.common.covers;

import gregtech.api.capability.GregtechCapabilities;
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
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfacePacketsTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_cdi_pkt"), CoverDigitalInterface::new, ItemStack.EMPTY);
    private static Capability<IEnergyContainer> prevEnergyCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevEnergyCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEnergyCap;
    }

    @Test
    void readCustomDataHandlesModeAndMachinePackets() {
        CoverableView client = mock(CoverableView.class);
        when(client.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, client, EnumFacing.NORTH);
        cover.setMode(CoverDigitalInterface.MODE.ENERGY);

        PacketBuffer modeBuf = new PacketBuffer(Unpooled.buffer());
        modeBuf.writeByte(CoverDigitalInterface.MODE.MACHINE.ordinal());
        modeBuf.writeInt(2);
        modeBuf.writeByte(EnumFacing.SOUTH.getIndex());
        cover.readCustomData(GregtechDataCodes.UPDATE_COVER_MODE, modeBuf);
        assertEquals(CoverDigitalInterface.MODE.MACHINE, cover.getMode());
        assertEquals(2, cover.slot);
        assertEquals(EnumFacing.SOUTH, cover.spin);

        PacketBuffer machineBuf = new PacketBuffer(Unpooled.buffer());
        machineBuf.writeInt(10);
        machineBuf.writeInt(20);
        machineBuf.writeBoolean(true);
        machineBuf.writeBoolean(true);
        cover.readCustomData(GregtechDataCodes.UPDATE_MACHINE, machineBuf);
        verify(client, atLeastOnce()).scheduleRenderUpdate();
    }

    @Test
    void readCustomDataHandlesEnergyPacketsAndRenderPass() {
        CoverableView client = mock(CoverableView.class);
        when(client.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, client, EnumFacing.NORTH);
        cover.setMode(CoverDigitalInterface.MODE.ENERGY);

        PacketBuffer energyBuf = new PacketBuffer(Unpooled.buffer());
        energyBuf.writeLong(100L);
        energyBuf.writeLong(500L);
        cover.readCustomData(GregtechDataCodes.UPDATE_ENERGY, energyBuf);
        for (int i = 0; i < 15; i++) {
            PacketBuffer perBuf = new PacketBuffer(Unpooled.buffer());
            perBuf.writeLong(i);
            perBuf.writeLong(i * 2L);
            cover.readCustomData(GregtechDataCodes.UPDATE_ENERGY_PER, perBuf);
        }
        assertTrue(cover.shouldRenderInPass(0));
        assertFalse(cover.shouldRenderInPass(1));
    }

    @Test
    void readCustomDataHandlesFluidAndItemUpdatesSafely() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH);

        PacketBuffer fluidBuf = new PacketBuffer(Unpooled.buffer());
        fluidBuf.writeVarInt(2);
        fluidBuf.writeVarInt(1);
        fluidBuf.writeVarInt(0);
        NBTTagCompound fTag = new NBTTagCompound();
        fTag.setInteger("Capacity", 4000);
        new FluidStack(FluidRegistry.WATER, 500).writeToNBT(fTag);
        fluidBuf.writeCompoundTag(fTag);
        cover.readCustomData(GregtechDataCodes.UPDATE_FLUID, fluidBuf);

        PacketBuffer itemBuf = new PacketBuffer(Unpooled.buffer());
        itemBuf.writeVarInt(64);
        itemBuf.writeVarInt(2);
        itemBuf.writeVarInt(1);
        itemBuf.writeVarInt(0);
        itemBuf.writeCompoundTag(CoverDigitalInterface.fixItemStackSer(new ItemStack(Items.IRON_INGOT, 12)));
        cover.readCustomData(GregtechDataCodes.UPDATE_ITEM, itemBuf);

        PacketBuffer out = new PacketBuffer(Unpooled.buffer());
        cover.writeInitialSyncData(out);
        CoverDigitalInterface copy = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH);
        copy.readInitialSyncData(out);
        assertEquals(CoverDigitalInterface.MODE.PROXY, copy.getMode());
    }

    @Test
    void onAttachmentSelectsPriorityModeAndInitializesEmptyItems() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        IFluidHandler fluids = mock(IFluidHandler.class);
        when(fluids.getTankProperties()).thenReturn(new IFluidTankProperties[1]);
        CoverDigitalInterface fluidCover = withCaps(view, fluids, null, null, null);
        fluidCover.onAttachment(view, EnumFacing.NORTH, null, ItemStack.EMPTY);
        assertEquals(CoverDigitalInterface.MODE.FLUID, fluidCover.getMode());
        assertTrue(fluidCover.canCapabilityAttach());
        IItemHandler items = mock(IItemHandler.class);
        when(items.getSlots()).thenReturn(2);
        when(items.getStackInSlot(anyInt())).thenReturn(ItemStack.EMPTY);
        CoverDigitalInterface itemCover = withCaps(view, null, items, null, null);
        itemCover.onAttachment(view, EnumFacing.NORTH, null, ItemStack.EMPTY);
        assertEquals(CoverDigitalInterface.MODE.ITEM, itemCover.getMode());
        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        itemCover.writeInitialSyncData(init);
        verify(items, never()).extractItem(0, 1, false);
        CoverDigitalInterface energyCover = withCaps(view, null, null, mock(IEnergyContainer.class), null);
        energyCover.onAttachment(view, EnumFacing.NORTH, null, ItemStack.EMPTY);
        assertEquals(CoverDigitalInterface.MODE.ENERGY, energyCover.getMode());
        CoverDigitalInterface machineCover = withCaps(view, null, null, null, mock(IWorkable.class));
        machineCover.onAttachment(view, EnumFacing.NORTH, null, ItemStack.EMPTY);
        assertEquals(CoverDigitalInterface.MODE.MACHINE, machineCover.getMode());
    }

    @Test
    void proxyModeReturnsDefaultEnergyCapabilityOnlyWhenDefaultIsNull() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH);
        assertSame(IEnergyContainer.DEFAULT,
                cover.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null));

        IEnergyContainer existing = mock(IEnergyContainer.class);
        assertSame(existing, cover.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, existing));
        cover.setMode(CoverDigitalInterface.MODE.ITEM);
        assertSame(null, cover.getCapability(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, null));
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
