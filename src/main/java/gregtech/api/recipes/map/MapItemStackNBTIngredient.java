package gregtech.api.recipes.map;

import gregtech.api.recipes.ingredients.GTRecipeInput;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;

public class MapItemStackNBTIngredient extends MapItemStackIngredient {

    private final boolean isLookup;

    public MapItemStackNBTIngredient(ItemStack stack, int meta, NBTTagCompound tag) {
        super(stack, meta, tag);
        this.isLookup = true;
    }

    public MapItemStackNBTIngredient(ItemStack s, GTRecipeInput gtRecipeInput) {
        super(s, s.getMetadata(), null);
        this.gtRecipeInput = gtRecipeInput;
        this.isLookup = false;
    }

    @NotNull
    public static List<AbstractMapIngredient> from(@NotNull GTRecipeInput r) {
        ObjectArrayList<AbstractMapIngredient> list = new ObjectArrayList<>();
        for (ItemStack s : r.getInputStacks()) {
            list.add(new MapItemStackNBTIngredient(s, r));
        }
        return list;
    }

    @Override
    protected int hash() {
        int hash = 31 * stack.getItem().hashCode() + meta;
        hash = 31 * hash + (isLookup ? 1 : 0);
        if (isLookup) {
            return 31 * hash + Objects.hashCode(tag);
        }
        if (gtRecipeInput != null) {
            hash = 31 * hash + Objects.hashCode(gtRecipeInput.getNBTMatcher());
            hash = 31 * hash + Objects.hashCode(gtRecipeInput.getNBTMatchingCondition());
        }
        return hash;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof MapItemStackNBTIngredient other) || this.objClass != other.objClass) {
            return false;
        }
        if (this.isLookup != other.isLookup || this.stack.getItem() != other.stack.getItem() ||
                this.meta != other.meta) {
            return false;
        }
        if (this.isLookup) {
            return Objects.equals(this.tag, other.tag);
        }
        if (this.gtRecipeInput == other.gtRecipeInput) {
            return true;
        }
        return this.gtRecipeInput != null && other.gtRecipeInput != null &&
                this.gtRecipeInput.equalIgnoreAmount(other.gtRecipeInput);
    }

    @Override
    public int specialBucketHashCode() {
        return 31 * stack.getItem().hashCode() + meta;
    }

    @Override
    public boolean sameSpecialBucket(@NotNull AbstractMapIngredient other) {
        MapItemStackNBTIngredient o = (MapItemStackNBTIngredient) other;
        return this.stack.getItem() == o.stack.getItem() && this.meta == o.meta;
    }

    @Override
    public boolean matchesLookup(@NotNull AbstractMapIngredient lookup) {
        if (!this.isLookup && this.gtRecipeInput != null &&
                lookup instanceof MapItemStackNBTIngredient other && other.isLookup) {
            return this.stack.getItem() == other.stack.getItem() &&
                    this.meta == other.meta &&
                    this.gtRecipeInput.acceptsStack(other.stack);
        }
        return false;
    }

    @Override
    public String toString() {
        return "MapItemStackNBTIngredient{" + "item=" + stack.getItem().getRegistryName() + "}" + "{meta=" + meta + "}";
    }

    @Override
    public boolean isSpecialIngredient() {
        return true;
    }
}
