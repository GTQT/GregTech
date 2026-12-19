package gregtech.common.covers;

import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IEnergyContainer;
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
import net.minecraftforge.items.IItemHandler;

import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class CoverDigitalInterfaceInitMutantTest {

    private static final CoverDefinition DEF = new CoverDefinition(
            new ResourceLocation("gregtech", "test_cdi_init_m"), CoverDigitalInterface::new, ItemStack.EMPTY);

    @Test
    void onAttachmentInitializesItemsToEmptyAndInitialSyncCallsSyncAll() {
        CoverableView view = serverView(20L);
        IItemHandler items = mock(IItemHandler.class);
        when(items.getSlots()).thenReturn(2);
        when(items.getStackInSlot(0)).thenReturn(new ItemStack(Items.IRON_INGOT, 3));
        when(items.getStackInSlot(1)).thenReturn(ItemStack.EMPTY);
        when(items.getSlotLimit(0)).thenReturn(64);
        CoverDigitalInterface src = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH) {
            @Override public IItemHandler getItemCapability() { return items; }
        };
        src.onAttachment(view, EnumFacing.NORTH, null, ItemStack.EMPTY);
        assertEquals(CoverDigitalInterface.MODE.ITEM, src.getMode());

        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(init);
        CoverDigitalInterface dst = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.NORTH);
        dst.readInitialSyncData(init);
        assertEquals(CoverDigitalInterface.MODE.ITEM, dst.getMode());
        init.release();
    }

    @Test
    void readInitialSyncDataClearsPreExistingEnergyHistory() {
        CoverDigitalInterface src = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.NORTH);
        PacketBuffer init = new PacketBuffer(Unpooled.buffer());
        src.writeInitialSyncData(init);
        CoverDigitalInterface dst = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.NORTH);
        PacketBuffer perBuf = new PacketBuffer(Unpooled.buffer());
        perBuf.writeLong(10L);
        perBuf.writeLong(20L);
        dst.readCustomData(GregtechDataCodes.UPDATE_ENERGY_PER, perBuf);
        dst.readInitialSyncData(init);

        PacketBuffer check = new PacketBuffer(Unpooled.buffer());
        dst.writeInitialSyncData(check);
        check.readEnumValue(CoverDigitalInterface.MODE.class);
        check.readEnumValue(EnumFacing.class);
        check.readInt();
        check.readVarInt();
        check.readVarInt();
        check.readVarInt();
        check.readVarInt();
        check.readVarInt();
        check.readLong();
        check.readLong();
        assertEquals(0, check.readInt());
        init.release();
        perBuf.release();
        check.release();
    }

    @Test
    void readItemsPreservesCountAbove127() throws IOException {
        CoverDigitalInterface cover = new CoverDigitalInterface(DEF, serverView(0L), EnumFacing.NORTH);
        ItemStack big = new ItemStack(Items.STICK, 200);
        NBTTagCompound ser = CoverDigitalInterface.fixItemStackSer(big);
        assertEquals(200, ser.getInteger("count"));
        PacketBuffer itemBuf = new PacketBuffer(Unpooled.buffer());
        itemBuf.writeVarInt(256);
        itemBuf.writeVarInt(1);
        itemBuf.writeVarInt(1);
        itemBuf.writeVarInt(0);
        itemBuf.writeCompoundTag(ser);
        cover.readCustomData(GregtechDataCodes.UPDATE_ITEM, itemBuf);

        PacketBuffer out = new PacketBuffer(Unpooled.buffer());
        cover.writeInitialSyncData(out);
        out.readEnumValue(CoverDigitalInterface.MODE.class);
        out.readEnumValue(EnumFacing.class);
        out.readInt();
        out.readVarInt();
        out.readVarInt();
        assertEquals(256, out.readVarInt());
        assertEquals(1, out.readVarInt());
        assertEquals(1, out.readVarInt());
        out.readVarInt();
        assertEquals(200, out.readCompoundTag().getInteger("count"));
        itemBuf.release();
        out.release();
    }

    @Test
    void canAttachReturnsTrueOnlyWhenCapabilityPresent() {
        CoverableView view = serverView(0L);
        CoverDigitalInterface none = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH);
        assertFalse(none.canAttach(view, EnumFacing.NORTH));
        CoverDigitalInterface energyCover = new CoverDigitalInterface(DEF, view, EnumFacing.NORTH) {
            @Override public IEnergyContainer getEnergyCapability() { return mock(IEnergyContainer.class); }
        };
        assertTrue(energyCover.canAttach(view, EnumFacing.NORTH));
    }

    private static CoverableView serverView(long timer) {
        CoverableView view = mock(CoverableView.class);
        when(view.getWorld()).thenReturn(new QueuedUnloadTestWorld(false));
        when(view.getPos()).thenReturn(BlockPos.ORIGIN);
        when(view.getOffsetTimer()).thenReturn(timer);
        return view;
    }
}
