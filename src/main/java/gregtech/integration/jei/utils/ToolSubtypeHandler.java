package gregtech.integration.jei.utils;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.items.toolitem.ToolHelper;
import gregtech.api.unification.material.Material;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.common.util.Constants;

import mezz.jei.api.ISubtypeRegistry.ISubtypeInterpreter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Strictly read-only JEI subtype interpreter for GregTech tools.
 * Distinguishes tool stacks solely by normalized material registry ID while ignoring durability,
 * electric charge, enchantments, and transient crafting tags.
 */
public class ToolSubtypeHandler implements ISubtypeInterpreter {

    @NotNull
    @Override
    public String apply(@NotNull ItemStack itemStack) {
        if (itemStack.isEmpty()) {
            return ISubtypeInterpreter.NONE;
        }
        NBTTagCompound tag = itemStack.getTagCompound();
        if (tag == null || !tag.hasKey(ToolHelper.TOOL_TAG_KEY, Constants.NBT.TAG_COMPOUND)) {
            return ISubtypeInterpreter.NONE;
        }
        NBTTagCompound toolTag = tag.getCompoundTag(ToolHelper.TOOL_TAG_KEY);
        if (!toolTag.hasKey(ToolHelper.MATERIAL_KEY, Constants.NBT.TAG_STRING)) {
            return ISubtypeInterpreter.NONE;
        }
        return normalizeMaterialKey(toolTag.getString(ToolHelper.MATERIAL_KEY));
    }

    @NotNull
    static String normalizeMaterialKey(@Nullable String rawMaterial) {
        if (rawMaterial == null || rawMaterial.isEmpty()) {
            return ISubtypeInterpreter.NONE;
        }
        if (GregTechAPI.materialManager != null) {
            Material material = GregTechAPI.materialManager.getMaterial(rawMaterial);
            if (material != null) {
                return material.getRegistryName();
            }
        }
        int colonIndex = rawMaterial.indexOf(':');
        if (colonIndex == rawMaterial.length() - 1) {
            return ISubtypeInterpreter.NONE;
        }
        if (colonIndex < 0) {
            return GTValues.MODID + ":" + rawMaterial;
        }
        if (colonIndex == 0) {
            return GTValues.MODID + rawMaterial;
        }
        return rawMaterial;
    }
}
