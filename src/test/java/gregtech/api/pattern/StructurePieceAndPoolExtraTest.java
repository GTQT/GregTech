package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;
import gregtech.common.ConfigHolder;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.IBlockAccess;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class StructurePieceAndPoolExtraTest {

    private static PieceTemplate singleTemplate() {
        IStructureElement<?> center = Mockito.mock(IStructureElement.class);
        when(center.isCenter()).thenReturn(true);
        when(center.compile()).thenAnswer(inv -> CompiledStructureElement.compile(center));
        return new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("S").whereElement('S', center).buildPieceTemplate();
    }

    @Test
    void structurePieceConstructorsConditionsAndSnapshotEntryPointWork() {
        PieceTemplate tpl = singleTemplate();
        StructureOrientation north = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false);
        StructurePiece rel = new StructurePiece("rel", tpl, new Vec3i(1, 0, 0), ctx -> false);
        assertTrue(rel.isConditional());
        assertEquals(OffsetMode.RELATIVE, rel.getOffsetMode());
        assertFalse(rel.isActive());
        assertFalse(rel.isActive(StructureActivationContext.empty()));
        assertFalse(rel.checkOnSnapshot(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, north, null,
                new PieceRuntime(rel)));
        StructurePiece abs = new StructurePiece("abs", tpl, new Vec3i(2, 3, 4), OffsetMode.ABSOLUTE);
        assertFalse(abs.isConditional());
        assertNull(abs.getCondition());
        assertSame(tpl, abs.getTemplate());
        assertEquals("abs", abs.getName());
        assertTrue(abs.isActive());
        assertTrue(abs.isActive(StructureActivationContext.empty()));
        assertTrue(abs.isToolingVisible());
        assertFalse(abs.isOptional());
        assertEquals(new BlockPos(2, 3, 4), abs.getCenterPos(BlockPos.ORIGIN, north, null));
        StructurePiece ok = new StructurePiece("ok", tpl, Vec3i.NULL_VECTOR, OffsetMode.ABSOLUTE,
                null, (s, o, orient, p, r, session) -> true, false, true);
        assertTrue(ok.checkOnSnapshot(Mockito.mock(IBlockAccess.class), BlockPos.ORIGIN, north, null,
                new PieceRuntime(ok)));
    }

    @Test
    void templatePoolDebugLoggingEvictAllEvictMissingAndStatsToStringWork() {
        boolean prevDebug = ConfigHolder.machines.debugStructureCheck;
        ConfigHolder.machines.debugStructureCheck = true;
        try {
            TemplatePool pool = TemplatePool.getInstance();
            String key = "test:p18:extra_" + System.nanoTime();
            SoftReferenceHolder<String> holder = pool.registerGeneric(key, () -> "val");
            assertEquals("val", holder.get());
            assertFalse(pool.evict("test:p18:missing_" + System.nanoTime()));
            pool.evictAll();
            assertEquals("val", holder.get());
            TemplatePool.onHolderRecreated();
            TemplatePool.PoolStats stats = pool.getStats();
            assertTrue(stats.getRegistered() >= 1);
            assertTrue(stats.getLoaded() >= 1);
            assertTrue(stats.getPerTemplateTotalRecreations() >= 1L);
            String text = stats.toString();
            assertTrue(text.contains("TemplatePool[registered=" + stats.getRegistered()));
            assertTrue(text.contains("recreations=" + stats.getTotalRecreations() + "]"));
            ConfigHolder.machines.debugStructureCheck = false;
            pool.evictAll();
            assertTrue(pool.evict(key));
        } finally {
            ConfigHolder.machines.debugStructureCheck = prevDebug;
        }
    }
}
