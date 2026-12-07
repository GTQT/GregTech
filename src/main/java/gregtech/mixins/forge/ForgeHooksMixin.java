package gregtech.mixins.forge;

import gregtech.api.util.Mods;
import gregtech.integration.tconstruct.TConstructOffhandHarvestHelper;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.common.ForgeHooks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Extends {@code ForgeHooks.canHarvestBlock} to pass when the TiC off-hand can harvest
 * a block that the GT main-hand cannot.
 */
@Mixin(value = ForgeHooks.class, remap = false)
public class ForgeHooksMixin {

    @Inject(method = "canHarvestBlock(Lnet/minecraft/block/Block;Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;)Z",
            at = @At("RETURN"),
            cancellable = true)
    private static void checkOffHandTool(Block block, EntityPlayer player, IBlockAccess world,
                                         BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) return;
        if (pos == null || !Mods.TinkersConstruct.isModLoaded()) return;

        if (TConstructOffhandHarvestHelper.canOffHandHarvest(player, world, pos)) {
            cir.setReturnValue(true);
        }
    }
}
