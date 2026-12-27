package gregtech.mixins.minecraft;

import gregtech.api.util.PostUhvVisibility;

import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@SideOnly(Side.CLIENT)
@Mixin(GuiContainerCreative.class)
public abstract class GuiContainerCreativeMixin {

    @Unique
    private static final String GREGTECH_SCROLL_TO =
            "Lnet/minecraft/client/gui/inventory/GuiContainerCreative$ContainerCreative;scrollTo(F)V";

    @Inject(method = "setCurrentCreativeTab", at = @At(value = "INVOKE", target = GREGTECH_SCROLL_TO))
    private void gregtech$filterTab(CreativeTabs tab, CallbackInfo ci) {
        if (tab == CreativeTabs.HOTBAR || tab == CreativeTabs.INVENTORY || tab.hasSearchBar()) return;
        gregtech$filterDisplay();
    }

    @Inject(method = "updateCreativeSearch", at = @At(value = "INVOKE", target = GREGTECH_SCROLL_TO))
    private void gregtech$filterSearch(CallbackInfo ci) {
        gregtech$filterDisplay();
    }

    @Unique
    private void gregtech$filterDisplay() {
        if (!PostUhvVisibility.isPostUhvHidden()) return;
        GuiContainerCreative gui = (GuiContainerCreative) (Object) this;
        // Both SEARCH and ordinary tab enumeration also feed recipe construction.
        ((GuiContainerCreative.ContainerCreative) gui.inventorySlots).itemList.removeIf(PostUhvVisibility::isStackHidden);
    }
}
