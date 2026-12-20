package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureContributionExtraTest {

    @Test
    void requirementGettersEqualsAndHashCodeCoverAllFields() {
        StructureContribution.Requirement r = new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, -3, 5,
                StructureContribution.RequirementScope.PIECE, null, null);
        assertEquals(MultiblockAbility.IMPORT_ITEMS, r.getAbility());
        assertEquals(0, r.getMin());
        assertEquals(5, r.getMax());
        assertEquals(StructureContribution.RequirementScope.PIECE, r.getScope());

        StructureContribution.Requirement same = new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 0, 5,
                StructureContribution.RequirementScope.PIECE, null, null);
        assertEquals(r, r);
        assertEquals(r, same);
        assertEquals(r.hashCode(), same.hashCode());
        assertNotEquals(r, "other");
        assertNotEquals(r, new StructureContribution.Requirement(
                MultiblockAbility.EXPORT_ITEMS, 0, 5,
                StructureContribution.RequirementScope.PIECE, null, null));
        assertNotEquals(r, new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 1, 5,
                StructureContribution.RequirementScope.PIECE, null, null));
        assertNotEquals(r, new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 0, 6,
                StructureContribution.RequirementScope.PIECE, null, null));
        assertNotEquals(r, new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 0, 5,
                StructureContribution.RequirementScope.STRUCTURE, null, null));
    }

    @Test
    void builderCopiesReplacesFreezesPosAndDedupesAbilities() {
        StructureContribution.Builder src = StructureContribution.builder();
        IMultiblockPart part = Mockito.mock(IMultiblockPart.class);
        StructureContribution.Requirement req = new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 1, 2, StructureContribution.RequirementScope.STRUCTURE, null, null);
        src.declare("ab", req);
        src.declare("ab", req);
        assertThrows(IllegalArgumentException.class, () -> src.declare("ab", new StructureContribution.Requirement(
                MultiblockAbility.IMPORT_ITEMS, 2, 3, StructureContribution.RequirementScope.STRUCTURE, null, null)));
        src.addAbility("ab", MultiblockAbility.IMPORT_ITEMS, part);
        src.addAbility("ab", MultiblockAbility.IMPORT_ITEMS, part);
        src.addPart(part);
        src.increment("cnt");
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(2, 3, 4);
        src.addVariantActiveBlock(cursor);
        cursor.setPos(9, 9, 9);
        src.emit(StructureContributionKey.sum("test:s"), 3);
        src.replaceWith(src);
        StructureContribution.Builder copy = StructureContribution.builder();
        copy.replaceWith(src);
        StructureContribution built = copy.build();
        assertEquals(Collections.singletonList(new BlockPos(2, 3, 4)), built.getVariantActiveBlocks());
        assertEquals(Integer.valueOf(1), built.getAbilityCounts().get(MultiblockAbility.IMPORT_ITEMS));
        assertEquals(1, built.getAbilityParts().get(MultiblockAbility.IMPORT_ITEMS).size());
        assertEquals(1, built.getCountedAbilityParts().get("ab").size());
        assertEquals(Collections.singletonList(3), built.getEmissions(StructureContributionKey.sum("test:s")));
        assertTrue(built.getEmissions(StructureContributionKey.sum("test:missing")).isEmpty());
    }

    @Test
    void aggregateValuesCollectChannelsAndSemanticEqualsCoverAllFields() {
        StructureContributionKey<Integer, Integer> chKey = StructureMatchCollector.channelValueKey("coil");
        StructureContributionKey<Integer, Integer> bad = StructureContributionKey.create(
                "test:bad", "bad", () -> 0, (a, e) -> a + e,
                v -> StructureContributionKey.Validation.failure("nope"),
                UnaryOperator.identity(), UnaryOperator.identity());
        StructureContribution.Builder b = StructureContribution.builder();
        b.emit(chKey, 4);
        b.emit(bad, 1);
        StructureContribution built = b.build();
        Map<String, Integer> channels = new HashMap<>();
        built.collectChannelValues(channels);
        assertEquals(Collections.singletonMap("coil", 4), channels);
        assertFalse(built.aggregateValues().containsKey("test:bad"));
        assertTrue(built.semanticEquals(built));
        assertTrue(built.semanticEquals(b.copy().build()));
        assertFalse(built.semanticEquals(StructureContribution.empty()));
        assertFalse(built.isEmpty());
        assertTrue(StructureContribution.empty().isEmpty());
        StructureContribution.empty().collectChannelValues(channels);
        assertEquals(Collections.singletonMap("coil", 4), channels);

        assertSchemaConflictAndUniformFailure();
    }

    @Test
    void semanticEqualsDistinguishesEveryField() {
        IMultiblockPart part1 = Mockito.mock(IMultiblockPart.class);
        IMultiblockPart part2 = Mockito.mock(IMultiblockPart.class);
        StructureContribution empty = StructureContribution.empty();
        assertFalse(empty.semanticEquals(singleReq()));
        assertFalse(empty.semanticEquals(singleCount()));
        assertFalse(empty.semanticEquals(singlePart()));
        assertFalse(empty.semanticEquals(singleAbility()));
        assertFalse(empty.semanticEquals(singleVariant()));

        StructureContribution.Builder ab1 = StructureContribution.builder();
        ab1.addAbility("k1", MultiblockAbility.IMPORT_ITEMS, part1);
        StructureContribution.Builder ab2 = StructureContribution.builder();
        ab2.addAbility("k1", MultiblockAbility.IMPORT_ITEMS, part2);
        StructureContribution.Builder ab3 = StructureContribution.builder();
        ab3.addAbility("k2", MultiblockAbility.IMPORT_ITEMS, part1);
        assertFalse(ab1.build().semanticEquals(ab2.build()));
        assertFalse(ab1.build().semanticEquals(ab3.build()));

        StructureContribution.Builder v1 = StructureContribution.builder();
        v1.addVariantActiveBlock(BlockPos.ORIGIN);
        StructureContribution.Builder v2 = StructureContribution.builder();
        v2.addVariantActiveBlock(new BlockPos(1, 0, 0));
        assertFalse(v1.build().semanticEquals(v2.build()));
    }

    private static void assertSchemaConflictAndUniformFailure() {
        StructureContributionKey<Integer, Integer> k1 = StructureContributionKey.uniform("test:uni");
        StructureContributionKey<Integer, Integer> k2 = StructureContributionKey.sum("test:uni");
        StructureContribution.Builder badUni = StructureContribution.builder();
        badUni.emit(k1, 1);
        badUni.emit(k1, 2);
        assertThrows(StructureContributionKey.ReductionException.class, () -> badUni.build().aggregateValues());

        StructureContribution.Builder conflict = StructureContribution.builder();
        conflict.emit(k1, 1);
        conflict.emit(k2, 2);
        assertThrows(IllegalStateException.class, () -> conflict.build().aggregateValues());

        assertFalse(singleReq().isEmpty());
        assertFalse(singleCount().isEmpty());
        assertFalse(singlePart().isEmpty());
        assertFalse(singleAbility().isEmpty());
        assertFalse(singleVariant().isEmpty());
    }

    private static StructureContribution singleReq() {
        StructureContribution.Builder b = StructureContribution.builder();
        b.declare("r", new StructureContribution.Requirement(
                null, 0, 1, StructureContribution.RequirementScope.PIECE, null, null));
        return b.build();
    }

    private static StructureContribution singleCount() {
        StructureContribution.Builder b = StructureContribution.builder();
        b.increment("c");
        return b.build();
    }

    private static StructureContribution singlePart() {
        StructureContribution.Builder b = StructureContribution.builder();
        b.addPart(Mockito.mock(IMultiblockPart.class));
        return b.build();
    }

    private static StructureContribution singleAbility() {
        StructureContribution.Builder b = StructureContribution.builder();
        b.addAbility("a", MultiblockAbility.IMPORT_ITEMS, Mockito.mock(IMultiblockPart.class));
        return b.build();
    }

    private static StructureContribution singleVariant() {
        StructureContribution.Builder b = StructureContribution.builder();
        b.addVariantActiveBlock(BlockPos.ORIGIN);
        return b.build();
    }
}
