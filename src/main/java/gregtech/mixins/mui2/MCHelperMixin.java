package gregtech.mixins.mui2;

import gregtech.api.util.TooltipFormattingHelper;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import com.cleanroommc.modularui.api.MCHelper;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = MCHelper.class, remap = false)
public class MCHelperMixin {

    @ModifyReturnValue(method = "getItemToolTip", at = @At(value = "RETURN"))
    private static List<String> deduplicateModName(List<String> original, ItemStack stack) {
        if (original == null || original.size() <= 2 || stack == null || stack.isEmpty()) return original;

        String modId = stack.getItem().getCreatorModId(stack);
        if (modId == null) return original;
        ModContainer modContainer = Loader.instance().getIndexedModList().get(modId);
        if (modContainer != null) {
            TooltipFormattingHelper.deduplicateTrailingModName(original, modContainer.getName());
        }
        return original;
    }
}
