package gregtech.api.recipes.ingredients.nbtmatch;

import gregtech.api.util.GTLog;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

/**
 * This class is used to check if a NBT tag matches a condition, not necessarily matching the original item tag
 */
public class NBTCondition {

    public static final NBTCondition ANY = new NBTCondition(); // Special-case

    public static NBTCondition create(NBTTagType tagType, String nbtKey, Object value) {
        if (tagType == NBTTagType.LIST) {
            throw new IllegalArgumentException("Use ListNBTCondition::create instead of NBTCondition::create");
        }
        return new NBTCondition(tagType, nbtKey, value);
    }

    @Nullable
    public final NBTTagType tagType;
    public final String nbtKey;
    public final Object value;

    private NBTCondition() {
        this.tagType = null;
        this.nbtKey = null;
        this.value = null;
    }

    @SuppressWarnings("NullableProblems")
    protected NBTCondition(NBTTagType tagType, String nbtKey, Object value) {
        this.tagType = tagType;
        this.nbtKey = nbtKey;
        this.value = value;
        if (tagType == null || nbtKey == null || value == null) {
            GTLog.logger.error("NBTCondition must not have null parameters.", new Throwable());
        }
    }

    @Override
    public String toString() {
        return nbtKey + ": " + value;
    }

    @Override
    public int hashCode() {
        int hash = Objects.hashCode(tagType);
        hash = 31 * hash + Objects.hashCode(nbtKey);
        hash = 31 * hash + valueHashCode(value);
        return hash;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }
        NBTCondition o = (NBTCondition) obj;
        return this.tagType == o.tagType &&
                Objects.equals(this.nbtKey, o.nbtKey) &&
                Objects.deepEquals(this.value, o.value);
    }

    protected static int valueHashCode(@Nullable Object value) {
        if (value == null) return 0;
        if (value instanceof byte[] bytes) return Arrays.hashCode(bytes);
        if (value instanceof int[] ints) return Arrays.hashCode(ints);
        if (value instanceof long[] longs) return Arrays.hashCode(longs);
        if (value instanceof Object[] objects) return Arrays.deepHashCode(objects);
        return value.hashCode();
    }
}
