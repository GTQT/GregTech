package gregtech.mixins.minecraft;

import gregtech.api.util.Mods;
import gregtech.integration.tconstruct.TConstructOffhandHarvestHelper;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Extends {@code EntityPlayer.canHarvestBlock} to pass when the TiC off-hand can harvest
 * a block that the GT main-hand cannot.
 */
@Mixin(EntityPlayer.class)
public abstract class EntityPlayerMixin {

    @Inject(
            method = "canHarvestBlock(Lnet/minecraft/block/state/IBlockState;)Z",
            at = @At("RETURN"),
            cancellable = true)
    private void checkOffHandForHarvest(IBlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) return;
        if (!Mods.TinkersConstruct.isModLoaded()) return;

        EntityPlayer player = (EntityPlayer) (Object) this;
        if (TConstructOffhandHarvestHelper.canOffHandHarvest(player, state)) {
            cir.setReturnValue(true);
        }
    }
}
