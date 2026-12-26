package gregtech.client.utils;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.input.Keyboard;

/**
 * LWJGL key codes used by client-only widgets. Kept in the client package so common code does not reference
 * LWJGL directly.
 */
@SideOnly(Side.CLIENT)
public final class ClientKeyCodes {

    public static final int UP = Keyboard.KEY_UP;
    public static final int DOWN = Keyboard.KEY_DOWN;
    public static final int LEFT = Keyboard.KEY_LEFT;
    public static final int RIGHT = Keyboard.KEY_RIGHT;
    public static final int PAUSE = Keyboard.KEY_P;

    private ClientKeyCodes() {}
}
