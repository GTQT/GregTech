package gregtech.client.renderer.handler.multiblock;

import gregtech.api.GregTechAPI;
import gregtech.common.items.behaviors.MultiblockToolBehavior;
import gregtech.core.network.packets.PacketMultiblockMover;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.input.Keyboard;

import java.util.UUID;

@SideOnly(Side.CLIENT)
public final class MoverRotationKeyHandler {

    private static final KeyBinding ROTATE = new KeyBinding(
            "gregtech.key.multiblock_tool.rotate", Keyboard.KEY_R, "key.categories.gregtech");
    private static boolean initialized;

    private MoverRotationKeyHandler() {}

    public static void init() {
        if (initialized) return;
        ClientRegistry.registerKeyBinding(ROTATE);
        MinecraftForge.EVENT_BUS.register(new MoverRotationKeyHandler());
        initialized = true;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        while (ROTATE.isPressed()) {
            Minecraft minecraft = Minecraft.getMinecraft();
            UUID session = MultiblockMoverPreviewRenderer.getSessionId();
            if (session == null || minecraft.player == null || !isHoldingMover(minecraft)) continue;
            int direction = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT)
                    || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT) ? -1 : 1;
            GregTechAPI.networkHandler.sendToServer(PacketMultiblockMover.Server.rotate(session, direction));
        }
    }

    private static boolean isHoldingMover(Minecraft minecraft) {
        return MultiblockToolBehavior.isActiveMover(minecraft.player.getHeldItemMainhand())
                || MultiblockToolBehavior.isActiveMover(minecraft.player.getHeldItemOffhand());
    }
}
