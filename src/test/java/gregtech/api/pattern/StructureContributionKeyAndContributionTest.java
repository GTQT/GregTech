package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureContributionKeyAndContributionTest {

    @Provide
    Arbitrary<Integer> nullableInts() {
        return Arbitraries.integers().between(-50, 50).injectNull(0.25);
    }

    @Property(tries = 100)
    void sumMinMaxAndUniformHandleNullsSymmetrically(
            @ForAll("nullableInts") Integer a,
            @ForAll("nullableInts") Integer b) {
        StructureContributionKey<Integer, Integer> sum = StructureContributionKey.sum("test:sum");
        StructureContributionKey<Integer, Integer> min = StructureContributionKey.min("test:min");
        StructureContributionKey<Integer, Integer> max = StructureContributionKey.max("test:max");
        StructureContributionKey<Integer, Integer> uni = StructureContributionKey.uniform("test:uni");

        assertEquals(sum.reduce(sum.reduce(sum.identity(), a), b),
                sum.reduce(sum.reduce(sum.identity(), b), a));
        assertEquals(min.reduce(min.reduce(min.identity(), a), b),
                min.reduce(min.reduce(min.identity(), b), a));
        assertEquals(max.reduce(max.reduce(max.identity(), a), b),
                max.reduce(max.reduce(max.identity(), b), a));
        if (a == null || b == null || a.equals(b)) {
            assertEquals(uni.reduce(uni.reduce(uni.identity(), a), b),
                    uni.reduce(uni.reduce(uni.identity(), b), a));
        } else {
            assertThrows(StructureContributionKey.ReductionException.class,
                    () -> uni.reduce(uni.reduce(uni.identity(), a), b));
        }
    }

    @Test
    void setUnionOrderedListFirstLastAndNullCurrentBranches() {
        StructureContributionKey<Integer, Integer> sum = StructureContributionKey.sum("test:sum");
        assertEquals(Integer.valueOf(5), sum.reduce(null, 5));
        assertEquals(Integer.valueOf(0), sum.reduce(null, null));

        StructureContributionKey<String, Set<String>> union = StructureContributionKey.setUnion("test:u");
        Set<String> set = union.copyAggregate(union.reduce(union.reduce(null, "a"), "b"));
        assertEquals(2, set.size());
        assertThrows(UnsupportedOperationException.class, set::clear);
        assertNull(union.copyAggregate(null));
        assertNull(union.copyEmission(null));

        StructureContributionKey<String, List<String>> list = StructureContributionKey.orderedList("test:l");
        List<String> out = list.copyAggregate(list.reduce(list.reduce(null, "x"), "y"));
        assertEquals(Arrays.asList("x", "y"), out);

        StructureContributionKey<String, String> first = StructureContributionKey.firstNonNull("test:f");
        StructureContributionKey<String, String> last = StructureContributionKey.lastNonNull("test:la");
        assertEquals("a", first.reduce(first.reduce(null, "a"), "b"));
        assertEquals("b", last.reduce(last.reduce(null, "a"), "b"));
        assertEquals("a", last.reduce("a", null));
        assertNull(first.reduce(null, null));
    }

    @Test
    void validationIdsEqualityCompatibilityAndToString() {
        assertThrows(IllegalArgumentException.class, () -> StructureContributionKey.sum(""));
        assertThrows(IllegalArgumentException.class, () -> StructureContributionKey.sum("badid"));
        assertThrows(IllegalArgumentException.class, () -> StructureContributionKey.sum(":name"));
        assertThrows(IllegalArgumentException.class, () -> StructureContributionKey.sum("ns:"));
        assertThrows(NullPointerException.class, () -> StructureContributionKey.sum(null));

        StructureContributionKey.Validation fail = StructureContributionKey.Validation.failure("bad");
        assertFalse(fail.isSuccess());
        assertEquals("bad", fail.getErrorMessage());
        StructureContributionKey<Integer, Integer> custom = StructureContributionKey.create("test:c", () -> 1, (a, e) -> a + e);
        assertEquals(Integer.valueOf(4), custom.reduce(custom.identity(), 3));
        assertTrue(custom.validate(4).isSuccess());
        assertTrue(StructureContributionKey.<Integer>min("test:m").validate(1).isSuccess());
        assertTrue(StructureContributionKey.<Integer>max("test:x").validate(1).isSuccess());
        assertTrue(StructureContributionKey.<Integer>setUnion("test:s").validate(Collections.singleton(1)).isSuccess());
        assertTrue(StructureContributionKey.<Integer>orderedList("test:l").validate(Collections.singletonList(1)).isSuccess());
        assertTrue(StructureContributionKey.<Integer>firstNonNull("test:f").validate(1).isSuccess());
        assertTrue(StructureContributionKey.<Integer>lastNonNull("test:n").validate(1).isSuccess());
        assertEquals("test:c", custom.toString());
        assertFalse(custom.isCompatibleWith(StructureContributionKey.<Integer, Integer>create("test:c", () -> 1, (a, e) -> a + e)));
    }

    @Test
    void contributionKeyEqualityAndCompatibilityCheckIdAndSchema() {
        StructureContributionKey.Validation fail = StructureContributionKey.Validation.failure("bad");
        StructureContributionKey<Integer, Integer> k1 = StructureContributionKey.sum("test:eq");
        StructureContributionKey<Integer, Integer> k2 = StructureContributionKey.sum("test:eq");
        StructureContributionKey<Integer, Integer> k4 = StructureContributionKey.create(
                "test:eq", "custom", () -> 0, (a, e) -> a, ignored -> fail, UnaryOperator.identity(), UnaryOperator.identity());
        assertEquals(k1, k1);
        assertEquals(k1, k2);
        assertEquals(k1.hashCode(), k2.hashCode());
        assertNotEquals(k1, "other");
        assertNotEquals(k1, StructureContributionKey.max("test:eq"));
        assertNotEquals(k1, k4);
        assertNotEquals(k1, StructureContributionKey.sum("test:other"));
        assertTrue(k1.isCompatibleWith(k1) && k1.isCompatibleWith(k2)
                && !k1.isCompatibleWith(StructureContributionKey.sum("test:other")));
    }

    @Test
    void conditionWithDependenciesChainsDependencies() {
        StructureCondition<Object> base = StructureCondition.withDependencies(
                ctx -> true, StructureDependency.piece("a", PieceDependencyAspect.CENTER));
        StructureCondition<Object> extended = StructureCondition.withDependencies(
                base, StructureDependency.piece("b", PieceDependencyAspect.REPETITIONS));
        assertEquals(2, extended.dependencies().size());
        assertTrue(extended.test(StructureActivationContext.empty()));
    }

    @Test
    void contributionBuilderReplaceWithClearsAndCopiesAllState() {
        StructureContributionKey<Integer, Integer> k = StructureContributionKey.sum("test:rw");
        StructureContribution.Builder dst = StructureContribution.builder();
        dst.declare("oldR", new StructureContribution.Requirement(
                null, 0, 1, StructureContribution.RequirementScope.PIECE, null, null));
        dst.increment("oldC"); dst.emit(k, 1);
        dst.addPart(Mockito.mock(IMultiblockPart.class));
        dst.addAbility("oldA", MultiblockAbility.IMPORT_ITEMS, Mockito.mock(IMultiblockPart.class));
        dst.addVariantActiveBlock(BlockPos.ORIGIN);
        StructureContribution.Builder src = StructureContribution.builder();
        src.increment("newC"); src.emit(k, 7);
        dst.replaceWith(src);
        StructureContribution built = dst.build();
        assertTrue(built.getRequirements().isEmpty() && built.getParts().isEmpty());
        assertTrue(built.getAbilityParts().isEmpty() && built.getVariantActiveBlocks().isEmpty());
        assertEquals(Integer.valueOf(7), built.aggregateValues().get("test:rw"));
        assertEquals(Integer.valueOf(1), built.getCounts().get("newC"));
        assertFalse(built.getCounts().containsKey("oldC"));
    }
}
