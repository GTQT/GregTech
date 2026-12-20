package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureMatchCollectorTest {

    @Test
    void uniformChannelAggregateAndValueRejectMismatchAndSupportRollback() {
        StructureOperationState state = new StructureOperationState();
        StructureMatchSession session = new StructureMatchSession();
        StructureMatchCollector collector = new StructureMatchCollector(
                state, session.getContributionBuilder(), true);

        assertTrue(collector.recordChannelAggregate("coil", "cupro", true));
        assertTrue(collector.recordChannelAggregate("coil", "cupro", true));
        assertFalse(collector.recordChannelAggregate("coil", "kanthal", true));
        assertTrue(collector.recordChannelAggregate("other", "a", false));
        assertTrue(collector.recordChannelAggregate("other", "b", false));

        assertTrue(collector.recordChannelValue("tier", 1, true));
        assertTrue(collector.recordChannelValue("tier", 1, true));
        assertFalse(collector.recordChannelValue("tier", 2, true));

        StructureOperationState saved = state.copy();
        state.uniformChannelValues.clear();
        assertTrue(collector.recordChannelValue("tier", 2, true));
        state.replaceWith(saved);
        assertFalse(collector.recordChannelValue("tier", 2, true));
    }

    @Test
    void validateEnforcesPerSlotMaxSeparatelyFromGlobalCombinedAbilityMin() {
        StructureOperationState state = new StructureOperationState();
        StructureMatchCollector collector = new StructureMatchCollector(state, true);
        Object slotA = "slotA";
        Object slotB = "slotB";
        collector.declareAbility(slotA, MultiblockAbility.IMPORT_ITEMS, 1, 1);
        collector.declareAbility(slotB, MultiblockAbility.IMPORT_ITEMS, 0, 1);

        IMultiblockAbilityPart<?> p1 = Mockito.mock(IMultiblockAbilityPart.class);
        IMultiblockAbilityPart<?> p2 = Mockito.mock(IMultiblockAbilityPart.class);
        when(p1.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS));
        when(p2.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS));

        assertTrue(collector.recordAbility(slotB, p1));
        assertFalse(collector.recordAbility(slotB, p2));
        StructureMatchCollector.Validation valid = collector.validate();
        assertTrue(valid.success);

        state.counts.put(slotB, 2);
        StructureMatchCollector.Validation exceeded = collector.validate();
        assertFalse(exceeded.success);
        assertNotNull(exceeded.errorMessage);
    }

    @Test
    void variantActiveBlockFreezesMutablePosAndDisabledCollectorNoOps() {
        StructureOperationState state = new StructureOperationState();
        StructureMatchCollector collector = new StructureMatchCollector(state, true);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(4, 5, 6);
        collector.recordVariantActiveBlock(cursor);
        cursor.setPos(9, 9, 9);
        assertEquals(Collections.singletonList(new BlockPos(4, 5, 6)), state.getVariantActiveBlocks());

        StructureMatchCollector noop = new StructureMatchCollector(new StructureOperationState(), false);
        assertTrue(noop.canRecordCount("x"));
        assertTrue(noop.recordCount("x"));
        assertTrue(noop.recordChannelValue("tier", 1, true));
        assertTrue(noop.recordChannelValue("tier", 2, true));
        assertEquals(0, noop.getCount("x"));
    }
}
