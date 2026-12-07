package gregtech.client.gui;

import gregtech.client.renderer.handler.BlockPosHighlightRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;

/**
 * Client-only entry point for highlighting a quantum storage controller in world and closing the active GUI.
 */
@SideOnly(Side.CLIENT)
public final class QuantumStorageClientHelper {

    private QuantumStorageClientHelper() {}

    public static void highlightController(@NotNull BlockPos controllerPos, long durationMs, long blinkMs) {
        BlockPosHighlightRenderer.renderBlockBoxHighLight(controllerPos, durationMs, blinkMs);
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (player != null) {
            player.closeScreen();
        }
    }
}
