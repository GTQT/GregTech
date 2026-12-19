package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.cover.CoverDefinition;
import gregtech.api.cover.CoverableView;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.QueuedUnloadTestWorld;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfaceMutantTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_cdi_mut"), CoverDigitalInterface::new, ItemStack.EMPTY);

    @Test
    void setModeServerAndClientTriggerExpectedSideEffectsAndIsProxy() {
        CoverableView server = mock(CoverableView.class);
        when(server.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, server, EnumFacing.NORTH);
        assertTrue(cover.isProxy());

        cover.setMode(CoverDigitalInterface.MODE.ITEM, 4, EnumFacing.EAST);
        assertFalse(cover.isProxy());
        verify(server).writeCoverData(eq(cover), eq(GregtechDataCodes.UPDATE_COVER_MODE), any());
        verify(server).notifyBlockUpdate();
        verify(server).markDirty();

        CoverableView client = mock(CoverableView.class);
        when(client.getWorld()).thenReturn(new QueuedUnloadTestWorld(true));
        CoverDigitalInterface clientCover = new CoverDigitalInterface(DEF, client, EnumFacing.NORTH);
        clientCover.setMode(CoverDigitalInterface.MODE.PROXY, 0, EnumFacing.SOUTH);
        verify(client).scheduleRenderUpdate();
        clientCover.setMode(CoverDigitalInterface.MODE.PROXY, 2, EnumFacing.SOUTH);
        verify(client, times(1)).scheduleRenderUpdate();
    }

    @Test
    void subAndUnSubProxyModeCallMarkDirtyAndPreserveAllNbtFields() {
        CoverableView server = mock(CoverableView.class);
        when(server.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        when(server.getPos()).thenReturn(BlockPos.ORIGIN);
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, server, EnumFacing.NORTH);

        assertTrue(cover.subProxyMode(CoverDigitalInterface.MODE.FLUID));
        assertTrue(cover.subProxyMode(CoverDigitalInterface.MODE.ITEM));
        assertTrue(cover.subProxyMode(CoverDigitalInterface.MODE.ENERGY));
        assertTrue(cover.subProxyMode(CoverDigitalInterface.MODE.MACHINE));
        assertTrue(cover.unSubProxyMode(CoverDigitalInterface.MODE.FLUID));
        cover.setMode(CoverDigitalInterface.MODE.ENERGY, 7, EnumFacing.WEST);

        NBTTagCompound tag = new NBTTagCompound();
        cover.writeToNBT(tag);
        assertEquals(CoverDigitalInterface.MODE.ENERGY.ordinal(), tag.getByte("cdiMode"));
        assertEquals(EnumFacing.WEST.ordinal(), tag.getByte("cdiSpin"));
        assertEquals(7, tag.getInteger("cdiSlot"));
        assertEquals(0, tag.getInteger("cdi0"));
        assertEquals(1, tag.getInteger("cdi1"));
        assertEquals(1, tag.getInteger("cdi2"));
        assertEquals(1, tag.getInteger("cdi3"));
    }

    @Test
    void readFromNbtAcceptsBoundaryModesAndRejectsOutOfRange() {
        CoverableView server = mock(CoverableView.class);
        when(server.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        when(server.getPos()).thenReturn(BlockPos.ORIGIN);
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, server, EnumFacing.NORTH);

        NBTTagCompound zero = new NBTTagCompound();
        zero.setByte("cdiMode", (byte) 0);
        zero.setByte("cdiSpin", (byte) EnumFacing.EAST.ordinal());
        zero.setInteger("cdiSlot", 3);
        cover.readFromNBT(zero);
        assertEquals(CoverDigitalInterface.MODE.FLUID, cover.getMode());
        assertEquals(EnumFacing.EAST, cover.spin);
        assertEquals(3, cover.slot);

        NBTTagCompound maxValid = new NBTTagCompound();
        maxValid.setByte("cdiMode", (byte) (CoverDigitalInterface.MODE.VALUES.length - 1));
        cover.readFromNBT(maxValid);
        assertEquals(CoverDigitalInterface.MODE.PROXY, cover.getMode());

        NBTTagCompound tooHigh = new NBTTagCompound();
        tooHigh.setByte("cdiMode", (byte) CoverDigitalInterface.MODE.VALUES.length);
        cover.readFromNBT(tooHigh);
        assertEquals(CoverDigitalInterface.MODE.PROXY, cover.getMode());
        verify(server, never()).scheduleRenderUpdate();
    }
}
