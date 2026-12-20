package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class PieceTemplateAndCompilerTest {

    private static IStructureElement<?> mockElement(boolean center) {
        IStructureElement<?> el = Mockito.mock(IStructureElement.class);
        if (center) {
            when(el.isCenter()).thenReturn(true);
        }
        when(el.compile()).thenAnswer(inv -> CompiledStructureElement.compile(el));
        return el;
    }

    @Test
    void compilerValidatesOrthogonalAxesAndRectangularRows() {
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.LEFT, RelativeDirection.BACK));
        PieceTemplateCompiler compiler = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK);
        assertThrows(IllegalArgumentException.class, () -> compiler.aisle());
        assertThrows(IllegalArgumentException.class, () -> compiler.aisle(""));
        assertThrows(IllegalArgumentException.class, () -> compiler.aisle((String) null));
        assertThrows(IllegalArgumentException.class, () -> compiler.aisleRepeated(0, "A"));
        compiler.aisle("AA", "BB");
        assertThrows(IllegalArgumentException.class, () -> compiler.aisle("AA"));
        assertThrows(IllegalArgumentException.class, () -> compiler.aisle("AA", "B"));
        assertThrows(IllegalArgumentException.class, () -> compiler.aisle("AA", null));
        RelativeDirection[] dir = compiler.getStructureDir();
        dir[0] = RelativeDirection.DOWN;
        assertEquals(RelativeDirection.RIGHT, compiler.getStructureDir()[0]);
    }

    @Test
    void templateClonesInputsValidatesMarginAndComputesAabbForAllHorizontals() {
        IStructureElement<?> center = mockElement(true);
        IStructureElement<?> other = mockElement(false);
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("SS", "SX").aisle("XX", "XX").setRepeatable(1, 3, "len")
                .whereElement("S", center).whereElement('X', other)
                .buildPieceTemplate(Collections.singletonList("desc"));
        assertEquals(2, tpl.getXLength());
        assertEquals(2, tpl.getYLength());
        assertEquals(2, tpl.getZLength());
        assertEquals(4, tpl.getMaxExpandedFingerLength());
        assertEquals(Collections.singletonList("desc"), tpl.getStructureDescription());
        assertArrayEquals(new int[]{1, 3}, tpl.getAisles()[1].toRangeArray());
        assertTrue(tpl.getCenterOffset().isSynthetic());
        int[][] reps = tpl.getAisleRepetitions();
        assertArrayEquals(new int[]{1, 1}, reps[0]);
        assertArrayEquals(new int[]{1, 3}, reps[1]);
        reps[0][0] = 99;
        assertEquals(1, tpl.getAisleRepetitions()[0][0]);
        String[] chs = tpl.getAisleChannelNames();
        assertNull(chs[0]);
        assertEquals("len", chs[1]);
        chs[1] = "mut";
        assertEquals("len", tpl.getAisleChannelNames()[1]);
    }

    @Test
    void templateComputesExactAabbForAllHorizontalsAndHandlesRepeats() {
        PieceTemplate tpl = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK)
                .aisle("SX").aisle("XX").setRepeatable(1, 3, "len")
                .whereElement('S', mockElement(true)).whereElement('X', mockElement(false))
                .buildPieceTemplate();
        BlockPos origin = new BlockPos(5, 5, 5);
        for (EnumFacing facing : EnumFacing.HORIZONTALS) {
            for (boolean flipped : new boolean[]{false, true}) {
                StructureOrientation orient = StructureOrientation.of(facing, facing, EnumFacing.UP, flipped, true);
                assertThrows(IllegalArgumentException.class, () -> tpl.computeWorldAABB(BlockPos.ORIGIN, orient, -1));
                BlockPos[] aabb = tpl.computeWorldAABB(origin, orient, 1);
                BlockPos far = origin.add(RelativeDirection.setActualRelativeOffset(
                        1, 0, 3, facing, EnumFacing.UP, flipped, tpl.getStructureDir()));
                assertTrue(aabb[0].getX() <= far.getX() - 1 && aabb[1].getX() >= far.getX() + 1);
                assertTrue(aabb[0].getY() == 4 && aabb[1].getY() == 6);
                assertTrue(aabb[0].getZ() <= far.getZ() - 1 && aabb[1].getZ() >= far.getZ() + 1);
            }
        }
    }

    @Test
    void templateRejectsInvalidDimensionsAndMissingCenter() {
        IStructureElement<?> solid = Mockito.mock(IStructureElement.class);
        IStructureElement<?>[][][] elems = new IStructureElement<?>[][][]{{{solid}}};
        RelativeDirection[] dirs = new RelativeDirection[]{
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK};
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplate(
                elems, new RelativeDirection[]{RelativeDirection.RIGHT}, new int[][]{{1, 1}}, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplate(
                elems, dirs, new int[0][0], null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplate(
                elems, dirs, new int[][]{null}, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplate(
                elems, dirs, new int[][]{{1}}, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplate(
                elems, dirs, new int[][]{{-1, 1}}, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplate(
                elems, dirs, new int[][]{{2, 1}}, null, null, null));
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplate(
                elems, dirs, new int[][]{{1, 1}}, null, new int[]{0, 0}, null));
        assertThrows(IllegalArgumentException.class, () -> new PieceTemplate(
                elems, dirs, new int[][]{{1, 1}}, null, null, null));
    }

    @Test
    void templateHandlesNullSlotsShortChannelsAndZeroSizes() {
        RelativeDirection[] dirs = new RelativeDirection[]{
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK};
        StructureOrientation north = StructureOrientation.of(
                EnumFacing.NORTH, EnumFacing.NORTH, EnumFacing.UP, false, false);
        PieceTemplate withNull = new PieceTemplate(
                new IStructureElement<?>[][][]{{{null, mockElement(true)}}}, dirs, new int[][]{{0, 0}},
                new String[0], null, null);
        assertEquals(1, withNull.getCenterOffset().x());
        assertNull(withNull.getAisleChannelNames()[0]);
        assertEquals(new BlockPos(-2, -2, -2), withNull.computeWorldAABB(BlockPos.ORIGIN, north, 2)[0]);
        PieceTemplate noRows = new PieceTemplate(
                new IStructureElement<?>[1][0][0], dirs, new int[][]{{1, 1}}, null, new int[]{0, 0, 0, 0, 0}, null);
        assertEquals(0, noRows.getXLength());
        assertEquals(new BlockPos(2, 2, 2), noRows.computeWorldAABB(BlockPos.ORIGIN, north, 2)[1]);
        PieceTemplate.AisleDef a1 = new PieceTemplate.AisleDef(1, 2, "h");
        PieceTemplate.AisleDef a2 = new PieceTemplate.AisleDef(1, 2, "h");
        assertEquals(a1, a2); assertEquals(a1.hashCode(), a2.hashCode()); assertNotEquals(a1, "x");
        assertEquals(a1.toString(), a2.toString());
        PieceTemplate.CenterOffset c1 = new PieceTemplate.CenterOffset(1, 2, 3, 4, 5);
        PieceTemplate.CenterOffset c2 = new PieceTemplate.CenterOffset(1, 2, 3, 4, 5);
        assertEquals(c1, c2); assertEquals(c1.hashCode(), c2.hashCode()); assertNotEquals(c1, "x");
        assertEquals(c1.toString(), c2.toString());
    }
}
