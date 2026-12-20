package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;
import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;
import gregtech.common.ConfigHolder;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureMatchSessionExtraTest {

    private static StructurePiece makePiece(String name) {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        return new StructurePiece(name, tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE, null);
    }

    @Test
    void pieceContributionCapturesDeltaPartsAndVariantBlocksAndControllerContext() {
        StructureMatchSession session = new StructureMatchSession();
        session.setControllerContext("ctrl");
        assertEquals("ctrl", session.getControllerContext(String.class));
        assertNull(session.getControllerContext(Integer.class));
        assertEquals("ctrl", session.getControllerContext());

        IMultiblockPart beforePart = Mockito.mock(IMultiblockPart.class);
        IMultiblockPart afterPart = Mockito.mock(IMultiblockPart.class);
        StructureMatchCollector collector = new StructureMatchCollector(session.getOperationState(), true);
        collector.addPart(beforePart);
        collector.recordVariantActiveBlock(new BlockPos(1, 0, 0));

        StructurePiece piece = makePiece("p1");
        session.beginPieceContribution(piece);
        collector.addPart(afterPart);
        collector.recordVariantActiveBlock(new BlockPos(2, 0, 0));
        StructureContribution contribution = session.finishPieceContribution(piece);
        assertEquals(Collections.singleton(afterPart), contribution.getParts());
        assertTrue(session.getContributionBuilder().build().getParts().isEmpty());
        assertEquals(Collections.singletonList(new BlockPos(2, 0, 0)), contribution.getVariantActiveBlocks());
    }

    @Test
    void commitRestoreBeginFinishDiscardSyncContributionBuilderAndState() {
        StructureMatchSession session = new StructureMatchSession();
        StructureMatchCollector c = new StructureMatchCollector(
                session.getOperationState(), session.getContributionBuilder(), true);
        IMultiblockPart p1 = Mockito.mock(IMultiblockPart.class);
        IMultiblockPart p2 = Mockito.mock(IMultiblockPart.class);
        c.addPart(p1);
        StructureMatchSession.Checkpoint cp = session.checkpoint();
        c.addPart(p2);
        session.restoreTo(cp);
        assertEquals(Collections.singleton(p1), session.getContributionBuilder().build().getParts());
        assertEquals(Collections.singleton(p1), session.getOperationState().parts);
        c.addPart(p2);
        StructureMatchSession child = session.fork();
        IMultiblockPart p3 = Mockito.mock(IMultiblockPart.class);
        new StructureMatchCollector(child.getOperationState(), child.getContributionBuilder(), true).addPart(p3);
        child.commit();
        assertTrue(session.getContributionBuilder().build().getParts().contains(p3));
        StructurePiece piece = makePiece("p2");
        session.beginPieceContribution(piece);
        assertTrue(session.getContributionBuilder().build().getParts().isEmpty());
        c.addPart(Mockito.mock(IMultiblockPart.class));
        session.discardPieceContribution(piece);
        assertTrue(session.getContributionBuilder().build().getParts().isEmpty());
        assertEquals(4, session.getOperationState().parts.size());
    }

    @Test
    void validateCoversAbilityLimitsMinMaxDebugAndCollectorFailure() {
        boolean prevDebug = ConfigHolder.machines.debugStructureCheck;
        ConfigHolder.machines.debugStructureCheck = true;
        try {
            Map<MultiblockAbility<?>, int[]> limits = Collections.singletonMap(MultiblockAbility.IMPORT_ITEMS, new int[]{2, 2});
            StructureMatchSession session = new StructureMatchSession(limits, Collections.emptyList());
            StructureMatchCollector c = new StructureMatchCollector(session.getOperationState(), true);
            c.declareAbility("in", MultiblockAbility.IMPORT_ITEMS, 0, 2); c.declareCount("el", 0, 2, null, null);
            IMultiblockAbilityPart<?> in1 = Mockito.mock(IMultiblockAbilityPart.class);
            IMultiblockAbilityPart<?> in2 = Mockito.mock(IMultiblockAbilityPart.class);
            IMultiblockAbilityPart<?> other = Mockito.mock(IMultiblockAbilityPart.class);
            when(in1.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS));
            when(in2.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS));
            when(other.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.EXPORT_ITEMS));
            c.addPart(Mockito.mock(IMultiblockPart.class)); c.addPart(other); c.recordAbility("in", in1);
            assertEquals(Integer.valueOf(1), session.validate(true).missingAbilities.get(MultiblockAbility.IMPORT_ITEMS));
            c.addPart(in2); assertTrue(session.validate(true).success);
            session.getOperationState().abilityCounts.put(MultiblockAbility.IMPORT_ITEMS, 2);
            StructureMatchSession.Validation tooMany = session.validate(true);
            assertFalse(tooMany.success); assertTrue(tooMany.errorMessage.contains("3"));
            assertTrue(session.validate(false).success);
            session.getOperationState().counts.put("el", 3); assertFalse(session.validate(false).success);
        } finally { ConfigHolder.machines.debugStructureCheck = prevDebug; }
    }

    @Test
    void validateCoversGroupLimitMinMaxSyntheticExtraAndCollectorMissingAbilities() {
        boolean prevDebug = ConfigHolder.machines.debugStructureCheck;
        ConfigHolder.machines.debugStructureCheck = false;
        try {
            AbilityGroupLimit group = new AbilityGroupLimit(MultiblockAbility.IMPORT_ITEMS, 2, 2,
                    Arrays.asList(MultiblockAbility.IMPORT_ITEMS, MultiblockAbility.EXPORT_ITEMS));
            StructureMatchSession session = new StructureMatchSession(Collections.emptyMap(), Collections.singletonList(group));
            IMultiblockAbilityPart<?> other = Mockito.mock(IMultiblockAbilityPart.class);
            when(other.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.MAINTENANCE_HATCH));
            IMultiblockAbilityPart<?> inPart = Mockito.mock(IMultiblockAbilityPart.class);
            when(inPart.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS));
            session.getOperationState().parts.addAll(Arrays.asList(Mockito.mock(IMultiblockPart.class), other, inPart));
            assertEquals(Integer.valueOf(1), session.validate(true).missingAbilities.get(MultiblockAbility.IMPORT_ITEMS));
            session.getOperationState().abilityCounts.put(MultiblockAbility.IMPORT_ITEMS, 2);
            StructureMatchSession.Validation tooMany = session.validate(true);
            assertFalse(tooMany.success); assertTrue(tooMany.errorMessage.contains("Ability group") && tooMany.errorMessage.contains("3"));
            StructureMatchSession missSession = new StructureMatchSession();
            new StructureMatchCollector(missSession.getOperationState(), true).declareAbility("req", MultiblockAbility.EXPORT_ITEMS, 1, 2);
            assertEquals(Integer.valueOf(1), missSession.validate(false).missingAbilities.get(MultiblockAbility.EXPORT_ITEMS));
            IMultiblockAbilityPart<?> ex = Mockito.mock(IMultiblockAbilityPart.class);
            when(ex.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.EXPORT_ITEMS));
            missSession.getOperationState().parts.add(ex); assertTrue(missSession.validate(false).success);
        } finally { ConfigHolder.machines.debugStructureCheck = prevDebug; }
    }
}
