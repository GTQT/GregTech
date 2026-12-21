package gregtech.core.network.packets;

import gregtech.api.network.IPacket;
import gregtech.api.network.IServerExecutor;
import gregtech.api.util.input.KeyBind;

import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;

import org.jetbrains.annotations.NotNull;

import java.util.List;

public class PacketKeysPressed implements IPacket, IServerExecutor {

    private List<KeyBind> clientKeysUpdated;
    private int[] serverKeysUpdated;
    private boolean[] serverKeysPressed;
    private boolean[] serverKeysDown;

    @SuppressWarnings("unused")
    public PacketKeysPressed() {}

    public PacketKeysPressed(@NotNull List<KeyBind> clientKeysUpdated) {
        this.clientKeysUpdated = clientKeysUpdated;
    }

    @Override
    public void encode(@NotNull PacketBuffer buf) {
        buf.writeVarInt(clientKeysUpdated.size());
        for (KeyBind keyBind : clientKeysUpdated) {
            KeysPressedCodecHelper.writeKeyEntry(buf, keyBind.ordinal(), keyBind.isPressed(), keyBind.isKeyDown());
        }
    }

    @Override
    public void decode(@NotNull PacketBuffer buf) {
        KeysPressedCodecHelper.DecodedKeys decoded = KeysPressedCodecHelper.decodeKeyEntries(buf,
                KeyBind.VALUES.length);
        this.serverKeysUpdated = decoded.keys;
        this.serverKeysPressed = decoded.pressed;
        this.serverKeysDown = decoded.down;
    }

    @Override
    public void executeServer(NetHandlerPlayServer handler) {
        if (serverKeysUpdated == null) {
            throw new IllegalStateException("PacketKeysPressed called executeServer() before decode()");
        }

        for (int i = 0; i < serverKeysUpdated.length; i++) {
            // 使用 serverKeysUpdated[i] 获取正确的 KeyBind 枚举索引
            KeyBind.VALUES[serverKeysUpdated[i]].updateServerState(
                    handler.player,
                    serverKeysPressed[i],
                    serverKeysDown[i]
            );
        }
    }
}
