package gregtech.api.pattern;

import gregtech.api.pattern.element.AutoPlaceEnvironment;
import gregtech.api.pattern.element.IItemSource;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.ChainElement;
import gregtech.api.pattern.element.impl.ChoiceElement;

import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.EnumSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StructureElementsChainChoiceTest {

    @SuppressWarnings("unchecked")
    @Test
    void survivalPlaceBlockPreProbesAllBranchesAndSkipsAlreadyValidLaterBranch() {
        IStructureElement<Object> first = Mockito.mock(IStructureElement.class);
        IStructureElement<Object> second = Mockito.mock(IStructureElement.class);
        when(first.check(any())).thenReturn(false);
        when(second.check(any())).thenReturn(true);

        ChainElement chain = new ChainElement(first, second);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.SURVIVAL_BUILD);
        AutoPlaceEnvironment env = AutoPlaceEnvironment.create(IItemSource.empty(), null);

        assertEquals(IStructureElement.PlaceResult.SKIP, chain.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        verify(first, never()).survivalPlaceBlock(any(), any(), any());
    }

    @SuppressWarnings("unchecked")
    @Test
    void survivalPlaceBlockResolvesRejectContinueAndRejectAndAccept() {
        IStructureElement<Object> a = Mockito.mock(IStructureElement.class);
        IStructureElement<Object> b = Mockito.mock(IStructureElement.class);
        when(a.survivalPlaceBlock(any(), any(), any())).thenAnswer(inv -> {
            ((StructureEvaluationContext<?>) inv.getArgument(0)).getSession().getOperationState().counts.put("tx", 1);
            return IStructureElement.PlaceResult.REJECT_CONTINUE;
        });
        when(b.survivalPlaceBlock(any(), any(), any())).thenReturn(IStructureElement.PlaceResult.REJECT);
        ChainElement chain = new ChainElement(a, b);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.SURVIVAL_BUILD);
        AutoPlaceEnvironment env = AutoPlaceEnvironment.create(IItemSource.empty(), null);
        assertEquals(IStructureElement.PlaceResult.REJECT, chain.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        assertFalse(ws.getSession().getOperationState().counts.containsKey("tx"));
        when(b.survivalPlaceBlock(any(), any(), any())).thenReturn(IStructureElement.PlaceResult.REJECT_CONTINUE);
        assertEquals(IStructureElement.PlaceResult.REJECT_CONTINUE, chain.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        assertFalse(ws.getSession().getOperationState().counts.containsKey("tx"));
        when(b.survivalPlaceBlock(any(), any(), any())).thenAnswer(inv -> {
            ((StructureEvaluationContext<?>) inv.getArgument(0)).getSession().getOperationState().counts.put("ok", 1);
            return IStructureElement.PlaceResult.ACCEPT;
        });
        assertEquals(IStructureElement.PlaceResult.ACCEPT, chain.survivalPlaceBlock(ctx, ItemStack.EMPTY, env));
        assertEquals(Integer.valueOf(1), ws.getSession().getOperationState().counts.get("ok"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void constructorGuardsHintResultAndChoiceElementCollectRequirements() {
        assertThrows(IllegalArgumentException.class, ChainElement::new);
        assertThrows(NullPointerException.class, () -> new ChainElement((IStructureElement[]) null));
        assertThrows(NullPointerException.class, () -> new ChainElement((IStructureElement) null));
        IStructureElement<Object> a = Mockito.mock(IStructureElement.class);
        IStructureElement<Object> b = Mockito.mock(IStructureElement.class);
        when(a.getCapabilities()).thenReturn(EnumSet.of(StructureElementCapability.LIVE_MATCH));
        when(b.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
        when(a.getPreview()).thenReturn(StructureElementPreview.empty());
        when(b.getPreview()).thenReturn(StructureElementPreview.empty());
        when(a.spawnHintWithResult(any())).thenReturn(
                StructureHintRenderResult.skipped(StructureHintRenderResult.Source.CONTEXT));
        when(b.spawnHintWithResult(any())).thenReturn(
                StructureHintRenderResult.rendered(StructureHintRenderResult.Source.CONTEXT));
        ChainElement chain = new ChainElement(a, b);
        assertEquals(Collections.singleton(StructureElementCapability.LIVE_MATCH), chain.getCapabilities());
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.HINT);
        assertTrue(chain.spawnHintWithResult(ctx).rendered());
        ChoiceElement choice = new ChoiceElement(a, b);
        choice.collectRequirements(ctx);
        verify(a).collectRequirements(ctx);
        verify(b).collectRequirements(ctx);
        assertFalse(choice.hasExplicitIncrementalContract());
    }
}
