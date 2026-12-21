package gregtech.api.block;

import net.minecraft.util.IStringSerializable;

import com.google.common.base.Optional;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VariantBlockPropertyIntMapTest {

    private enum SampleVariant implements IStringSerializable {
        ALPHA("alpha"),
        BETA("beta"),
        GAMMA("gamma");

        private final String name;

        SampleVariant(String name) {
            this.name = name;
        }

        @Override
        public @NotNull String getName() {
            return name;
        }
    }

    private static final class NamedVariant implements IStringSerializable, Comparable<NamedVariant> {

        private final int id;
        private final String name;

        private NamedVariant(int id, String name) {
            this.id = id;
            this.name = name;
        }

        @Override
        public @NotNull String getName() {
            return name;
        }

        @Override
        public int compareTo(@NotNull NamedVariant other) {
            return Integer.compare(this.id, other.id);
        }
    }

    @Test
    void constructorRejectsEmptyAndOverSixteenVariantsAndAcceptsBoundaries() {
        assertThrows(IllegalArgumentException.class,
                () -> new VariantBlock.PropertyIntMap<>("variant", Collections.<SampleVariant>emptyList()));

        List<NamedVariant> sixteen = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            sixteen.add(new NamedVariant(i, "v" + i));
        }
        VariantBlock.PropertyIntMap<NamedVariant> maxMap = new VariantBlock.PropertyIntMap<>("variant", sixteen);
        assertEquals(16, maxMap.getAllowedValues().size());
        assertEquals(16, maxMap.getValues().length);

        List<NamedVariant> seventeen = new ArrayList<>(sixteen);
        seventeen.add(new NamedVariant(16, "v16"));
        assertThrows(IllegalArgumentException.class,
                () -> new VariantBlock.PropertyIntMap<>("variant", seventeen));
    }

    @Test
    void indexValueAndNameLookupsRoundTripAllVariants() {
        VariantBlock.PropertyIntMap<SampleVariant> prop = new VariantBlock.PropertyIntMap<>(
                "variant", Arrays.asList(SampleVariant.ALPHA, SampleVariant.BETA, SampleVariant.GAMMA));

        assertEquals(3, prop.getAllowedValues().size());
        assertTrue(prop.getAllowedValues().containsAll(Arrays.asList(0, 1, 2)));
        assertArrayEquals(new SampleVariant[] { SampleVariant.ALPHA, SampleVariant.BETA, SampleVariant.GAMMA },
                prop.getValues());
        assertEquals(0, prop.getIndexOf(SampleVariant.ALPHA));
        assertEquals(1, prop.getIndexOf(SampleVariant.BETA));
        assertEquals(2, prop.getIndexOf(SampleVariant.GAMMA));
        assertEquals(SampleVariant.ALPHA, prop.getValue(0));
        assertEquals(SampleVariant.GAMMA, prop.getValue(2));
        assertNull(prop.getValue(3));
        assertEquals("beta", prop.getNameByInt(1));
        assertEquals("gamma", prop.getName(Integer.valueOf(2)));
    }

    @Test
    void parseValueResolvesKnownNamesAndReturnsAbsentForUnknown() {
        VariantBlock.PropertyIntMap<SampleVariant> prop = new VariantBlock.PropertyIntMap<>(
                "variant", Arrays.asList(SampleVariant.ALPHA, SampleVariant.BETA, SampleVariant.GAMMA));

        assertEquals(Optional.of(0), prop.parseValue("alpha"));
        assertEquals(Optional.of(1), prop.parseValue("beta"));
        assertEquals(Optional.of(2), prop.parseValue("gamma"));
        assertFalse(prop.parseValue("delta").isPresent());
        assertFalse(prop.parseValue("").isPresent());
        assertFalse(prop.parseValue("ALPHA").isPresent());
    }

    @Test
    void equalsAndHashCodeCoverSelfNullClassNameAndValues() {
        VariantBlock.PropertyIntMap<SampleVariant> base = new VariantBlock.PropertyIntMap<>(
                "a", Arrays.asList(SampleVariant.ALPHA, SampleVariant.BETA));
        VariantBlock.PropertyIntMap<SampleVariant> same = new VariantBlock.PropertyIntMap<>(
                "a", Arrays.asList(SampleVariant.ALPHA, SampleVariant.BETA));
        VariantBlock.PropertyIntMap<SampleVariant> diffName = new VariantBlock.PropertyIntMap<>(
                "b", Arrays.asList(SampleVariant.ALPHA, SampleVariant.BETA));
        VariantBlock.PropertyIntMap<SampleVariant> diffOrder = new VariantBlock.PropertyIntMap<>(
                "a", Arrays.asList(SampleVariant.BETA, SampleVariant.ALPHA));

        assertTrue(base.equals(base));
        assertFalse(base.equals(null));
        assertFalse(base.equals("a"));
        assertEquals(base, same);
        assertEquals(base.hashCode(), same.hashCode());
        assertNotEquals(base, diffName);
        assertNotEquals(base, diffOrder);
        assertNotEquals(base.hashCode(), diffName.hashCode());
        assertNotEquals(base.hashCode(), diffOrder.hashCode());
    }
}
