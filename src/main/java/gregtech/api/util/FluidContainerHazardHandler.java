package gregtech.api.util;

import gregtech.api.damagesources.DamageSources;
import gregtech.api.fluids.FluidConstants;
import gregtech.api.fluids.FluidState;
import gregtech.api.fluids.GTFluid;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

/**
 * Applies hot/cold damage from fluid containers carried in the player inventory,
 * using the same six-second cadence as GT5U item temperature effects.
 */
public final class FluidContainerHazardHandler {

    private static final int DAMAGE_INTERVAL = 120;
    private static final float HOT_FLUID_DAMAGE = 3.0F;
    private static final float PLASMA_DAMAGE = 6.0F;
    private static final float COLD_FLUID_DAMAGE = 3.0F;

    private FluidContainerHazardHandler() {}

    public static void onPlayerTick(EntityPlayer player) {
        if (player.isCreative() || player.isSpectator()) return;
        if (player.world.isRemote) return;
        if (player.ticksExisted % DAMAGE_INTERVAL != 0) return;

        for (ItemStack stack : player.inventory.mainInventory) {
            applyFluidHazard(player, stack);
        }
        for (ItemStack stack : player.inventory.offHandInventory) {
            applyFluidHazard(player, stack);
        }
        for (ItemStack stack : player.inventory.armorInventory) {
            applyFluidHazard(player, stack);
        }
    }

    private static void applyFluidHazard(EntityPlayer player, ItemStack stack) {
        FluidStack fluid = FluidUtil.getFluidContained(stack);
        if (fluid == null) return;

        int temperature = fluid.getFluid().getTemperature(fluid);
        if (temperature > FluidConstants.HOT_FLUID_THRESHOLD) {
            float damage = fluid.getFluid() instanceof GTFluid gtFluid &&
                    gtFluid.getState() == FluidState.PLASMA ? PLASMA_DAMAGE : HOT_FLUID_DAMAGE;
            Hazard.HEAT.applyTo(player, damage, DamageSources.getHotItemDamage(stack));
        } else if (temperature < FluidConstants.CRYOGENIC_FLUID_THRESHOLD) {
            Hazard.FROST.applyTo(player, coldFluidDamage(fluid), DamageSources.getColdItemDamage(stack));
        }
    }

    private static float coldFluidDamage(FluidStack fluid) {
        if (fluid.getFluid() instanceof GTFluid.GTMaterialFluid materialFluid) {
            Material material = materialFluid.getMaterial();
            if (material.hasProperty(PropertyKey.COLD)) {
                float damage = material.getProperty(PropertyKey.COLD).getHazardDamage();
                if (damage > 0f) return damage;
            }
        }
        return COLD_FLUID_DAMAGE;
    }
}
