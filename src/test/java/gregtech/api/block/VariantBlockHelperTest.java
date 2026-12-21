package gregtech.api.block;

import gregtech.api.items.toolitem.ToolClasses;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.IStringSerializable;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantBlockHelperTest {

    private enum ExternalVariant implements IStringSerializable {
        ONE("one"),
        TWO("two");

        private final String name;

        ExternalVariant(String name) {
            this.name = name;
        }

        @Override
        public @NotNull String getName() {
            return name;
        }
    }

    private enum HarvestVariant implements IStringSerializable, IStateHarvestLevel {
        LOW("low", ToolClasses.PICKAXE, 1),
        HIGH("high", ToolClasses.WRENCH, 4);

        private final String name;
        private final String tool;
        private final int level;

        HarvestVariant(String name, String tool, int level) {
            this.name = name;
            this.tool = tool;
            this.level = level;
        }

        @Override
        public @NotNull String getName() {
            return name;
        }

        @Override
        public int getHarvestLevel(IBlockState state) {
            return level;
        }

        @Override
        public String getHarvestTool(IBlockState state) {
            return tool;
        }
    }

    private static class BaseHolder<T> {}
    private static class MidHolder<T> extends BaseHolder<T> {}
    private static class ConcreteExternalHolder extends MidHolder<ExternalVariant> {}
    private static class DirectExternalHolder extends BaseHolder<ExternalVariant> {}
    private static class IntermediateConcreteHolder extends DirectExternalHolder {}
    private static class NonEnumTypeHolder extends BaseHolder<String> {}
    private static class EmptyInnerOnlyHolder { public enum Empty {} }
    private static class NonSerializableInnerOnlyHolder { public enum Plain { A } }
    private static class NonEnumInnerOnlyHolder { public static class NotAnEnum {} }
    private enum EmptySerializableEnum implements IStringSerializable {
        ;
        @Override public @NotNull String getName() { return ""; }
    }
    private static class EmptyEnumTypeHolder extends BaseHolder<EmptySerializableEnum> {}
    private static class InnerEnumHolder extends BaseHolder<ExternalVariant> {
        public enum RealInnerVariant implements IStringSerializable {
            FIRST("first"), SECOND("second");
            private final String name;
            RealInnerVariant(String name) { this.name = name; }
            @Override public @NotNull String getName() { return name; }
        }
    }

    @Property
    void resolveVariantMetaIndexAlwaysReturnsNonNegativeInBoundsIndex(
            @ForAll int meta, @ForAll @IntRange(min = 1, max = 16) int variantCount) {
        int index = VariantBlockHelper.resolveVariantMetaIndex(meta, variantCount);

        assertTrue(index >= 0 && index < variantCount);
        if (meta >= 0) {
            assertEquals(meta % variantCount, index);
        }
        assertEquals(Math.floorMod(meta, variantCount), index);
    }

    @Test
    void resolveVariantMetaIndexRejectsNonPositiveCountAndWrapsNegatives() {
        assertThrows(IllegalArgumentException.class, () -> VariantBlockHelper.resolveVariantMetaIndex(0, 0));
        assertThrows(IllegalArgumentException.class, () -> VariantBlockHelper.resolveVariantMetaIndex(0, -3));
        assertEquals(0, VariantBlockHelper.resolveVariantMetaIndex(0, 1));
        assertEquals(0, VariantBlockHelper.resolveVariantMetaIndex(0, 4));
        assertEquals(3, VariantBlockHelper.resolveVariantMetaIndex(7, 4));
        assertEquals(3, VariantBlockHelper.resolveVariantMetaIndex(-1, 4));
        assertEquals(0, VariantBlockHelper.resolveVariantMetaIndex(Integer.MIN_VALUE, 4));
    }

    @Test
    void findInnerVariantEnumSkipsEmptyNonEnumAndNonSerializableClasses() {
        assertNull(VariantBlockHelper.findInnerVariantEnum(EmptyInnerOnlyHolder.class));
        assertNull(VariantBlockHelper.findInnerVariantEnum(NonSerializableInnerOnlyHolder.class));
        assertNull(VariantBlockHelper.findInnerVariantEnum(NonEnumInnerOnlyHolder.class));
        assertNull(VariantBlockHelper.findInnerVariantEnum(DirectExternalHolder.class));
        assertSame(InnerEnumHolder.RealInnerVariant.class,
                VariantBlockHelper.findInnerVariantEnum(InnerEnumHolder.class));

        Collection<InnerEnumHolder.RealInnerVariant> values = VariantBlockHelper.resolveVariantEnumConstants(
                InnerEnumHolder.class, BaseHolder.class);
        assertEquals(Arrays.asList(InnerEnumHolder.RealInnerVariant.FIRST, InnerEnumHolder.RealInnerVariant.SECOND),
                values);
    }

    @Test
    void resolveActualTypeParameterWalksHierarchyAndFailsFastOnInvalidTypes() {
        assertSame(ExternalVariant.class,
                VariantBlockHelper.resolveActualTypeParameter(DirectExternalHolder.class, BaseHolder.class));
        assertSame(ExternalVariant.class,
                VariantBlockHelper.resolveActualTypeParameter(IntermediateConcreteHolder.class, BaseHolder.class));
        assertEquals(Arrays.asList(ExternalVariant.ONE, ExternalVariant.TWO),
                VariantBlockHelper.resolveVariantEnumConstants(DirectExternalHolder.class, BaseHolder.class));
        assertThrows(ClassCastException.class,
                () -> VariantBlockHelper.resolveActualTypeParameter(MidHolder.class, BaseHolder.class));
        assertThrows(ClassCastException.class,
                () -> VariantBlockHelper.resolveActualTypeParameter(ConcreteExternalHolder.class, BaseHolder.class));
        assertThrows(IllegalArgumentException.class,
                () -> VariantBlockHelper.resolveActualTypeParameter(BaseHolder.class, BaseHolder.class));
        assertThrows(IllegalArgumentException.class,
                () -> VariantBlockHelper.resolveVariantEnumConstants(NonEnumTypeHolder.class, BaseHolder.class));
        assertThrows(IllegalArgumentException.class,
                () -> VariantBlockHelper.resolveVariantEnumConstants(EmptyEnumTypeHolder.class, BaseHolder.class));
    }

    @Test
    void applyHarvestLevelsUsesEachVariantOwnToolAndLevelInsteadOfFirst() {
        IBlockState lowState = Mockito.mock(IBlockState.class);
        IBlockState highState = Mockito.mock(IBlockState.class);
        Map<Object, IBlockState> states = new HashMap<>();
        states.put(HarvestVariant.LOW, lowState);
        states.put(HarvestVariant.HIGH, highState);
        List<String> recorded = new ArrayList<>();

        VariantBlockHelper.applyHarvestLevels(
                new Object[] { HarvestVariant.LOW, ExternalVariant.ONE, HarvestVariant.HIGH },
                states::get,
                (tool, level, state) -> recorded.add(tool + ":" + level + ":" + (state == highState)));

        assertEquals(Arrays.asList("pickaxe:1:false", "wrench:4:true"), recorded);
    }
}
