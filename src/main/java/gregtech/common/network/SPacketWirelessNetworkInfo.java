package gregtech.common.network;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import gregtech.api.wireless.ClientWirelessHUD;
import io.netty.buffer.ByteBuf;

import java.math.BigInteger;

public class SPacketWirelessNetworkInfo implements IMessage {
    private BigInteger stored;
    private BigInteger totalInput;
    private BigInteger totalOutput;

    public SPacketWirelessNetworkInfo() {}

    public SPacketWirelessNetworkInfo(BigInteger stored, BigInteger totalInput, BigInteger totalOutput) {
        this.stored = stored;
        this.totalInput = totalInput;
        this.totalOutput = totalOutput;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        stored = WirelessPacketCodecHelper.readBigInteger(buf);
        totalInput = WirelessPacketCodecHelper.readBigInteger(buf);
        totalOutput = WirelessPacketCodecHelper.readBigInteger(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        WirelessPacketCodecHelper.writeBigInteger(buf, stored);
        WirelessPacketCodecHelper.writeBigInteger(buf, totalInput);
        WirelessPacketCodecHelper.writeBigInteger(buf, totalOutput);
    }

    public static class Handler implements IMessageHandler<SPacketWirelessNetworkInfo, IMessage> {

        @Override
        public IMessage onMessage(SPacketWirelessNetworkInfo message, MessageContext ctx) {
            if (ctx.side.isClient()) {
                handleClient(message);
            }
            return null;
        }

        @SideOnly(Side.CLIENT)
        private static void handleClient(SPacketWirelessNetworkInfo message) {
            Minecraft.getMinecraft().addScheduledTask(() ->
                    ClientWirelessHUD.updateInfo(message.stored, message.totalInput, message.totalOutput));
        }
    }
}
