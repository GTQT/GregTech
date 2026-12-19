package gregtech.common.items.behaviors.trolley;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

public final class TrolleyData {

    public static final String STORED_MACHINE = "StoredMachine";
    public static final String REGISTRY_NAME = "RegistryName";
    public static final String BLOCK_STATE = "BlockState";
    public static final String BLOCK_ENTITY_NBT = "BlockEntityNBT";
    public static final String DISPLAY_KEY = "DisplayKey";

    private TrolleyData() {
    }

    public static NBTTagCompound getStored(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root == null || !root.hasKey(STORED_MACHINE, Constants.NBT.TAG_COMPOUND)) {
            return null;
        }
        return root.getCompoundTag(STORED_MACHINE);
    }

    public static boolean hasMachine(ItemStack stack) {
        return getStored(stack) != null;
    }

    public static ResourceLocation getRegistryName(ItemStack stack) {
        return parseRegistryName(getStored(stack));
    }

    static ResourceLocation parseRegistryName(NBTTagCompound stored) {
        if (stored == null || !stored.hasKey(REGISTRY_NAME, Constants.NBT.TAG_STRING)) {
            return null;
        }
        String raw = stored.getString(REGISTRY_NAME);
        int colon = raw.indexOf(':');
        if (colon <= 0 || colon == raw.length() - 1) {
            return null;
        }
        return new ResourceLocation(raw);
    }

    static NBTTagCompound getBlockStateTag(NBTTagCompound stored) {
        if (stored == null) {
            return null;
        }
        if (stored.hasKey(BLOCK_STATE, Constants.NBT.TAG_COMPOUND)) {
            NBTTagCompound stateTag = stored.getCompoundTag(BLOCK_STATE);
            return stateTag.hasKey("Name", Constants.NBT.TAG_STRING) ? stateTag : null;
        }
        // Legacy format wrote NBTUtil.writeBlockState fields directly onto the StoredMachine compound.
        return stored.hasKey("Name", Constants.NBT.TAG_STRING) ? stored : null;
    }

    public static String getDisplayKey(ItemStack stack) {
        NBTTagCompound stored = getStored(stack);
        if (stored == null || !stored.hasKey(DISPLAY_KEY, Constants.NBT.TAG_STRING)) {
            return null;
        }
        String key = stored.getString(DISPLAY_KEY);
        return key.isEmpty() ? null : key;
    }

    public static NBTTagCompound getBlockEntityNbt(ItemStack stack) {
        NBTTagCompound stored = getStored(stack);
        if (stored == null || !stored.hasKey(BLOCK_ENTITY_NBT, Constants.NBT.TAG_COMPOUND)) {
            return null;
        }
        return stored.getCompoundTag(BLOCK_ENTITY_NBT);
    }

    public static void store(ItemStack stack, NBTTagCompound stored) {
        if (stack == null || stack.isEmpty() || stored == null) {
            return;
        }
        NBTTagCompound root = stack.getTagCompound();
        if (root == null) {
            root = new NBTTagCompound();
            stack.setTagCompound(root);
        }
        root.setTag(STORED_MACHINE, stored.copy());
    }

    public static void clear(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTagCompound()) {
            return;
        }
        NBTTagCompound root = stack.getTagCompound();
        root.removeTag(STORED_MACHINE);
        if (root.isEmpty()) {
            stack.setTagCompound(null);
        }
    }
}
