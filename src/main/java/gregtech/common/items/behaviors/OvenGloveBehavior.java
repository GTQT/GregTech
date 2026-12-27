package gregtech.common.items.behaviors;

import gregtech.api.GTValues;
import gregtech.api.items.metaitem.stats.IItemBehaviour;
import gregtech.api.items.metaitem.stats.IItemNameProvider;
import gregtech.api.items.metaitem.stats.ISubItemHandler;
import gregtech.api.util.LocalizationUtils;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;

import java.util.List;

/**
 * Durability, tooltip and flavour-name provider for the oven gloves.
 */
public class OvenGloveBehavior implements IItemBehaviour, IItemNameProvider, ISubItemHandler {

    private static final String NBTTAG_DURABILITY = "Durability";
    private static final int MAX_DURABILITY = 1000;

    private static long prevTime = Long.MIN_VALUE;
    private static int curRand = -1;

    @Override
    public String getItemStackDisplayName(ItemStack itemStack, String unlocalizedName) {
        if (FMLCommonHandler.instance().getEffectiveSide() == Side.CLIENT) {
            long curTime = System.currentTimeMillis();
            if (curTime - prevTime > 1000L || curRand == -1) {
                curRand = GTValues.RNG.nextInt(4);
            }
            prevTime = curTime;
            String baseKey = unlocalizedName.substring(0, unlocalizedName.length() - ".name".length());
            return LocalizationUtils.format(baseKey + "_" + curRand + ".name");
        }
        return LocalizationUtils.format(unlocalizedName);
    }

    @Override
    public void addInformation(ItemStack itemStack, List<String> lines) {
        initDurability(itemStack);
        lines.add(LocalizationUtils.format("metaitem.oven_glove.desc.1"));
        lines.add(LocalizationUtils.format("metaitem.oven_glove.desc.2", getDurability(itemStack), MAX_DURABILITY));
        if (getDurability(itemStack) <= 1) {
            lines.add(LocalizationUtils.format("metaitem.oven_glove.desc.broken"));
        }
    }

    @Override
    public String getItemSubType(ItemStack itemStack) {
        return "";
    }

    @Override
    public void getSubItems(ItemStack itemStack, CreativeTabs creativeTab, NonNullList<ItemStack> subItems) {
        ItemStack stack = itemStack.copy();
        initDurability(stack);
        subItems.add(stack);
    }

    @Override
    public void onUpdate(ItemStack itemStack, Entity entity) {
        if (!entity.getEntityWorld().isRemote && itemStack.getTagCompound() == null) {
            initDurability(itemStack);
        }
    }

    public static void initDurability(ItemStack stack) {
        if (stack.getTagCompound() == null) {
            stack.setTagCompound(new NBTTagCompound());
            stack.getTagCompound().setInteger(NBTTAG_DURABILITY, MAX_DURABILITY);
        }
    }

    public static int getDurability(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null ? 0 : tag.getInteger(NBTTAG_DURABILITY);
    }

    public static void damageItem(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        if (tag == null) return;
        int durability = tag.getInteger(NBTTAG_DURABILITY);
        if (durability > 0) {
            tag.setInteger(NBTTAG_DURABILITY, durability - 1);
        }
    }
}
