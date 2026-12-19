package gregtech.common.items.behaviors;

import gregtech.api.items.metaitem.MetaItem;
import gregtech.api.items.metaitem.stats.IItemDurabilityManager;
import gregtech.api.items.metaitem.stats.IItemMaxStackSizeProvider;
import gregtech.api.unification.material.Material;
import gregtech.api.unification.material.properties.PropertyKey;
import gregtech.api.unification.material.properties.RotorProperty;

import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class TurbineRotorBehavior extends AbstractMaterialPartBehavior implements IItemMaxStackSizeProvider {

    // TODO rework rotor stats once material stats are also reworked
    @Override
    public int getPartMaxDurability(ItemStack itemStack) {
        Material material = getPartMaterial(itemStack);
        RotorProperty property = material.getProperty(PropertyKey.ROTOR);
        return property == null ? -1 : ItemBehaviorMath.rotorMaxDurability(property.getDurability());
    }

    public static int getRotorEfficiency(ItemStack stack) {
        Material material = getPartMaterial(stack);
        RotorProperty property = material.getProperty(PropertyKey.ROTOR);
        return property == null ? -1 : ItemBehaviorMath.rotorEfficiency(property.getSpeed());
    }

    public int getRotorDurabilityPercent(ItemStack itemStack) {
        return ItemBehaviorMath.rotorDurabilityPercent(getPartDamage(itemStack), getPartMaxDurability(itemStack));
    }

    public void applyRotorDamage(ItemStack itemStack, int damageApplied) {
        int rotorDurability = getPartMaxDurability(itemStack);
        int currentDamage = getPartDamage(itemStack);
        if (ItemBehaviorMath.isDamageExhausted(currentDamage, damageApplied, rotorDurability)) {
            itemStack.shrink(1);
        } else {
            setPartDamage(itemStack, ItemBehaviorMath.applyPartDamage(currentDamage, damageApplied, rotorDurability));
        }
    }

    public static int getRotorPower(ItemStack stack) {
        Material material = getPartMaterial(stack);
        RotorProperty property = material.getProperty(PropertyKey.ROTOR);
        return property == null ? -1 : ItemBehaviorMath.rotorPower(property.getDamage());
    }

    @Override
    public int getMaxStackSize(ItemStack itemStack, int defaultValue) {
        return 1;
    }

    @Override
    public void addInformation(ItemStack stack, List<String> lines) {
        super.addInformation(stack, lines);
        lines.add(I18n.format("metaitem.tool.tooltip.rotor.efficiency", getRotorEfficiency(stack)));
        lines.add(I18n.format("metaitem.tool.tooltip.rotor.power", getRotorPower(stack)));
    }

    @Nullable
    public static TurbineRotorBehavior getInstanceFor(@NotNull ItemStack itemStack) {
        if (!(itemStack.getItem() instanceof MetaItem)) return null;

        MetaItem<?>.MetaValueItem valueItem = ((MetaItem<?>) itemStack.getItem()).getItem(itemStack);
        if (valueItem == null) return null;

        IItemDurabilityManager durabilityManager = valueItem.getDurabilityManager();
        if (!(durabilityManager instanceof TurbineRotorBehavior)) return null;

        return (TurbineRotorBehavior) durabilityManager;
    }
}
