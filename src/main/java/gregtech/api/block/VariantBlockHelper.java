package gregtech.api.block;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.IStringSerializable;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.Collection;
import java.util.function.Function;

/**
 * Pure Java 8 helper for {@link VariantBlock} variant discovery, metadata mapping, and harvest-level assignment
 * with zero static initialization.
 */
public final class VariantBlockHelper {

    @FunctionalInterface
    public interface HarvestLevelSetter {

        void setHarvestLevel(String toolClass, int level, IBlockState state);
    }

    private VariantBlockHelper() {}

    public static int resolveVariantMetaIndex(int meta, int variantCount) {
        if (variantCount <= 0) {
            throw new IllegalArgumentException("variantCount must be positive: " + variantCount);
        }
        return Math.floorMod(meta, variantCount);
    }

    @Nullable
    public static Class<?> findInnerVariantEnum(@NotNull Class<?> blockClass) {
        for (Class<?> innerClazz : blockClass.getClasses()) {
            Object[] enums = innerClazz.getEnumConstants();
            if (enums != null && enums.length > 0 && enums[0] instanceof IStringSerializable) {
                return innerClazz;
            }
        }
        return null;
    }

    @NotNull
    @SuppressWarnings("unchecked")
    public static <T, R> Class<T> resolveActualTypeParameter(@NotNull Class<? extends R> thisClass,
                                                             @NotNull Class<R> declaringClass) {
        Type type = thisClass.getGenericSuperclass();
        while (!(type instanceof ParameterizedType) || ((ParameterizedType) type).getRawType() != declaringClass) {
            if (type == null) {
                throw new IllegalArgumentException(
                        thisClass.getName() + " does not parameterize " + declaringClass.getName());
            }
            if (type instanceof ParameterizedType) {
                type = ((Class<?>) ((ParameterizedType) type).getRawType()).getGenericSuperclass();
            } else {
                type = ((Class<?>) type).getGenericSuperclass();
            }
        }
        Type arg = ((ParameterizedType) type).getActualTypeArguments()[0];
        if (!(arg instanceof Class<?>)) {
            throw new ClassCastException(String.format("cannot cast %s to a class!", arg));
        }
        return (Class<T>) arg;
    }

    @NotNull
    @SuppressWarnings("unchecked")
    public static <T extends IStringSerializable & Comparable<T>, R> Collection<T> resolveVariantEnumConstants(
            @NotNull Class<? extends R> blockClass, @NotNull Class<R> declaringClass) {
        Class<T> enumClass = (Class<T>) findInnerVariantEnum(blockClass);
        if (enumClass == null) {
            enumClass = resolveActualTypeParameter(blockClass, declaringClass);
        }
        T[] constants = enumClass.getEnumConstants();
        if (constants == null || constants.length == 0) {
            throw new IllegalArgumentException("Variant class has no enum constants: " + enumClass.getName());
        }
        return Arrays.asList(constants);
    }

    public static <T> void applyHarvestLevels(@NotNull T[] values,
                                              @NotNull Function<T, IBlockState> stateLookup,
                                              @NotNull HarvestLevelSetter setter) {
        for (int i = 0; i < values.length; i++) {
            T value = values[i];
            if (value instanceof IStateHarvestLevel) {
                IStateHarvestLevel stateHarvestLevel = (IStateHarvestLevel) value;
                IBlockState state = stateLookup.apply(value);
                setter.setHarvestLevel(stateHarvestLevel.getHarvestTool(state),
                        stateHarvestLevel.getHarvestLevel(state), state);
            }
        }
    }
}
