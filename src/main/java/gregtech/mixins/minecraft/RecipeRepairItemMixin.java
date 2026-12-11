package gregtech.mixins.minecraft;

import gregtech.api.items.toolitem.IGTTool;
import gregtech.api.items.toolitem.ItemGTToolbelt;
import gregtech.api.items.toolitem.ToolHelper;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.RecipeRepairItem;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.ForgeEventFactory;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(RecipeRepairItem.class)
public class RecipeRepairItemMixin {

    @ModifyReturnValue(method = "matches", at = @At(value = "RETURN", ordinal = 1))
    private boolean gregtech$matches(boolean matched, @Local List<ItemStack> list) {
        if (!matched) return false; // list size is not two

        ItemStack firstStack = list.get(0);
        ItemStack secondStack = list.get(1);

        if (!(firstStack.getItem() instanceof IGTTool) && !(secondStack.getItem() instanceof IGTTool)) {
            return true;
        }
        return IGTTool.canRepairGTTools(firstStack, secondStack);
    }

    @Unique
    private static boolean gregtech$isElectricTool(ItemStack stack) {
        return stack.getItem() instanceof IGTTool tool && tool.isElectric();
    }

    // defensive: matches() already rejects electric tools, but getCraftingResult() may be queried directly
    @Inject(method = "getCraftingResult(Lnet/minecraft/inventory/InventoryCrafting;)Lnet/minecraft/item/ItemStack;",
            at = @At(value = "INVOKE_ASSIGN",
                     target = "Ljava/util/List;get(I)Ljava/lang/Object;",
                     ordinal = 0),
            cancellable = true)
    private void gregtech$rejectElectricTools(InventoryCrafting inv, CallbackInfoReturnable<ItemStack> cir,
                                              @Local(ordinal = 0) ItemStack itemstack,
                                              @Local(ordinal = 1) ItemStack itemstack1) {
        if (gregtech$isElectricTool(itemstack) || gregtech$isElectricTool(itemstack1)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    @ModifyReturnValue(method = "getCraftingResult", at = @At(value = "RETURN", ordinal = 1))
    private ItemStack gregtech$repairTools(ItemStack originalResult, InventoryCrafting inv,
                                           @Local(ordinal = 3) int i1,
                                           @Local(ordinal = 0) ItemStack itemstack2,
                                           @Local(ordinal = 1) ItemStack itemstack3) {
        if (itemstack2.getItem() instanceof IGTTool first && itemstack3.getItem() instanceof IGTTool) {
            if (!IGTTool.canRepairGTTools(itemstack2, itemstack3)) {
                return ItemStack.EMPTY;
            }
            ItemStack output = first.get(first.getToolMaterial(itemstack2));
            NBTTagCompound outputTag = ToolHelper.getToolTag(output);
            outputTag.setInteger(ToolHelper.DURABILITY_KEY, i1);
            return output;
        }

        return originalResult;
    }

    @WrapOperation(method = "getRemainingItems",
                   at = @At(value = "INVOKE",
                            target = "Lnet/minecraftforge/common/ForgeHooks;getContainerItem(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/ItemStack;",
                            remap = false))
    private ItemStack gregtech$consumeToolsOnRepair(ItemStack itemstack, Operation<ItemStack> original) {
        if (itemstack.getItem() instanceof IGTTool && !(itemstack.getItem() instanceof ItemGTToolbelt)) {
            // consume the tool instead of keeping it, firing the destroy event for e.g. enchantment refunds
            EntityPlayer craftingPlayer = ForgeHooks.getCraftingPlayer();
            if (craftingPlayer != null) {
                ForgeEventFactory.onPlayerDestroyItem(craftingPlayer, itemstack, null);
            }
            return ItemStack.EMPTY;
        }
        return original.call(itemstack);
    }
}
