package gregtech.api.pattern;

import gregtech.api.metatileentity.multiblock.IMultiblockAbilityPart;
import gregtech.api.metatileentity.multiblock.IMultiblockPart;
import gregtech.api.metatileentity.multiblock.MultiblockAbility;

import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureMatchCollectorExtraTest {

    @Test
    void canRecordDuplicateAbilityContributionBuilderAndNonUniformChannels() {
        StructureMatchSession session = new StructureMatchSession();
        StructureMatchCollector collector = new StructureMatchCollector(
                new StructureOperationState(), session.getContributionBuilder(), true);
        collector.declareAbility("in", MultiblockAbility.IMPORT_ITEMS, 1, 2);
        collector.declareCount("unbounded", 0, -1, null, null);
        assertTrue(collector.canRecordAbility("missing") && collector.canRecordAbility("unbounded") && collector.canRecordAbility("in"));
        IMultiblockAbilityPart<?> p1 = Mockito.mock(IMultiblockAbilityPart.class);
        when(p1.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS));
        assertTrue(collector.recordAbility("in", p1) && collector.recordAbility("in", p1));
        assertEquals(1, collector.getAbilityCount("in"));
        collector.recordVariantActiveBlock(new BlockPos(1, 2, 3));
        collector.recordVariantActiveBlock(new BlockPos(1, 2, 3));
        assertTrue(collector.recordChannelAggregate("agg", "first", false) && collector.recordChannelAggregate("agg", "second", false));
        assertTrue(collector.recordChannelValue("val", 1, false) && collector.recordChannelValue("val", 2, false));
        collector.declareCount("cnt", 0, 2, null, null);
        assertTrue(collector.recordCount("cnt"));
        collector.addPart(Mockito.mock(IMultiblockPart.class));
        StructureContribution built = session.getContributionBuilder().build();
        assertEquals(1, built.getAbilityParts().get(MultiblockAbility.IMPORT_ITEMS).size());
        assertEquals(2, built.getParts().size());
        assertEquals(Integer.valueOf(1), built.getCounts().get("cnt"));
        assertTrue(built.getRequirements().containsKey("cnt"));
        assertEquals(Collections.singletonList(new BlockPos(1, 2, 3)), built.getVariantActiveBlocks());
    }

    @Test
    void validateCoversMissingAbilityElementMaxErrorFactoriesAndArrayCounts() {
        StructureOperationState state = new StructureOperationState();
        StructureMatchCollector collector = new StructureMatchCollector(state, true);
        PatternError minErr = new PatternStringError("min"), maxErr = new PatternStringError("max");
        collector.declareAbility("ab", MultiblockAbility.IMPORT_ITEMS, 2, 2, () -> minErr, () -> maxErr);
        IMultiblockAbilityPart<?> other = Mockito.mock(IMultiblockAbilityPart.class);
        IMultiblockAbilityPart<?> in1 = Mockito.mock(IMultiblockAbilityPart.class);
        when(other.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.EXPORT_ITEMS));
        when(in1.getAbilities()).thenReturn(Collections.singletonList(MultiblockAbility.IMPORT_ITEMS));
        collector.addPart(Mockito.mock(IMultiblockPart.class)); collector.addPart(other);
        collector.recordAbility("ab", in1);
        assertTrue(state.parts.contains(in1));
        StructureMatchCollector.Validation missAb = collector.validate();
        assertFalse(missAb.success); assertEquals(minErr, missAb.error);
        assertEquals(Integer.valueOf(1), missAb.missingAbilities.get(MultiblockAbility.IMPORT_ITEMS));
        Map<Object, StructureMatchCollector.CountRequirement> reqs = Collections.singletonMap(
                "el", new StructureMatchCollector.CountRequirement(null, 1, 2, () -> minErr, () -> maxErr));
        Map<Object, Object> counts = new HashMap<>(); counts.put("el", new int[0]);
        assertFalse(StructureMatchCollector.validate(reqs, counts).success);
        counts.put("el", new int[]{3});
        StructureMatchCollector.Validation ex = StructureMatchCollector.validate(reqs, counts);
        assertFalse(ex.success); assertEquals(maxErr, ex.error);
        assertTrue(ex.errorMessage.contains("3") && ex.errorMessage.contains("exceeds maximum 2"));
        counts.put("el", new int[]{0});
        assertEquals(minErr, StructureMatchCollector.validate(reqs, counts).error);
    }

    @Test
    void extractChannelValueRequirementCompatibilityAndNoOpBranches() {
        Map<String, Integer> channels = new HashMap<>();
        assertFalse(StructureMatchCollector.extractChannelValue("other/a", 1, channels));
        assertFalse(StructureMatchCollector.extractChannelValue(
                StructureMatchCollector.channelValueId("tier"), "str", channels));
        assertTrue(StructureMatchCollector.extractChannelValue(
                StructureMatchCollector.channelValueId("tier"), 3, channels));
        assertEquals(Integer.valueOf(3), channels.get("tier"));
        assertNotNull(StructureMatchCollector.channelValueKey("tier"));

        StructureMatchCollector.CountRequirement r1 = new StructureMatchCollector.CountRequirement(
                MultiblockAbility.IMPORT_ITEMS, -1, 2, null, null);
        StructureMatchCollector.CountRequirement r2 = new StructureMatchCollector.CountRequirement(
                MultiblockAbility.IMPORT_ITEMS, 0, 2, null, null);
        StructureMatchCollector.CountRequirement r3 = new StructureMatchCollector.CountRequirement(
                MultiblockAbility.EXPORT_ITEMS, 0, 2, null, null);
        assertTrue(r1.isCompatibleWith(r2));
        assertFalse(r1.isCompatibleWith(r3));
        assertNull(r1.getMinErrorFactory());
        assertNull(r1.getMaxErrorFactory());
    }

    @Test
    void noopCollectorAndNonUniformChannelEmissionUseFirstNonNull() {
        StructureMatchCollector noop = new StructureMatchCollector(new StructureOperationState(), false);
        noop.declareCount("k", 1, 1, null, null);
        noop.addPart(Mockito.mock(IMultiblockPart.class));
        assertTrue(noop.recordAbility("k", Mockito.mock(IMultiblockPart.class)));
        noop.recordVariantActiveBlock(BlockPos.ORIGIN);
        assertTrue(noop.recordChannelAggregate("a", "v", true));
        noop.emit(StructureMatchCollector.channelValueKey("k"), 1);
        assertTrue(noop.validate().success);

        StructureOperationState state = new StructureOperationState();
        StructureContribution.Builder cb = StructureContribution.builder();
        StructureMatchCollector active = new StructureMatchCollector(state, cb, true);
        assertTrue(active.recordChannelAggregate("nonuni", "first", false));
        assertTrue(active.recordChannelAggregate("nonuni", "second", false));
        assertTrue(active.recordChannelValue("nonuni", 2, false));
        assertTrue(active.recordChannelValue("nonuni", 5, false));
        Map<String, Object> agg = cb.build().aggregateValues();
        assertEquals("first", agg.get(StructureMatchCollector.channelAggregateId("nonuni")));
        assertEquals(Integer.valueOf(2), agg.get(StructureMatchCollector.channelValueId("nonuni")));
    }
}
