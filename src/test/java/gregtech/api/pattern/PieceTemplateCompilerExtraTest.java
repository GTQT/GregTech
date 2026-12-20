package gregtech.api.pattern;

import gregtech.api.pattern.element.CompiledStructureElement;
import gregtech.api.pattern.element.IStructureElement;
import gregtech.api.util.RelativeDirection;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class PieceTemplateCompilerExtraTest {

    private static IStructureElement<?> mockElement(boolean center) {
        IStructureElement<?> el = Mockito.mock(IStructureElement.class);
        if (center) {
            when(el.isCenter()).thenReturn(true);
        }
        when(el.compile()).thenAnswer(inv -> CompiledStructureElement.compile(el));
        return el;
    }

    @Test
    void setRepeatableValidatesStateAndBoundsAcrossAllOverloads() {
        PieceTemplateCompiler compiler = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK);
        assertThrows(IllegalStateException.class, () -> compiler.setRepeatable(1, 2));
        assertThrows(IllegalStateException.class, () -> compiler.setRepeatable(1, 2, "ch"));
        assertThrows(IllegalArgumentException.class, () -> compiler.setRepeatable(0));
        compiler.aisle("S");
        assertThrows(IllegalArgumentException.class, () -> compiler.setRepeatable(-1, 2));
        assertThrows(IllegalArgumentException.class, () -> compiler.setRepeatable(3, 2));
        assertThrows(IllegalArgumentException.class, () -> compiler.setRepeatable(-1, 2, "ch"));
        assertThrows(IllegalArgumentException.class, () -> compiler.setRepeatable(3, 2, "ch"));
        compiler.setRepeatable(2);
        compiler.whereElement('S', mockElement(true));
        assertArrayEquals(new int[]{2, 2}, compiler.buildPieceTemplate().getAisleRepetitions()[0]);
        compiler.aisle("X").setRepeatable(0, 4, "mid").whereElement('X', mockElement(false));
        PieceTemplate tpl = compiler.buildPieceTemplate(Collections.emptyList());
        assertArrayEquals(new int[]{0, 4}, tpl.getAisleRepetitions()[1]);
        assertEquals("mid", tpl.getAisleChannelNames()[1]);
        assertTrue(tpl.getStructureDescription().isEmpty());
    }

    @Test
    void whereElementValidatesSymbolLengthAndBuildOverloadsHandleDescriptions() {
        PieceTemplateCompiler compiler = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK);
        IStructureElement<?> solid = mockElement(false);
        assertThrows(IllegalArgumentException.class, () -> compiler.whereElement("", solid));
        assertThrows(IllegalArgumentException.class, () -> compiler.whereElement("AB", solid));
        compiler.aisle("A");
        IllegalStateException missing = assertThrows(IllegalStateException.class, compiler::checkMissingPredicates);
        assertTrue(missing.getMessage().contains("A"));
        compiler.whereElement("A", solid);
        PieceTemplate noDesc = compiler.buildPieceTemplate(new int[]{0, 0, 0, 0, 0});
        assertTrue(noDesc.getStructureDescription().isEmpty());
        PieceTemplate emptyDesc = compiler.buildPieceTemplate(new int[]{0, 0, 0, 0, 0}, Collections.emptyList());
        assertTrue(emptyDesc.getStructureDescription().isEmpty());
        PieceTemplate withDesc = compiler.buildPieceTemplate(
                new int[]{0, 0, 0, 0, 0}, Collections.singletonList("info"));
        assertEquals(Collections.singletonList("info"), withDesc.getStructureDescription());
        assertNull(withDesc.getAisleChannelNames()[0]);
    }

    @Test
    void aisleRepeatedCopiesExactRangeAndSpaceDefaultsToAny() {
        PieceTemplateCompiler compiler = new PieceTemplateCompiler(
                RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK);
        PieceTemplate tpl = compiler.aisleRepeated(3, "S ").whereElement('S', mockElement(true))
                .buildPieceTemplate();
        assertArrayEquals(new int[]{3, 3}, tpl.getAisleRepetitions()[0]);
        assertEquals(3, tpl.getMaxExpandedFingerLength());
        assertEquals(2, tpl.getXLength());
    }
}
