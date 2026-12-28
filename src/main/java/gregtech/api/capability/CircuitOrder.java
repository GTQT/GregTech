package gregtech.api.capability;

import gregtech.api.recipes.ingredients.IntCircuitIngredient;
import gregtech.api.util.GTUtility;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A complete delivery. Quantities already include the requested batch multiplier. */
public final class CircuitOrder {

    private final CircuitIntent intent;
    private final List<ItemStack> items;
    private final List<FluidStack> fluids;

    public CircuitOrder(CircuitIntent intent, List<ItemStack> items, List<FluidStack> fluids) {
        this.intent = Objects.requireNonNull(intent);
        this.items = copyItems(items);
        this.fluids = copyFluids(fluids);
    }

    public CircuitIntent getIntent() {
        return intent;
    }

    public List<ItemStack> copyItems() {
        return copyItems(items);
    }

    public List<FluidStack> copyFluids() {
        return copyFluids(fluids);
    }

    public boolean hasRemaining(IItemHandler inventory, IMultipleTankHandler tanks) {
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack actual = inventory.getStackInSlot(i);
            if (actual.isEmpty()) continue;
            for (ItemStack item : items) {
                if (ItemHandlerHelper.canItemStacksStack(item, actual)) return true;
            }
        }
        for (int i = 0; i < tanks.getTanks(); i++) {
            if (containsFluid(tanks.getTankAt(i).getFluid())) return true;
        }
        return false;
    }

    public boolean containsFluid(FluidStack actual) {
        if (actual == null || actual.amount <= 0) return false;
        for (FluidStack fluid : fluids) {
            if (fluid.isFluidEqual(actual)) return true;
        }
        return false;
    }

    public NBTTagCompound serializeNBT() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger("Config", intent.getConfiguration());
        NBTTagList itemTags = new NBTTagList();
        for (ItemStack item : items) itemTags.appendTag(GTUtility.writeItemStackWithIntCount(item));
        tag.setTag("Items", itemTags);
        NBTTagList fluidTags = new NBTTagList();
        for (FluidStack fluid : fluids) fluidTags.appendTag(fluid.writeToNBT(new NBTTagCompound()));
        tag.setTag("Fluids", fluidTags);
        return tag;
    }

    public static @Nullable CircuitOrder fromNBT(NBTTagCompound tag) {
        if (!tag.hasKey("Config", Constants.NBT.TAG_INT)) return null;
        int config = tag.getInteger("Config");
        if (config < CircuitIntent.CLEAR.getConfiguration() || config > IntCircuitIngredient.CIRCUIT_MAX) return null;
        if (!(tag.getTag("Items") instanceof NBTTagList itemTags) ||
                !(tag.getTag("Fluids") instanceof NBTTagList fluidTags) ||
                !validList(itemTags) || !validList(fluidTags) || itemTags.isEmpty() && fluidTags.isEmpty()) return null;
        CircuitIntent intent = config == CircuitIntent.CLEAR.getConfiguration() ? CircuitIntent.CLEAR :
                CircuitIntent.set(config);
        List<ItemStack> items = new ArrayList<>(itemTags.tagCount());
        List<FluidStack> fluids = new ArrayList<>(fluidTags.tagCount());
        for (int n = 0; n < itemTags.tagCount(); n++) {
            ItemStack item = GTUtility.readItemStackWithIntCount(itemTags.getCompoundTagAt(n));
            if (item.isEmpty() || IntCircuitIngredient.isIntegratedCircuit(item)) return null;
            items.add(item);
        }
        for (int n = 0; n < fluidTags.tagCount(); n++) {
            FluidStack fluid = FluidStack.loadFluidStackFromNBT(fluidTags.getCompoundTagAt(n));
            if (fluid == null || fluid.amount <= 0) return null;
            fluids.add(fluid);
        }
        return new CircuitOrder(intent, items, fluids);
    }

    private static boolean validList(NBTTagList tags) {
        return tags.isEmpty() || tags.getTagType() == Constants.NBT.TAG_COMPOUND;
    }

    private static List<ItemStack> copyItems(List<ItemStack> source) {
        List<ItemStack> copy = new ArrayList<>(source.size());
        for (ItemStack stack : source) copy.add(stack == null ? ItemStack.EMPTY : stack.copy());
        return copy;
    }

    private static List<FluidStack> copyFluids(List<FluidStack> source) {
        List<FluidStack> copy = new ArrayList<>(source.size());
        for (FluidStack stack : source) copy.add(stack == null ? null : stack.copy());
        return copy;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof CircuitOrder other) || intent != other.intent ||
                items.size() != other.items.size() || fluids.size() != other.fluids.size()) return false;
        for (int n = 0; n < items.size(); n++) {
            if (!ItemStack.areItemStacksEqual(items.get(n), other.items.get(n))) return false;
        }
        for (int n = 0; n < fluids.size(); n++) {
            FluidStack stack = fluids.get(n);
            FluidStack right = other.fluids.get(n);
            if (stack == null ? right != null : right == null || !stack.isFluidStackIdentical(right)) return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        int hash = intent.hashCode();
        for (ItemStack item : items) {
            hash = 31 * hash + Objects.hash(item.getItem(), item.getItemDamage(), item.getCount(),
                    item.getTagCompound());
        }
        for (FluidStack fluid : fluids) {
            hash = 31 * hash + (fluid == null ? 0 : Objects.hash(fluid.getFluid(), fluid.amount, fluid.tag));
        }
        return hash;
    }
}
