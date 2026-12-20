package gregtech.api.pattern;

import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementCapability;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.pattern.element.impl.CountedElement;
import gregtech.api.util.BlockInfo;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StructureElementsCountedImplTest {

    @SuppressWarnings("unchecked")
    @Test
    void constructorValidatesBoundsAndPreviewGroupsAreIdempotent() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        StructureElementPreview basePreview = StructureElementPreview.builder()
                .common(() -> new BlockInfo[0])
                .common(() -> new BlockInfo[0])
                .build();
        when(delegate.getPreview()).thenReturn(basePreview);
        when(delegate.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());

        assertThrows(NullPointerException.class, () -> new CountedElement(null, 0, -1, 0, -1, -1));
        assertThrows(IllegalArgumentException.class, () -> new CountedElement(delegate, 3, 2, 0, -1, -1));
        assertThrows(IllegalArgumentException.class, () -> new CountedElement(delegate, 0, -1, 2, 1, -1));

        CountedElement counted = new CountedElement(delegate, 1, 2, 0, 1, 1);
        StructureElementPreview p1 = counted.getPreview();
        StructureElementPreview p2 = counted.getPreview();
        assertEquals(p1.getLimited(), p2.getLimited());
        assertSame(p1, p2);
        assertEquals(2, p1.getLimited().size());
        assertEquals(1, counted.getMinGlobalCount());
        assertEquals(2, counted.getMaxGlobalCount());
        assertEquals(0, counted.getMinLayerCount());
        assertEquals(1, counted.getMaxLayerCount());
    }

    @SuppressWarnings("unchecked")
    @Test
    void matchDelegatesToDelegateMatchAndEnforcesMaxGlobalWithRollback() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        when(delegate.match(any())).thenReturn(true);
        when(delegate.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());
        when(delegate.getDependencies()).thenReturn(Collections.emptySet());
        when(delegate.getIncrementalSupport()).thenReturn(StructureIncrementalSupport.TYPED_CONTRIBUTION);
        when(delegate.hasExplicitIncrementalContract()).thenReturn(true);

        CountedElement counted = new CountedElement(delegate, 1, 1, 0, -1, -1);
        StructureMatchSession session = new StructureMatchSession();
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, session);
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, session, ws, StructureEvaluationContext.Operation.MATCH_SNAPSHOT);

        assertTrue(counted.match(ctx));
        verify(delegate).match(any());
        assertFalse(counted.match(ctx));
        assertInstanceOf(CountLimitError.class, ws.getError());
    }

    @SuppressWarnings("unchecked")
    @Test
    void getPreviewWithContextDelegatesToDelegateContextPreview() {
        IStructureElement<Object> delegate = Mockito.mock(IStructureElement.class);
        StructureElementPreview ctxPreview = StructureElementPreview.builder()
                .common(() -> new BlockInfo[0]).build();
        when(delegate.getPreview(any())).thenReturn(ctxPreview);
        when(delegate.getCapabilities()).thenReturn(StructureElementCapability.snapshotSafe());

        CountedElement counted = new CountedElement(delegate, 0, 2, 0, -1, -1);
        BlockWorldState ws = new BlockWorldState();
        ws.updateFromBlockAccess(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, new StructureMatchSession());
        StructureEvaluationContext<Object> ctx = new StructureEvaluationContext<>()
                .update(null, ws.getSession(), ws, StructureEvaluationContext.Operation.PREVIEW);

        assertEquals(1, counted.getPreview(ctx).getLimited().size());
        verify(delegate).getPreview(any());
    }
}
