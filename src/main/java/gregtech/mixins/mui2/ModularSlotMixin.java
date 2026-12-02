package gregtech.mixins.mui2;

import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.SlotItemHandler;

import com.cleanroommc.modularui.value.sync.ItemSlotSH;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Normalizes in-place depleted item references ({@code count <= 0} but not {@link ItemStack#EMPTY})
 * when {@link ModularSlot#putStack(ItemStack)} writes an empty stack back after {@code splitStack(1)}.
 */
@Mixin(ModularSlot.class)
public abstract class ModularSlotMixin extends SlotItemHandler {

    @Shadow(remap = false)
    private ItemSlotSH syncHandler;

    private ModularSlotMixin(IItemHandler itemHandler, int index, int xPosition, int yPosition) {
        super(itemHandler, index, xPosition, yPosition);
    }

    @Inject(method = "putStack", at = @At("HEAD"), cancellable = true)
    private void gregtech$normalizeDepletedEmptyStack(ItemStack stack, CallbackInfo ci) {
        if ((stack == null || stack.isEmpty()) && this.getStack() != ItemStack.EMPTY &&
                this.getItemHandler() instanceof IItemHandlerModifiable modifiable) {
            modifiable.setStackInSlot(this.getSlotIndex(), ItemStack.EMPTY);
            this.onSlotChanged();
            if (this.syncHandler != null) {
                this.syncHandler.checkUpdate();
            }
            ci.cancel();
        }
    }
}
