package gregtech.api.damagesources;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class DamageSources {

    private static final DamageSource EXPLOSION = new DamageSource("explosion").setExplosion();
    private static final DamageSource HEAT = new DamageSource("heat").setFireDamage();
    private static final DamageSource FROST = new DamageSource("frost");
    private static final DamageSource CHEMICAL = new DamageSource("chemical").setDamageBypassesArmor();
    private static final DamageSource ELECTRIC = new DamageSource("electric");
    private static final DamageSource RADIATION = new DamageSource("radiation").setDamageBypassesArmor();
    private static final DamageSource TURBINE = new DamageSource("turbine");

    public static DamageSource getExplodingDamage() {
        return EXPLOSION;
    }

    public static DamageSource getHeatDamage() {
        return HEAT;
    }

    public static DamageSource getFrostDamage() {
        return FROST;
    }

    public static DamageSource getChemicalDamage() {
        return CHEMICAL;
    }

    public static DamageSource getElectricDamage() {
        return ELECTRIC;
    }

    public static DamageSource getRadioactiveDamage() {
        return RADIATION;
    }

    public static DamageSource getTurbineDamage() {
        return TURBINE;
    }

    public static DamageSource getHotItemDamage(@Nullable ItemStack damagingStack) {
        return new DamageSourceHotItem(damagingStack);
    }

    public static DamageSource getColdItemDamage(@Nullable ItemStack damagingStack) {
        return new DamageSourceColdItem(damagingStack);
    }

    public static DamageSource getPlayerDamage(@Nullable EntityPlayer source) {
        ItemStack stack = source != null ? source.getHeldItemMainhand() : ItemStack.EMPTY;
        return DamageSourceHelper.createEntityDamageSource("player", source, stack);
    }

    public static DamageSource getMobDamage(@Nullable EntityLivingBase source) {
        ItemStack stack = source != null ? source.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND) : ItemStack.EMPTY;
        return DamageSourceHelper.createEntityDamageSource("mob", source, stack);
    }

    /**
     * Temperature damage caused by carrying an item. The damaging stack is kept so
     * protection items can tell which held item caused the damage.
     */
    public static class DamageSourceItemTemperature extends DamageSource {
        private final ItemStack damagingStack;

        protected DamageSourceItemTemperature(@NotNull String damageType, @Nullable ItemStack damagingStack) {
            super(damageType);
            this.damagingStack = damagingStack;
        }

        @Nullable
        public ItemStack getDamagingStack() {
            return damagingStack;
        }
    }

    public static class DamageSourceHotItem extends DamageSourceItemTemperature {

        public DamageSourceHotItem(@Nullable ItemStack damagingStack) {
            super("heat", damagingStack);
            setFireDamage();
        }
    }

    public static class DamageSourceColdItem extends DamageSourceItemTemperature {

        public DamageSourceColdItem(@Nullable ItemStack damagingStack) {
            super("frost", damagingStack);
        }
    }
}
