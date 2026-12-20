package gregtech.api.pattern;

import gregtech.api.pattern.element.AutoPlaceEnvironment;
import gregtech.api.pattern.element.IItemSource;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.IStructureElementNoPlacement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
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

import java.util.Collections;
import java.util.Objects;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureElementsBasicImplTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    void blockElementUsesEqualsCopiesInputsAndGuardsUnloadedWorld() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState iron = Blocks.IRON_BLOCK.getDefaultState();
        IBlockState[] raw = new IBlockState[]{stone, iron};
        BlockElement element = new BlockElement(raw);
        raw[0] = iron;

        assertThrows(NullPointerException.class, () -> new BlockElement((IBlockState[]) null));
        assertThrows(NullPointerException.class, () -> new BlockElement(stone, null));
        assertEquals(StructureElementCapability.snapshotSafe(), element.getCapabilities());

        BlockWorldState ws = new BlockWorldState();
        IBlockAccess snap = Mockito.mock(IBlockAccess.class);
        when(snap.getBlockState(BlockPos.ORIGIN)).thenReturn(stone);
        ws.updateFromBlockAccess(snap, BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        assertTrue(element.check(ctx));

        StructureGuardTestSupport.TestWorld loaded = StructureGuardTestSupport.createWorld();
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(loaded, false, true, true);
        ws.update(new HeadlessServerWorld(), BlockPos.ORIGIN, null);
        assertFalse(element.placeBlock(ctx, player));
        ws.update(loaded, BlockPos.ORIGIN, null);
        assertTrue(element.placeBlock(ctx, player, new ItemStack(Blocks.IRON_BLOCK)));
        assertEquals(iron, loaded.getBlockState(BlockPos.ORIGIN));
    }

    @Test
    void blockPredicateAndTieredElementMatchAndValidateBounds() {
        IBlockState stone = Blocks.STONE.getDefaultState();
        BlockPredicateElement pred = new BlockPredicateElement(s -> Objects.equals(s, stone),
                () -> new BlockInfo[0]);
        assertThrows(NullPointerException.class, () -> new BlockPredicateElement(null, () -> null));

        TieredElement tiered = new TieredElement(
                () -> new BlockInfo[]{new BlockInfo(Blocks.IRON_BLOCK.getDefaultState())}, "tier");
        assertEquals(StructureElementCapability.snapshotSafe(), tiered.getCapabilities());
        BlockWorldState ws = new BlockWorldState();
        IBlockAccess snap = Mockito.mock(IBlockAccess.class);
        when(snap.getBlockState(BlockPos.ORIGIN)).thenReturn(stone);
        ws.updateFromBlockAccess(snap, BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);
        assertTrue(pred.check(ctx));
        assertFalse(tiered.check(ctx));
    }

    @Test
    void noPlacementElementReturnsSkipWhenMatchedAndRejectContinueOtherwise() {
        IStructureElementNoPlacement<Object> elem = new IStructureElementNoPlacement<>() {
            @Override public boolean check(StructureEvaluationContext<Object> context) {
                return context.getPos().getY() == 0;
            }
            @Override public BlockInfo[] getCandidates() { return new BlockInfo[0]; }
            @Override public StructureElementPreview getPreview() { return StructureElementPreview.empty(); }
            @Override public boolean hasExplicitIncrementalContract() { return true; }
            @Override public StructureIncrementalSupport getIncrementalSupport() {
                return StructureIncrementalSupport.MATCH_ONLY;
            }
            @Override public Set<StructureDependency> getDependencies() { return Collections.emptySet(); }
        };
        BlockWorldState ws = new BlockWorldState();
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, null, ws, StructureEvaluationContext.Operation.SURVIVAL_BUILD);
        AutoPlaceEnvironment env = AutoPlaceEnvironment.create(IItemSource.empty(), null);
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, null);
        assertEquals(IStructureElement.PlaceResult.SKIP, elem.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), new BlockPos(0, 1, 0), null);
        assertEquals(IStructureElement.PlaceResult.REJECT_CONTINUE,
                elem.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        assertEquals(Collections.emptyList(), elem.getPreview().getCommon());
    }

    @Test
    void noPlacementDefaultsStripPlacementAndReturnSelf() {
        IStructureElementNoPlacement<Object> elem = new IStructureElementNoPlacement<Object>() {
            @Override public boolean check(StructureEvaluationContext<Object> context) { return false; }
            @Override public BlockInfo[] getCandidates() { return new BlockInfo[0]; }
            @Override public StructureElementPreview getPreview() { return StructureElementPreview.empty(); }
            @Override public boolean hasExplicitIncrementalContract() { return true; }
            @Override public StructureIncrementalSupport getIncrementalSupport() {
                return StructureIncrementalSupport.MATCH_ONLY;
            }
            @Override public Set<StructureDependency> getDependencies() { return Collections.emptySet(); }
        };
        StructureGuardTestSupport.TestPlayer player = StructureGuardTestSupport.createPlayer(
                StructureGuardTestSupport.createWorld(), false, true, true);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>();
        AutoPlaceEnvironment env = AutoPlaceEnvironment.create(IItemSource.empty(), null);
        assertEquals(StructureElementCapability.withoutPlacement(StructureElementCapability.standard()),
                elem.getCapabilities());
        assertFalse(elem.placeBlock(ctx, player));
        assertEquals(null, elem.getBlocksToPlace(ctx, ItemStack.EMPTY, env));
        assertEquals(elem, elem.noPlacement());
    }
}
