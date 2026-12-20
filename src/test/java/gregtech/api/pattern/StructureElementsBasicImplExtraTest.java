package gregtech.api.pattern;

import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.impl.BlockElement;
import gregtech.api.pattern.element.impl.BlockPredicateElement;
import gregtech.api.pattern.element.impl.TieredElement;
import gregtech.api.util.BlockInfo;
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

import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureElementsBasicImplExtraTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    void blockElementPlaceBlockHandlesEmptyNullWorldEmptyStackAndFallback() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState iron = Blocks.IRON_BLOCK.getDefaultState();
        BlockElement element = new BlockElement(stone, iron);
        BlockElement empty = new BlockElement();
        StructureGuardTestSupport.TestWorld loaded = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(loaded, false, true, true);
        BlockWorldState ws = new BlockWorldState();
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, null, ws, StructureEvaluationContext.Operation.CREATIVE_BUILD);

        ws.update(null, BlockPos.ORIGIN, null);
        assertFalse(element.placeBlock(ctx, player));
        assertFalse(element.placeBlock(ctx, player, ItemStack.EMPTY));
        ws.update(loaded, BlockPos.ORIGIN, null);
        assertFalse(empty.placeBlock(ctx, player));
        assertFalse(empty.placeBlock(ctx, player, ItemStack.EMPTY));
        assertTrue(element.placeBlock(ctx, player));
        assertEquals(stone, loaded.getBlockState(BlockPos.ORIGIN));
        assertTrue(element.placeBlock(ctx, player, new ItemStack(Blocks.DIAMOND_BLOCK)));
        assertEquals(stone, loaded.getBlockState(BlockPos.ORIGIN));
        ws.update(new HeadlessServerWorld(), BlockPos.ORIGIN, null);
        assertFalse(element.placeBlock(ctx, player, ItemStack.EMPTY));
    }

    @Test
    void blockPredicateElementNullAndEmptyCandidatesAndGuards() {
        BlockPredicateElement noCands = new BlockPredicateElement(s -> false, null);
        assertEquals(StructureElementCapability.snapshotSafe(), noCands.getCapabilities());
        assertTrue(noCands.getPreview().isEmpty());
        assertEquals(0, noCands.getCandidates().length);

        BlockPredicateElement nullSupplierResult = new BlockPredicateElement(s -> false, () -> null);
        assertEquals(0, nullSupplierResult.getCandidates().length);

        StructureGuardTestSupport.TestWorld loaded = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(loaded, false, true, true);
        BlockWorldState ws = new BlockWorldState();
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, null, ws, StructureEvaluationContext.Operation.CREATIVE_BUILD);
        ws.update(null, BlockPos.ORIGIN, null);
        assertFalse(noCands.placeBlock(ctx, player));
        ws.update(new HeadlessServerWorld(), BlockPos.ORIGIN, null);
        assertFalse(noCands.placeBlock(ctx, player, ItemStack.EMPTY));
        ws.update(loaded, BlockPos.ORIGIN, null);
        assertFalse(noCands.placeBlock(ctx, player));

        BlockPredicateElement onlyNulls = new BlockPredicateElement(s -> false,
                () -> new BlockInfo[]{null, new BlockInfo((IBlockState) null)});
        assertFalse(onlyNulls.placeBlock(ctx, player));
    }

    @Test
    void blockPredicateElementPlacesFirstValidMatchedOrFallback() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState iron = Blocks.IRON_BLOCK.getDefaultState();
        BlockPredicateElement pred = new BlockPredicateElement(
                s -> Objects.equals(s, stone),
                () -> new BlockInfo[]{null, new BlockInfo((IBlockState) null), new BlockInfo(stone), new BlockInfo(iron)});
        assertFalse(pred.getPreview().isEmpty());

        StructureGuardTestSupport.TestWorld loaded = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(loaded, false, true, true);
        BlockWorldState ws = new BlockWorldState();
        ws.update(loaded, BlockPos.ORIGIN, null);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, null, ws, StructureEvaluationContext.Operation.CREATIVE_BUILD);

        assertTrue(pred.placeBlock(ctx, player));
        assertEquals(stone, loaded.getBlockState(BlockPos.ORIGIN));
        assertTrue(pred.placeBlock(ctx, player, new ItemStack(Blocks.IRON_BLOCK)));
        assertEquals(iron, loaded.getBlockState(BlockPos.ORIGIN));
        assertTrue(pred.placeBlock(ctx, player, new ItemStack(Blocks.GOLD_BLOCK)));
        assertEquals(stone, loaded.getBlockState(BlockPos.ORIGIN));
    }

    @Test
    void tieredElementHandlesNullCandidatesCloningPreviewAndMatching() {
        assertThrows(NullPointerException.class, () -> new TieredElement(null, "tier"));
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState iron = Blocks.IRON_BLOCK.getDefaultState();
        BlockWorldState ws = new BlockWorldState();
        IBlockAccess snap = Mockito.mock(IBlockAccess.class);
        when(snap.getBlockState(BlockPos.ORIGIN)).thenReturn(iron);
        ws.updateFromBlockAccess(snap, BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);

        TieredElement nullCands = new TieredElement(() -> null, "tier");
        assertFalse(nullCands.check(ctx));
        assertEquals(0, nullCands.getCandidates().length);

        BlockInfo[] raw = new BlockInfo[]{null, new BlockInfo(stone), new BlockInfo(iron)};
        TieredElement tiered = new TieredElement(() -> raw, "tier_ch");
        assertTrue(tiered.check(ctx));
        assertNotSame(raw, tiered.getCandidates());
        assertEquals(3, tiered.getCandidates().length);
        assertEquals("tier_ch", tiered.getPreview().getCommon().get(0).getChannelName());
    }
}
