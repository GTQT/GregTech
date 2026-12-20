package gregtech.api.util;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StackPersistenceAndNetworkTest {

    @BeforeAll
    static void init() {
        Bootstrap.register();
    }

    @Test
    void largeStackHandlerPreservesMultiplesOf256AndGuardsEmptySingleton() {
        LargeStackSizeItemStackHandler src = new LargeStackSizeItemStackHandler(3);
        src.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 256));
        src.setStackInSlot(1, new ItemStack(Items.GOLD_INGOT, 512));
        src.setStackInSlot(2, new ItemStack(Items.COAL, 1000));
        NBTTagCompound tag = src.serializeNBT();
        LargeStackSizeItemStackHandler dst = new LargeStackSizeItemStackHandler(3);
        dst.deserializeNBT(tag);
        assertEquals(256, dst.getStackInSlot(0).getCount());
        assertEquals(512, dst.getStackInSlot(1).getCount());
        assertEquals(1000, dst.getStackInSlot(2).getCount());
        assertTrue(ItemStack.EMPTY.isEmpty());
        tag.getCompoundTag("BigStackSize").setInteger("99", 500);
        tag.getCompoundTag("BigStackSize").setInteger("0", -1);
        LargeStackSizeItemStackHandler emptySlot = new LargeStackSizeItemStackHandler(1);
        tag.removeTag("Items");
        emptySlot.deserializeNBT(tag);
        assertTrue(ItemStack.EMPTY.isEmpty());
        assertTrue(emptySlot.getStackInSlot(0).isEmpty());
    }

    @Test
    void largeStackHandlerHandlesNormalCountsAndInvalidBigStackKeys() {
        LargeStackSizeItemStackHandler normal = new LargeStackSizeItemStackHandler(2);
        normal.setStackInSlot(0, new ItemStack(Items.IRON_INGOT, 10));
        NBTTagCompound normalTag = normal.serializeNBT();
        normal.deserializeNBT(normalTag);
        assertEquals(10, normal.getStackInSlot(0).getCount());
        normalTag.setTag("BigStackSize", new NBTTagCompound());
        normalTag.getCompoundTag("BigStackSize").setInteger("-1", 200);
        normalTag.getCompoundTag("BigStackSize").setInteger("0", 0);
        normalTag.getCompoundTag("BigStackSize").setInteger("2", 200);
        normal.deserializeNBT(normalTag);
        assertEquals(10, normal.getStackInSlot(0).getCount());
        LargeStackSizeItemStackHandler mixed = new LargeStackSizeItemStackHandler(2);
        mixed.setStackInSlot(1, new ItemStack(Items.COAL, 128));
        assertEquals(128, mixed.serializeNBT().getCompoundTag("BigStackSize").getInteger("1"));
    }

    @Test
    void networkUtilRoundTripsNullFluidStackWithoutCorruptingStream() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        NetworkUtil.writeFluidStack(buf, null);
        buf.writeInt(0xCAFEBABE);
        NetworkUtil.writeFluidStack(buf, new FluidStack(FluidRegistry.WATER, 321));
        assertNull(NetworkUtil.readFluidStack(buf));
        assertEquals(0xCAFEBABE, buf.readInt());
        FluidStack read = NetworkUtil.readFluidStack(buf);
        assertEquals(FluidRegistry.WATER, read.getFluid());
        assertEquals(321, read.amount);
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void networkUtilHandlesFluidItemStackAndMalformedCompoundTag() {
        PacketBuffer buf = new PacketBuffer(Unpooled.buffer());
        NetworkUtil.writeFluid(buf, null);
        NetworkUtil.writeFluid(buf, FluidRegistry.LAVA);
        NetworkUtil.writeItemStack(buf, new ItemStack(Items.DIAMOND, 7));
        assertNull(NetworkUtil.readFluid(buf));
        assertEquals(FluidRegistry.LAVA, NetworkUtil.readFluid(buf));
        assertEquals(7, NetworkUtil.readItemStack(buf).getCount());
        PacketBuffer bad = new PacketBuffer(Unpooled.buffer()) {
            @Override
            public NBTTagCompound readCompoundTag() throws java.io.IOException {
                throw new java.io.IOException("corrupt nbt");
            }

            @Override
            public ItemStack readItemStack() throws java.io.IOException {
                throw new java.io.IOException("corrupt item");
            }
        };
        bad.writeBoolean(true);
        assertNull(NetworkUtil.readFluidStack(bad));
        assertTrue(NetworkUtil.readItemStack(bad).isEmpty());
    }

    @Test
    void fluidStackHelperPreservesStreamAlignmentForNullValidAndUnregistered() {
        ByteBuf buf = Unpooled.buffer();
        FluidStackHelper.writeToBuf(buf, null);
        buf.writeInt(11);
        FluidStackHelper.writeToBuf(buf, new FluidStack(FluidRegistry.WATER, 456));
        buf.writeInt(22);
        PacketBuffer unregistered = new PacketBuffer(buf);
        NBTTagCompound ghost = new NBTTagCompound();
        ghost.setString("FluidName", "no_such_mod:ghost_fluid");
        ghost.setInteger("Amount", 77);
        unregistered.writeCompoundTag(ghost);
        unregistered.writeInt(77);
        buf.writeInt(33);
        assertNull(FluidStackHelper.readFromBuf(buf));
        assertEquals(11, buf.readInt());
        FluidStack water = FluidStackHelper.readFromBuf(buf);
        assertEquals(456, water.amount);
        assertEquals(22, buf.readInt());
        assertNull(FluidStackHelper.readFromBuf(buf));
        assertEquals(33, buf.readInt());
        assertEquals(0, buf.readableBytes());
    }
}
