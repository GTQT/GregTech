package gregtech.client.utils;

import gregtech.api.util.AdvancedProspectionData;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreenBook;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ClientBookHelper {

    private ClientBookHelper() {}

    public static void openBook(ItemStack stack) {
        EntityPlayer player = Minecraft.getMinecraft().player;
        if (player != null) {
            Minecraft.getMinecraft().displayGuiScreen(new GuiScreenBook(player, stack, false));
        }
    }

    public static void openProspectionBook(ItemStack stack) {
        openBook(AdvancedProspectionData.createLocalizedDisplayCopy(stack, I18n::format));
    }
}
