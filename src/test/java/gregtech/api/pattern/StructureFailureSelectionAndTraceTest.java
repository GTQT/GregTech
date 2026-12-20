package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.metatileentity.multiblock.MultiblockWorldData;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.StructureGuardTestSupport;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class StructureFailureSelectionAndTraceTest {

    @Provide
    Arbitrary<StructureFailureTrace> traces() {
        return Arbitraries.of(StructureFailureTrace.Kind.values()).flatMap(kind ->
                Arbitraries.integers().between(0, 5).flatMap(depth ->
                        Arbitraries.integers().between(0, 1).flatMap(hasPos ->
                                Arbitraries.longs().between(1L, 100L).map(seq ->
                                        new StructureFailureTrace.Builder("ctrl", BlockPos.ORIGIN)
                                                .kind(kind)
                                                .progressDepth(depth)
                                                .errorPosition(hasPos == 1 ? BlockPos.ORIGIN : null)
                                                .sequence(seq)
                                                .build()))));
    }

    @Property(tries = 100)
    void selectionMatchesTotalWeakOrderAndAntisymmetry(
            @ForAll("traces") StructureFailureTrace a,
            @ForAll("traces") StructureFailureTrace b) {
        assertSame(a, StructureFailureSelection.select(a, null));
        assertSame(a, StructureFailureSelection.select(null, a));
        int ab = StructureFailureSelection.compare(a, b);
        int ba = StructureFailureSelection.compare(b, a);
        assertEquals(0, StructureFailureSelection.compare(a, a));
        assertEquals(Integer.signum(ab), -Integer.signum(ba));
        if (ab >= 0) {
            assertSame(a, StructureFailureSelection.select(a, b));
        } else {
            assertSame(b, StructureFailureSelection.select(a, b));
        }
    }

    @Test
    void fromControllerClassifiesCountLimitFreezesMutablePosAndFiltersAbilityMap() {
        StructureGuardTestSupport.TestWorld world = StructureGuardTestSupport.createWorld();
        try {
            StructureGuardTestSupport.TestController controller =
                    StructureGuardTestSupport.placeTwoBlockController(world, BlockPos.ORIGIN);
            CountLimitError countErr = new CountLimitError(CountLimitError.Kind.MAX_GLOBAL, 2);
            StructureFailureTrace trace = StructureFailureTrace.fromController(
                    controller, "check", "CHECK", countErr, Collections.emptyMap());
            assertEquals(StructureFailureTrace.Kind.COUNT_LIMIT, trace.getKind());
            assertTrue(trace.describeForCommand().contains("count-limit"));

            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(1, 2, 3);
            StructureFailureTrace built = StructureFailureTrace.builderFor(
                            controller, cursor,
                            StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, true, true))
                    .errorPosition(cursor).build();
            cursor.setPos(9, 9, 9);
            assertEquals(new BlockPos(1, 2, 3), built.getControllerPos());
            assertEquals(new BlockPos(1, 2, 3), built.getErrorPos());

            Map<MultiblockAbility<?>, Integer> abilities = new HashMap<>();
            abilities.put(MultiblockAbility.IMPORT_ITEMS, 0);
            abilities.put(MultiblockAbility.EXPORT_ITEMS, null);
            assertEquals("{}", StructureFailureTrace.describeMissingAbilities(abilities));
        } finally {
            MultiblockWorldData.remove(world);
        }
    }
}
