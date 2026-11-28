package gregtech.api.recipes.map;

import gregtech.api.recipes.ingredients.nbtmatch.NBTCondition;
import gregtech.api.recipes.ingredients.nbtmatch.NBTMatcher;

import net.minecraft.nbt.NBTTagCompound;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

public class MapOreDictNBTIngredient extends MapOreDictIngredient {

    @Nullable
    protected NBTCondition condition = null;
    @Nullable
    protected NBTMatcher matcher = null;
    @Nullable
    protected NBTTagCompound nbtTagCompound = null;
    private final boolean isLookup;

    public MapOreDictNBTIngredient(int ore, @Nullable NBTMatcher matcher, @Nullable NBTCondition condition) {
        super(ore);
        this.matcher = matcher;
        this.condition = condition;
        this.isLookup = false;
    }

    public MapOreDictNBTIngredient(int ore, @Nullable NBTTagCompound nbtTagCompound) {
        super(ore);
        this.nbtTagCompound = nbtTagCompound;
        this.isLookup = true;
    }

    @Override
    protected int hash() {
        int hash = 31 * ore + (isLookup ? 1 : 0);
        if (isLookup) {
            return 31 * hash + Objects.hashCode(nbtTagCompound);
        }
        hash = 31 * hash + Objects.hashCode(matcher);
        return 31 * hash + Objects.hashCode(condition);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!super.equals(obj)) {
            return false;
        }
        MapOreDictNBTIngredient other = (MapOreDictNBTIngredient) obj;
        if (this.isLookup != other.isLookup) {
            return false;
        }
        if (this.isLookup) {
            return Objects.equals(this.nbtTagCompound, other.nbtTagCompound);
        }
        return Objects.equals(this.matcher, other.matcher) &&
                Objects.equals(this.condition, other.condition);
    }

    @Override
    public int specialBucketHashCode() {
        return ore;
    }

    @Override
    public boolean sameSpecialBucket(@NotNull AbstractMapIngredient other) {
        return this.ore == ((MapOreDictNBTIngredient) other).ore;
    }

    @Override
    public boolean matchesLookup(@NotNull AbstractMapIngredient lookup) {
        if (!this.isLookup && this.matcher != null &&
                lookup instanceof MapOreDictNBTIngredient other && other.isLookup) {
            return this.ore == other.ore && this.matcher.evaluate(other.nbtTagCompound, this.condition);
        }
        return false;
    }

    @Override
    public boolean isSpecialIngredient() {
        return true;
    }
}
