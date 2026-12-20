package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.pattern.element.StructureElementPreview;
import gregtech.api.util.RelativeDirection;
import gregtech.common.ConfigHolder;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructureKeysAndEntriesTest {

    @Test
    void pieceKeyValidatesAndImplementsEquality() {
        assertThrows(IllegalArgumentException.class, () -> StructurePieceKey.of(""));
        StructurePieceKey a = StructurePieceKey.of("body");
        StructurePieceKey b = StructurePieceKey.of("body");
        StructurePieceKey c = StructurePieceKey.of("wing");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertEquals(a, a);
        assertNotEquals(a, "body");
        assertNotEquals(a, null);
        assertEquals("body", a.getName());
        assertEquals("body", a.toString());
    }

    @Test
    void previewEntryIsolatesTooltipListAndStructurePieceDefaults() {
        List<String> tips = new ArrayList<>();
        tips.add("line");
        StructureElementPreviewEntry entry = StructureElementPreviewEntry.of(
                StructureElementPreview.empty(), tips);
        tips.add("mutated");
        assertEquals(1, entry.getTooltip().size());

        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        StructurePiece piece = new StructurePiece("core", tpl, new Vec3i(1, 2, 3), OffsetMode.ABSOLUTE, null);
        assertTrue(piece.isActive(StructureActivationContext.empty()));
        assertFalse(piece.hasSnapshotChecker());
        assertEquals(new Vec3i(1, 2, 3), piece.getOffset());
    }

    @Test
    void templatePoolTracksUniqueKeyAndStandaloneHoldersDoNotInflateGlobalRecreations() {
        boolean prevDebug = ConfigHolder.machines.debugStructureCheck;
        ConfigHolder.machines.debugStructureCheck = false;
        try {
            TemplatePool pool = TemplatePool.getInstance();
            String key = "test:p18:pool_" + System.nanoTime();
            int beforeRegs = pool.getStats().getTotalRegistrations();
            int beforeGlobalRec = pool.getStats().getTotalRecreations();
            AtomicInteger calls = new AtomicInteger();
            SoftReferenceHolder<String> holder = pool.registerGeneric(key, () -> "v" + calls.incrementAndGet());
            pool.registerGeneric(key, () -> "ignored");
            assertTrue(pool.isRegistered(key)); assertFalse(pool.isRegistered(key + "_missing"));
            assertEquals(beforeRegs + 1, pool.getStats().getTotalRegistrations());
            assertEquals("v1", holder.get()); assertTrue(pool.evict(key)); assertFalse(holder.isLoaded());
            assertEquals("v2", holder.get());
            assertEquals(beforeGlobalRec + 1, pool.getStats().getTotalRecreations());
            pool.evictAll(); assertFalse(holder.isLoaded());
            SoftReferenceHolder<String> standalone = SoftReferenceHolder.of(() -> "solo");
            standalone.get(); standalone.invalidate(); standalone.get();
            assertEquals(beforeGlobalRec + 1, pool.getStats().getTotalRecreations());
            assertThrows(NullPointerException.class, () -> SoftReferenceHolder.of(null));
        } finally {
            ConfigHolder.machines.debugStructureCheck = prevDebug;
        }
    }

    @Test
    void gatedPieceIsInactiveAndSnapshotFailsWhenValidationFails() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
        StructurePiece gated = new StructurePiece("g", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                ctx -> false, (s, o, or, p, r, sess) -> {
                    sess.getOperationState().requirements.put("k",
                            new StructureMatchCollector.CountRequirement(null, 1, 1, null, null));
                    return true;
                });
        assertFalse(gated.isActive());
        assertFalse(gated.checkOnSnapshot(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN,
                StructureOrientation.of(EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false),
                null, new PieceRuntime(gated)));
    }
}
