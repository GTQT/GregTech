package gregtech.api.unification;

import net.minecraft.util.ResourceLocation;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.AlphaChars;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.StringLength;

import java.util.List;

import static gregtech.api.unification.OreDictUnifierHelper.FORM_NONE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreDictUnifierPropertyTest {

    @Property
    void splitCamelCaseAlwaysRejoinsExactly(@ForAll @AlphaChars @StringLength(max = 40) String input) {
        List<String> tokens = OreDictUnifierHelper.splitCamelCase(input);
        assertEquals(input, String.join("", tokens));
    }

    @Property
    void dustSelectionAndCountNeverOverflowForPositiveAmounts(
            @ForAll @LongRange(min = 1, max = Long.MAX_VALUE) long amount,
            @ForAll @LongRange(min = 9, max = 10_000_000) long unitM) {
        int form = OreDictUnifierHelper.selectDustForm(amount, unitM);
        if (amount >= unitM / 9 + 1) {
            assertTrue(form != FORM_NONE);
            int count = OreDictUnifierHelper.computeDustCount(form, amount, unitM);
            assertTrue(count > 0);
        }
    }

    @Property
    void ingotSelectionAndCountNeverOverflowForPositiveAmounts(
            @ForAll @LongRange(min = 1, max = Long.MAX_VALUE) long amount,
            @ForAll @LongRange(min = 9, max = 10_000_000) long unitM) {
        int form = OreDictUnifierHelper.selectIngotForm(amount, unitM);
        if (amount >= unitM / 9 + 1) {
            assertTrue(form != FORM_NONE);
            int count = OreDictUnifierHelper.computeIngotCount(form, amount, unitM);
            assertTrue(count > 0);
        }
    }

    @Property
    void namespaceComparatorIsAntisymmetricAndTransitive(
            @ForAll("nullableIds") ResourceLocation a,
            @ForAll("nullableIds") ResourceLocation b,
            @ForAll("nullableIds") ResourceLocation c) {
        int ab = Integer.signum(OreDictUnifierHelper.compareByModNamespace(a, b));
        int ba = Integer.signum(OreDictUnifierHelper.compareByModNamespace(b, a));
        assertEquals(-ab, ba);
        if (ab <= 0 && OreDictUnifierHelper.compareByModNamespace(b, c) <= 0) {
            assertTrue(OreDictUnifierHelper.compareByModNamespace(a, c) <= 0);
        }
    }

    @Provide
    Arbitrary<ResourceLocation> nullableIds() {
        return Arbitraries.of(
                null,
                new ResourceLocation("aaa", "one"),
                new ResourceLocation("bbb", "two"),
                new ResourceLocation("ccc", "three"));
    }
}
