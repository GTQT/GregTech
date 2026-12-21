package gregtech.integration.chisel;

import gregtech.common.blocks.StoneVariantBlock.StoneVariant;

import net.minecraft.item.EnumDyeColor;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

final class ChiselVariationHelper {

    private ChiselVariationHelper() {}

    @NotNull
    static String lampImcGroupName(@NotNull EnumDyeColor color) {
        return "gt_lamp_" + color.getName().toLowerCase(Locale.ROOT);
    }

    static boolean shouldIncludeStoneVariant(@Nullable StoneVariant variant, boolean enableCobbles) {
        if (variant == null) {
            return false;
        }
        return enableCobbles || (variant != StoneVariant.COBBLE && variant != StoneVariant.COBBLE_MOSSY);
    }

    @NotNull
    static NBTTagCompound buildVariationTag(@NotNull String group, @NotNull ResourceLocation blockRegistryName,
                                            int meta) {
        if (group.isEmpty()) {
            throw new IllegalArgumentException("Chisel group name must not be empty");
        }
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("group", group);
        tag.setString("block", blockRegistryName.toString());
        tag.setInteger("meta", meta);
        return tag;
    }
}
