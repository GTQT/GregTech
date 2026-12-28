package gregtech.api.util;

import net.minecraft.client.gui.GuiPageButtonList.GuiResponder;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

/**
 * This class exists to avoid java always trying to load client classes when loading
 * {@link gregtech.api.gui.widgets.TextFieldWidget}.
 * Do not remove
 */
@SideOnly(Side.CLIENT)
@Deprecated
public class MCGuiUtil {

    public static GuiResponder createTextFieldResponder(Consumer<String> onChanged) {
        return new GuiResponder() {

            @Override
            public void setEntryValue(int id, boolean value) {}

            @Override
            public void setEntryValue(int id, float value) {}

            @Override
            public void setEntryValue(int id, @NotNull String value) {
                onChanged.accept(value);
            }
        };
    }
}
