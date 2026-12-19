package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.GregtechTileCapabilities;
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
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfaceEdgeTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_cdi_edge"), CoverDigitalInterface::new, ItemStack.EMPTY);
    private static Capability<IWorkable> prevWorkableCap;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void setUpCap() {
        prevWorkableCap = GregtechTileCapabilities.CAPABILITY_WORKABLE;
        GregtechTileCapabilities.CAPABILITY_WORKABLE = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterAll
    static void tearDownCap() {
        GregtechTileCapabilities.CAPABILITY_WORKABLE = prevWorkableCap;
    }

    @Test
    void overloadsCoveredAccessorsCanAttachAndMissingNbtKeysUseDefaults() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, view, EnumFacing.EAST);

        assertNull(cover.getCoveredTE());
        assertEquals(EnumFacing.EAST, cover.getCoveredFacing());
        assertFalse(cover.canAttach(view, EnumFacing.EAST));

        cover.setMode(EnumFacing.WEST);
        cover.setMode(5);
        assertEquals(EnumFacing.WEST, cover.spin);
        assertEquals(5, cover.slot);

        cover.readFromNBT(new NBTTagCompound());
        assertEquals(CoverDigitalInterface.MODE.PROXY, cover.getMode());
        assertEquals(EnumFacing.NORTH, cover.spin);
        assertEquals(0, cover.slot);
        assertNull(cover.getMachineCapability());
    }

    @Test
    void readFluidsAndItemsHandleNullTagAndIoException() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH);

        PacketBuffer nullItemBuf = new PacketBuffer(Unpooled.buffer());
        nullItemBuf.writeVarInt(64);
        nullItemBuf.writeVarInt(1);
        nullItemBuf.writeVarInt(1);
        nullItemBuf.writeVarInt(0);
        nullItemBuf.writeCompoundTag(null);
        cover.readCustomData(GregtechDataCodes.UPDATE_ITEM, nullItemBuf);

        PacketBuffer badFluid = ioErrorBuffer(2, 1, 0);
        cover.readCustomData(GregtechDataCodes.UPDATE_FLUID, badFluid);
        PacketBuffer badItem = new PacketBuffer(Unpooled.buffer()) {
            private int calls;
            @Override public int readVarInt() { return calls++ == 0 ? 64 : 1; }
            @Override public NBTTagCompound readCompoundTag() throws IOException {
                throw new IOException("corrupt item");
            }
        };
        cover.readCustomData(GregtechDataCodes.UPDATE_ITEM, badItem);
        assertEquals(CoverDigitalInterface.MODE.PROXY, cover.getMode());
    }

    @Test
    void syncAllInfoDetectsFluidAmountChange() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        when(view.getOffsetTimer()).thenReturn(20L);
        IFluidHandler handler = mock(IFluidHandler.class);
        IFluidTankProperties t1 = mock(IFluidTankProperties.class);
        when(t1.getCapacity()).thenReturn(4000);
        when(t1.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 500));
        when(handler.getTankProperties()).thenReturn(new IFluidTankProperties[] { t1 });

        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH) {
            @Override public IFluidHandler getFluidCapability() { return handler; }
        };
        cover.setMode(CoverDigitalInterface.MODE.FLUID);
        cover.update();
        when(t1.getContents()).thenReturn(new FluidStack(FluidRegistry.WATER, 1000));
        cover.update();
        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        cover.writeInitialSyncData(init);
        assertTrue(init.readableBytes() > 0);
    }

    @Test
    void writeInitialSyncDataHandlesNullFluidPropertySafely() {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        PacketBuffer emptyFluids = new PacketBuffer(Unpooled.buffer());
        emptyFluids.writeVarInt(1);
        emptyFluids.writeVarInt(0);
        CoverDigitalInterface nullSlot = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH);
        nullSlot.readCustomData(GregtechDataCodes.UPDATE_FLUID, emptyFluids);
        PacketBuffer initNull = new PacketBuffer(Unpooled.buffer());
        nullSlot.writeInitialSyncData(initNull);
        assertTrue(initNull.readableBytes() > 0);
    }

    private static PacketBuffer ioErrorBuffer(int a, int b, int c) {
        return new PacketBuffer(Unpooled.buffer()) {
            private final int[] vals = new int[] { a, b, c };
            private int idx;
            @Override public int readVarInt() { return vals[idx++]; }
            @Override public NBTTagCompound readCompoundTag() throws IOException {
                throw new IOException("corrupt fluid");
            }
        };
    }
}
