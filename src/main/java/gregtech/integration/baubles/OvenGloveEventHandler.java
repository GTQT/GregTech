package gregtech.integration.baubles;

import gregtech.api.GTValues;
import gregtech.api.damagesources.DamageSources.DamageSourceHotItem;
import gregtech.api.damagesources.DamageSources.DamageSourceItemTemperature;
import gregtech.common.items.MetaItems;
import gregtech.common.items.behaviors.OvenGloveBehavior;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.world.EnumDifficulty;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import baubles.api.BaublesApi;
import baubles.api.cap.IBaublesItemHandler;

public final class OvenGloveEventHandler {

    private OvenGloveEventHandler() {}

    @SubscribeEvent
    public static void onLivingAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof EntityPlayer player)) return;
        if (!(event.getSource() instanceof DamageSourceItemTemperature temperatureSource)) return;

        // Keep the original behaviour: hot items never hurt players in peaceful mode.
        if (temperatureSource instanceof DamageSourceHotItem &&
                player.world.getDifficulty() == EnumDifficulty.PEACEFUL) {
            event.setCanceled(true);
            return;
        }

        IBaublesItemHandler baubles = BaublesApi.getBaublesHandler(player);
        if (baubles == null) return;

        ItemStack glove = null;
        for (int i = 0; i < baubles.getSlots(); i++) {
            ItemStack stack = baubles.getStackInSlot(i);
            if (MetaItems.OVEN_GLOVE.isItemEqual(stack)) {
                glove = stack;
                break;
            }
        }

        if (glove == null) return;
        if (OvenGloveBehavior.getDurability(glove) <= 1) return;

        event.setCanceled(true);
        if (GTValues.RNG.nextInt(10) == 1) {
            OvenGloveBehavior.damageItem(glove);
        }
    }
}
