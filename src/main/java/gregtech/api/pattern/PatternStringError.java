package gregtech.api.pattern;

import net.minecraft.client.resources.I18n;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class PatternStringError extends PatternError {

    public final String translateKey;

    public PatternStringError(String translateKey) {
        this.translateKey = translateKey;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public String getErrorInfo() {
        return I18n.format(translateKey);
    }
}
