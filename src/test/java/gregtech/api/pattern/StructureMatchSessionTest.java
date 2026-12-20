package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;
import gregtech.common.ConfigHolder;

import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureMatchSessionTest {

    @Test
    void forkCommitTryForkCheckpointAndNullSetGuards() {
        StructureMatchSession root = new StructureMatchSession();
        assertThrows(IllegalStateException.class, root::commit);
        StructureSessionKey<String> key = StructureSessionKey.copying("test:k", s -> s);
        assertThrows(NullPointerException.class, () -> root.set(key, null));
        assertEquals("init", root.getOrCreate(key, () -> "init"));

        assertFalse(root.tryFork(child -> {
            child.set(key, "discarded");
            return false;
        }));
        assertEquals("init", root.get(key));
        assertTrue(root.tryFork(child -> {
            child.set(key, "committed");
            return true;
        }));
        assertEquals("committed", root.get(key));
        root.remove(key);
        assertNull(root.get(key));
    }

    @Test
    void transactionAndProbeHandleNullBooleansCommitRollbackAndRethrow() {
        StructureMatchSession root = new StructureMatchSession();
        StructureSessionKey<String> key = StructureSessionKey.copying("test:tx", s -> s);
        assertFalse(root.transaction(() -> (Boolean) null));
        assertFalse(root.probe(() -> (Boolean) null));
        assertFalse(root.transaction(s -> { s.set(key, "txDrop"); return false; }));
        assertNull(root.get(key));
        root.transactionAction(s -> s.set(key, "txKeep"));
        assertEquals("txKeep", root.get(key));
        assertEquals("txKeep", root.getOrCreate(key, () -> "unused"));
        assertThrows(IllegalStateException.class, () -> root.transactionValue(s -> {
            s.set(key, "err");
            throw new IllegalStateException("boom");
        }, v -> true));
        assertEquals("txKeep", root.get(key));
        assertTrue(root.probe(s -> { s.set(key, "p"); return true; }));
        root.probeAction(s -> s.set(key, "pa"));
        assertEquals("txKeep", root.get(key));
    }

    @Test
    void countAbilityGroupDoesNotDoubleCountCombinedMultiAbilityPart() {
        boolean prevDebug = ConfigHolder.machines.debugStructureCheck;
        ConfigHolder.machines.debugStructureCheck = false;
        try {
            AbilityGroupLimit group = new AbilityGroupLimit(
                    MultiblockAbility.IMPORT_ITEMS, 1, 1,
                    Arrays.asList(MultiblockAbility.IMPORT_ITEMS, MultiblockAbility.EXPORT_ITEMS));
            Map<MultiblockAbility<?>, int[]> limits = Collections.emptyMap();
            StructureMatchSession session = new StructureMatchSession(limits, Collections.singletonList(group));
            StructureMatchCollector collector = new StructureMatchCollector(session.getOperationState(), true);
            collector.declareAbility("in", MultiblockAbility.IMPORT_ITEMS, 0, 2);
            collector.declareAbility("out", MultiblockAbility.EXPORT_ITEMS, 0, 2);

            IMultiblockAbilityPart<?> combined = Mockito.mock(IMultiblockAbilityPart.class);
            when(combined.getAbilities()).thenReturn(
                    Arrays.asList(MultiblockAbility.IMPORT_ITEMS, MultiblockAbility.EXPORT_ITEMS));
            assertTrue(collector.recordAbility("in", combined));
            assertTrue(collector.recordAbility("out", combined));

            StructureMatchSession.Validation validation = session.validate(true);
            assertTrue(validation.success);
            assertEquals(Integer.valueOf(1), validation.abilityCounts.get(MultiblockAbility.IMPORT_ITEMS));
        } finally {
            ConfigHolder.machines.debugStructureCheck = prevDebug;
        }
    }

    @Test
    void pieceContributionLifecycleGuardsDoubleBeginAndMismatchFinish() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        StructurePiece p1 = new StructurePiece("p1", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
        StructurePiece p2 = new StructurePiece("p2", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);

        StructureMatchSession session = new StructureMatchSession();
        session.beginPieceContribution(p1);
        assertThrows(IllegalStateException.class, () -> session.beginPieceContribution(p2));
        assertThrows(IllegalStateException.class, () -> session.finishPieceContribution(p2));
        session.discardPieceContribution(p2);
        assertThrows(IllegalStateException.class, () -> session.finishPieceContribution(p2));
        StructureContribution contribution = session.finishPieceContribution(p1);
        assertTrue(contribution.isEmpty());
    }
}
