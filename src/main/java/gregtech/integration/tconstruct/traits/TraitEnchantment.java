package gregtech.integration.tconstruct.traits;

import gregtech.api.util.LocalizationUtils;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.nbt.NBTTagCompound;

import slimeknights.tconstruct.library.traits.AbstractTrait;

/**
 * A generic TiC trait that bakes a vanilla enchantment into the tool's NBT.
 *
 * <p>
 * Instances are created dynamically from a GT material's {@code ToolProperty} enchantment map and cached in
 * {@link GregtechTraits}. If the same enchantment is already present at a higher level it is left unchanged; if it is
 * present at a lower level the level is upgraded.
 */
public class TraitEnchantment extends AbstractTrait {

    private final Enchantment enchantment;
    private final int level;

    public TraitEnchantment(String identifier, int color, Enchantment enchantment, int level) {
        super(identifier, color);
        this.enchantment = enchantment;
        this.level = level;
    }

    @Override
    public String getLocalizedName() {
        return enchantment.getTranslatedName(level);
    }

    @Override
    public String getLocalizedDesc() {
        // §o%s§r\n<desc> — the %s is replaced with the enchantment name (italic, material-colored)
        return LocalizationUtils.format("gregtech.trait.ench.desc", enchantment.getTranslatedName(level));
    }

    @Override
    public void applyEffect(NBTTagCompound rootCompound, NBTTagCompound modifierTag) {
        super.applyEffect(rootCompound, modifierTag);

        int enchId = Enchantment.getEnchantmentID(enchantment);
        TraitMathHelper.applyEnchantmentToNbt(rootCompound, enchId, level);
    }
}
