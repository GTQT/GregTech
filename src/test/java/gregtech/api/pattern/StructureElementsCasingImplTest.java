package gregtech.api.pattern;

import gregtech.api.pattern.casing.CasingDefinition;
import gregtech.api.pattern.casing.ICasing;
import gregtech.api.pattern.casing.ICasingGroup;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.impl.CasingElement;
import gregtech.api.pattern.element.impl.TieredCasingElement;
import gregtech.testutil.HeadlessServerWorld;
import gregtech.testutil.StructureGuardTestSupport;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureElementsCasingImplTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    void casingElementZeroMinUsesLimitedPreviewAndGuardsUnloadedWorld() {
        ICasing stone = CasingDefinition.simple(Blocks.STONE.getDefaultState());
        CasingElement unconstrained = new CasingElement(stone, 0);
        assertEquals(1, unconstrained.getPreview().getLimited().size());
        assertEquals(0, unconstrained.getPreview().getLimited().get(0).getMinGlobalCount());
        assertTrue(unconstrained.getPreview().getCommon().isEmpty());

        CasingElement limited = new CasingElement(stone, 3);
        assertEquals(1, limited.getPreview().getLimited().size());
        assertEquals(3, limited.getMinGlobalCount());
        assertEquals(StructureElementCapability.snapshotSafe(), limited.getCapabilities());

        StructureGuardTestSupport.TestWorld loaded = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(loaded, false, true, true);
        BlockWorldState ws = new BlockWorldState();
        ws.update(new HeadlessServerWorld(), BlockPos.ORIGIN, null);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, null, ws, StructureEvaluationContext.Operation.CREATIVE_BUILD);
        assertFalse(unconstrained.placeBlock(ctx, player));
        ws.update(loaded, BlockPos.ORIGIN, null);
        assertTrue(unconstrained.placeBlock(ctx, player));
        assertEquals(Blocks.STONE.getDefaultState(), loaded.getBlockState(BlockPos.ORIGIN));
        ws.update(loaded, BlockPos.ORIGIN, new StructureMatchSession());
        assertTrue(unconstrained.check(ctx));
    }

    @Test
    void tieredCasingElementRejectsMixedTierWhenUniformRequired() {
        IBlockState iron = Blocks.IRON_BLOCK.getDefaultState();
        IBlockState gold = Blocks.GOLD_BLOCK.getDefaultState();
        ICasingGroup group = CasingDefinition.tieredGroup("test:p18:uniform_tiers", true,
                CasingDefinition.tiered(iron, "t.iron", 1),
                CasingDefinition.tiered(gold, "t.gold", 2));
        TieredCasingElement elem = new TieredCasingElement(group, "test_tier_ch", 0, 2);
        assertEquals(StructureElementCapability.snapshotSafe(), elem.getCapabilities());
        assertThrows(IllegalArgumentException.class, () -> new TieredCasingElement(group, "ch", 3, 2));

        StructureMatchSession session = new StructureMatchSession();
        IBlockAccess snap = Mockito.mock(IBlockAccess.class);
        BlockPos p0 = BlockPos.ORIGIN;
        BlockPos p1 = new BlockPos(1, 0, 0);
        when(snap.getBlockState(p0)).thenReturn(iron);
        when(snap.getBlockState(p1)).thenReturn(gold);

        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(snap, p0, session);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, session, ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        assertTrue(elem.check(ctx));

        ws.updateFromBlockAccess(snap, p1, session);
        assertFalse(elem.check(ctx));
        assertInstanceOf(PatternStringError.class, ws.getError());
    }

    @Test
    void tieredCasingElementPlacesMatchingCandidateStack() {
        IBlockState iron = Blocks.IRON_BLOCK.getDefaultState();
        IBlockState gold = Blocks.GOLD_BLOCK.getDefaultState();
        ICasingGroup group = CasingDefinition.tieredGroup("test:p18:place_tiers", false,
                CasingDefinition.tiered(iron, "t.iron", 1),
                CasingDefinition.tiered(gold, "t.gold", 2));
        TieredCasingElement elem = new TieredCasingElement(group, "test_place_ch");

        StructureGuardTestSupport.TestWorld loaded = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(loaded, false, true, true);
        BlockWorldState ws = new BlockWorldState();
        ws.update(loaded, BlockPos.ORIGIN, null);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, null, ws, StructureEvaluationContext.Operation.CREATIVE_BUILD);
        assertTrue(elem.placeBlock(ctx, player, new ItemStack(Blocks.GOLD_BLOCK)));
        assertEquals(gold, loaded.getBlockState(BlockPos.ORIGIN));
    }
}
