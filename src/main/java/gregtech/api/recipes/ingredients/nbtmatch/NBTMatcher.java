package gregtech.api.recipes.ingredients.nbtmatch;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagLongArray;
import net.minecraftforge.fluids.FluidStack;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

/**
 * This class is used to match NBT tags. Used to match a MapItemStackNBTIngredient NBT tag to a given NBT tag value.
 */
@SuppressWarnings("unused")
public interface NBTMatcher {

    static boolean hasKey(NBTTagCompound tag, String key, int tagType) {
        if (tag != null) {
            return tag.hasKey(key, tagType);
        }
        return false;
    }

    /**
     * Return true without checking if the NBT actually tags match or exists.
     */
    NBTMatcher ANY = (tag, condition) -> true;

    /**
     * Return true if tag has an entry where the value is less than the condition's value
     */
    NBTMatcher LESS_THAN = (tag, condition) -> {
        if (condition == null || condition.tagType == null) {
            return false;
        }
        if (hasKey(tag, condition.nbtKey, condition.tagType.typeId) &&
                NBTTagType.isNumeric(condition.tagType) && condition.value instanceof Number expected) {
            return tag.getLong(condition.nbtKey) < expected.longValue();
        }
        return false;
    };

    /**
     * Return true if tag has an entry where the value is less than or equal to the condition's value
     */
    NBTMatcher LESS_THAN_OR_EQUAL_TO = (tag, condition) -> {
        if (condition == null || condition.tagType == null) {
            return false;
        }
        if (hasKey(tag, condition.nbtKey, condition.tagType.typeId) &&
                NBTTagType.isNumeric(condition.tagType) && condition.value instanceof Number expected) {
            return tag.getLong(condition.nbtKey) <= expected.longValue();
        }
        return false;
    };

    /**
     * Return true if tag has an entry where the value is greater than the condition's value
     */
    NBTMatcher GREATER_THAN = (tag, condition) -> {
        if (condition == null || condition.tagType == null) {
            return false;
        }
        if (hasKey(tag, condition.nbtKey, condition.tagType.typeId) &&
                NBTTagType.isNumeric(condition.tagType) && condition.value instanceof Number expected) {
            return tag.getLong(condition.nbtKey) > expected.longValue();
        }
        return false;
    };

    /**
     * Return true if tag has an entry where the value is greater than or equal to the condition's value
     */
    NBTMatcher GREATER_THAN_OR_EQUAL_TO = (tag, condition) -> {
        if (condition == null || condition.tagType == null) {
            return false;
        }
        if (hasKey(tag, condition.nbtKey, condition.tagType.typeId) &&
                NBTTagType.isNumeric(condition.tagType) && condition.value instanceof Number expected) {
            return tag.getLong(condition.nbtKey) >= expected.longValue();
        }
        return false;
    };

    /**
     * Return true if tag has an entry where the value is equal to the condition's value
     */
    NBTMatcher EQUAL_TO = (tag, condition) -> {
        if (condition == null || condition.tagType == null) {
            return false;
        }
        if (hasKey(tag, condition.nbtKey, condition.tagType.typeId)) {
            if (NBTTagType.isNumeric(condition.tagType)) {
                return condition.value instanceof Number expected &&
                        tag.getLong(condition.nbtKey) == expected.longValue();
            }
            switch (condition.tagType) {
                case BOOLEAN:
                    return condition.value instanceof Boolean expected &&
                            tag.getBoolean(condition.nbtKey) == expected;
                case BYTE_ARRAY:
                    return condition.value instanceof byte[] expected &&
                            Arrays.equals(tag.getByteArray(condition.nbtKey), expected);
                case STRING:
                    return Objects.equals(tag.getString(condition.nbtKey), condition.value);
                case LIST:
                    if (condition instanceof ListNBTCondition listCondition && listCondition.listTagType != null) {
                        return tag.getTagList(condition.nbtKey, listCondition.listTagType.typeId).tagList
                                .equals(condition.value);
                    }
                    return false;
                case COMPOUND:
                    return tag.getCompoundTag(condition.nbtKey).equals(condition.value);
                case INT_ARRAY:
                    return condition.value instanceof int[] expected &&
                            Arrays.equals(tag.getIntArray(condition.nbtKey), expected);
                case LONG_ARRAY:
                    return condition.value instanceof long[] expected &&
                            Arrays.equals(((NBTTagLongArray) tag.getTag(condition.nbtKey)).data, expected);
            }
        }
        return false;
    };

    /**
     * Return true if tag has an entry where the value is equal to the condition's value.
     * If NBTTagCompound is found, evaluates recursively.
     */
    NBTMatcher RECURSIVE_EQUAL_TO = new NBTMatcher() {

        @Override
        public boolean evaluate(@Nullable NBTTagCompound tag, @Nullable NBTCondition condition) {
            if (condition == null || condition.tagType == null) {
                return false;
            }
            if (NBTMatcher.hasKey(tag, condition.nbtKey, condition.tagType.typeId)) {
                if (NBTTagType.isNumeric(condition.tagType)) {
                    return condition.value instanceof Number expected &&
                            tag.getLong(condition.nbtKey) == expected.longValue();
                }
                switch (condition.tagType) {
                    case BOOLEAN:
                        return condition.value instanceof Boolean expected &&
                                tag.getBoolean(condition.nbtKey) == expected;
                    case BYTE_ARRAY:
                        return condition.value instanceof byte[] expected &&
                                Arrays.equals(tag.getByteArray(condition.nbtKey), expected);
                    case STRING:
                        return Objects.equals(tag.getString(condition.nbtKey), condition.value);
                    case LIST:
                        if (condition instanceof ListNBTCondition listCondition && listCondition.listTagType != null) {
                            return tag.getTagList(condition.nbtKey, listCondition.listTagType.typeId).tagList
                                    .equals(condition.value);
                        }
                        return false;
                    case COMPOUND:
                        if (condition.value instanceof NBTCondition nested) {
                            return evaluate(tag.getCompoundTag(condition.nbtKey), nested);
                        }
                        return tag.getCompoundTag(condition.nbtKey).equals(condition.value);
                    case INT_ARRAY:
                        return condition.value instanceof int[] expected &&
                                Arrays.equals(tag.getIntArray(condition.nbtKey), expected);
                    case LONG_ARRAY:
                        return condition.value instanceof long[] expected &&
                                Arrays.equals(((NBTTagLongArray) tag.getTag(condition.nbtKey)).data, expected);
                }
            }
            return false;
        }
    };

    /**
     * Return true if NBT isn't present or the value matches with the default value in the tag.
     */
    NBTMatcher NOT_PRESENT_OR_DEFAULT = (tag, condition) -> {
        if (tag == null || condition == null || condition.tagType == null) {
            return true;
        }
        if (NBTTagType.isNumeric(condition.tagType)) {
            return tag.getLong(condition.nbtKey) == 0;
        }
        switch (condition.tagType) {
            case BOOLEAN:
                return !tag.getBoolean(condition.nbtKey);
            case BYTE_ARRAY:
                return tag.getByteArray(condition.nbtKey).length == 0;
            case STRING:
                return tag.getString(condition.nbtKey).isEmpty();
            case LIST:
                if (condition instanceof ListNBTCondition listCondition && listCondition.listTagType != null) {
                    return tag.getTagList(condition.nbtKey, listCondition.listTagType.typeId).isEmpty();
                }
                return false;
            case COMPOUND:
                return tag.getCompoundTag(condition.nbtKey).isEmpty();
            case INT_ARRAY:
                return tag.getIntArray(condition.nbtKey).length == 0;
            case LONG_ARRAY: {
                NBTBase base = tag.getTag(condition.nbtKey);
                return !(base instanceof NBTTagLongArray longArray) || longArray.data.length == 0;
            }
        }
        return false;
    };

    /**
     * Return true if NBT isn't present or is the provided key is present
     */
    NBTMatcher NOT_PRESENT_OR_HAS_KEY = (tag, condition) -> {
        if (tag == null || condition == null || condition.tagType == null) {
            return true;
        }

        return hasKey(tag, condition.nbtKey, condition.tagType.typeId);
    };

    boolean evaluate(@Nullable NBTTagCompound nbtTagCompound, @Nullable NBTCondition nbtCondition);

    default boolean evaluate(@NotNull ItemStack stack, @Nullable NBTCondition nbtCondition) {
        return evaluate(stack.getTagCompound(), nbtCondition);
    }

    default boolean evaluate(@NotNull FluidStack stack, @Nullable NBTCondition nbtCondition) {
        return evaluate(stack.tag, nbtCondition);
    }
}
