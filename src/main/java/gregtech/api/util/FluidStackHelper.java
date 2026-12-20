package gregtech.api.util;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fluids.FluidStack;

import io.netty.buffer.ByteBuf;

import java.io.IOException;

public class FluidStackHelper {

    public static FluidStack readFromBuf(ByteBuf dataIn) {
        PacketBuffer buf = new PacketBuffer(dataIn);
        try {
            NBTTagCompound nbt = buf.readCompoundTag();
            if (nbt == null) {
                return null;
            }
            int amount = buf.readInt();
            FluidStack fluidStack = FluidStack.loadFluidStackFromNBT(nbt);
            if (fluidStack != null) {
                fluidStack.amount = amount;
            }
            return fluidStack;
        } catch (IOException e) {
            GTLog.logger.error("Cannot read fluid stack info from buffer!", e);
            return null;
        }
    }

    public static void writeToBuf(ByteBuf dataOut, FluidStack fluidStack) {
        PacketBuffer buf = new PacketBuffer(dataOut);
        if (fluidStack == null) {
            buf.writeCompoundTag(null);
            return;
        }
        NBTTagCompound nbt = new NBTTagCompound();
        fluidStack.writeToNBT(nbt);
        buf.writeCompoundTag(nbt);
        buf.writeInt(fluidStack.amount);
    }
}
