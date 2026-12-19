package gregtech.common.items.battery;

import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import com.google.common.math.LongMath;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The four battery slots of a battery case.
 * <p>
 * The contents are stored in the plain NBT tag of the owning battery case stack (key {@link #NBT_KEY}) instead of in
 * Forge's capability data, because {@code Item#getNBTShareTag} of 1.12.2 only returns {@code stack.getTagCompound()}
 * and {@link gregtech.api.items.metaitem.MetaItem} does not override it: anything living in {@code ForgeCaps} is lost
 * whenever a stack travels over the share tag path, e.g. after toggling the discharge mode. With the contents in the
 * plain tag they are carried by every path (share tag, {@code ItemStack#writeToNBT} and {@code ItemStack#copy}).
 * <p>
 * Note that the batteries themselves are charged and discharged in place, which does not call
 * {@link #onContentsChanged(int)}, so {@link BatteryCaseEnergyStorage} persists the contents explicitly.
 */
public class BatteryCaseInventory extends ItemStackHandler {

    public static final int SIZE = 4;

    /** NBT key holding the contents inside the battery case stack. */
    public static final String NBT_KEY = "BatteryCaseInv";

    /** The battery case stack the contents belong to; the NBT is always read through it, never cached. */
    private final ItemStack owner;
    private final List<NBTTagCompound> overflowEntries = new ArrayList<>();
    private int persistedSize = SIZE;
    private NBTTagCompound loadedTag;

    public BatteryCaseInventory(ItemStack owner) {
        super(SIZE);
        this.owner = owner;
        NBTTagCompound tag = owner.getTagCompound();
        this.loadedTag = tag;
        loadFromTag(tag);
    }

    void ensureLoaded() {
        NBTTagCompound current = owner.getTagCompound();
        if (current == loadedTag) {
            return;
        }
        loadedTag = current;
        loadFromTag(current);
    }

    private void loadFromTag(@Nullable NBTTagCompound tag) {
        if (tag != null && tag.hasKey(NBT_KEY, Constants.NBT.TAG_COMPOUND)) {
            decodeNbt(tag.getCompoundTag(NBT_KEY));
        } else {
            decodeNbt(null);
        }
    }

    private void decodeNbt(@Nullable NBTTagCompound nbt) {
        setSize(SIZE);
        overflowEntries.clear();
        persistedSize = SIZE;
        if (nbt != null) {
            int declaredSize = nbt.getInteger("Size");
            if (declaredSize > SIZE) {
                persistedSize = declaredSize;
            }
            NBTTagList tagList = nbt.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < tagList.tagCount(); i++) {
                NBTTagCompound itemTags = tagList.getCompoundTagAt(i);
                int slot = itemTags.getInteger("Slot");
                if (slot >= 0 && slot < SIZE) {
                    stacks.set(slot, new ItemStack(itemTags));
                } else {
                    overflowEntries.add(itemTags.copy());
                    if (slot >= SIZE) {
                        int requiredSize = slot == Integer.MAX_VALUE ? Integer.MAX_VALUE : slot + 1;
                        persistedSize = Math.max(persistedSize, requiredSize);
                    }
                }
            }
            onLoad();
        }
    }

    @Override
    public void deserializeNBT(NBTTagCompound nbt) {
        this.loadedTag = owner.getTagCompound();
        decodeNbt(nbt);
    }

    /**
     * Writes the contents back into the battery case stack. The tag is looked up again on every call so that replacing
     * the whole {@link NBTTagCompound} instance from the outside cannot lose the contents.
     */
    public void save() {
        ensureLoaded();
        NBTTagCompound tag = owner.getTagCompound();
        if (tag == null) {
            tag = new NBTTagCompound();
            owner.setTagCompound(tag);
        }
        this.loadedTag = tag;
        tag.setTag(NBT_KEY, serializeNBT());
    }

    @Override
    protected void onContentsChanged(int slot) {
        save();
    }

    @Override
    public int getSlots() {
        ensureLoaded();
        return super.getSlots();
    }

    @NotNull
    @Override
    public ItemStack getStackInSlot(int slot) {
        ensureLoaded();
        return super.getStackInSlot(slot);
    }

    @NotNull
    @Override
    public ItemStack insertItem(int slot, @NotNull ItemStack stack, boolean simulate) {
        ensureLoaded();
        return super.insertItem(slot, stack, simulate);
    }

    @NotNull
    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ensureLoaded();
        return super.extractItem(slot, amount, simulate);
    }

    @Override
    public void setStackInSlot(int slot, @NotNull ItemStack stack) {
        ensureLoaded();
        super.setStackInSlot(slot, stack);
    }

    @Override
    public int getSlotLimit(int slot) {
        ensureLoaded();
        return super.getSlotLimit(slot);
    }

    @Override
    public NBTTagCompound serializeNBT() {
        ensureLoaded();
        NBTTagList nbtTagList = new NBTTagList();
        for (int i = 0; i < stacks.size(); i++) {
            if (!stacks.get(i).isEmpty()) {
                NBTTagCompound itemTag = new NBTTagCompound();
                itemTag.setInteger("Slot", i);
                stacks.get(i).writeToNBT(itemTag);
                nbtTagList.appendTag(itemTag);
            }
        }
        for (NBTTagCompound overflow : overflowEntries) {
            nbtTagList.appendTag(overflow.copy());
        }
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("Items", nbtTagList);
        nbt.setInteger("Size", overflowEntries.isEmpty() ? SIZE : persistedSize);
        return nbt;
    }

    /** @return the voltage tier of the batteries inside, or {@code -1} when the case is empty. */
    public int getTier() {
        ensureLoaded();
        for (int i = 0; i < getSlots(); i++) {
            IElectricItem item = getBattery(getStackInSlot(i));
            if (item != null) {
                return item.getTier();
            }
        }
        return -1;
    }

    /** @return the summed charge of the four slots. */
    public long getTotalCharge() {
        ensureLoaded();
        long total = 0L;
        for (int i = 0; i < getSlots(); i++) {
            IElectricItem item = getBattery(getStackInSlot(i));
            if (item != null) {
                long charge = item.getCharge();
                if (charge > 0L) {
                    total = LongMath.saturatedAdd(total, charge);
                }
            }
        }
        return total;
    }

    /** @return the summed capacity of the four slots. */
    public long getTotalMaxCharge() {
        ensureLoaded();
        long total = 0L;
        for (int i = 0; i < getSlots(); i++) {
            IElectricItem item = getBattery(getStackInSlot(i));
            if (item != null) {
                long maxCharge = item.getMaxCharge();
                if (maxCharge > 0L) {
                    total = LongMath.saturatedAdd(total, maxCharge);
                }
            }
        }
        return total;
    }

    /** @return the number of occupied slots. */
    public int getBatteryCount() {
        ensureLoaded();
        int count = 0;
        for (int i = 0; i < getSlots(); i++) {
            if (!getStackInSlot(i).isEmpty()) {
                count++;
            }
        }
        return count;
    }

    /**
     * @return the battery capability of the given stack, requiring it to be able to provide its charge externally so
     *         that chargeable tools are not mistaken for batteries
     */
    @Nullable
    public static IElectricItem getBattery(@NotNull ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        IElectricItem item = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (item == null || !item.canProvideChargeExternally()) {
            return null;
        }
        return item;
    }

    @Override
    public boolean isItemValid(int slot, @NotNull ItemStack stack) {
        ensureLoaded();
        // Nesting a battery case inside another one would be self referencing nonsense, so refuse it.
        if (stack.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null) instanceof BatteryCaseInventory) {
            return false;
        }
        IElectricItem candidate = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        if (candidate == null || !candidate.canProvideChargeExternally()) {
            return false;
        }
        int tier = getTier();
        return tier < 0 || tier == candidate.getTier();
    }
}
