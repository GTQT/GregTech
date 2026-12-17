package gregtech.api.mui.widget;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GhostSlotGridMatrixTest {

    @Test
    void buildsFourMutableRowsFor33IntegratedCircuitsWithoutOutOfBounds() {
        List<Integer> visited = new ArrayList<>();
        List<List<Integer>> matrix = GhostCircuitSlotWidget.buildOptionMatrix(9, 33, index -> {
            assertTrue(index >= 0 && index < 33, "Index out of bounds: " + index);
            visited.add(index);
            return index;
        });

        assertEquals(4, matrix.size());
        assertEquals(9, matrix.get(0).size());
        assertEquals(9, matrix.get(1).size());
        assertEquals(9, matrix.get(2).size());
        assertEquals(6, matrix.get(3).size());
        assertEquals(33, visited.size());
        assertEquals(0, visited.get(0));
        assertEquals(32, visited.get(32));

        // ModularUI 3.1.6 Grid#sanitizeMatrix pads short trailing rows with null in-place.
        matrix.get(3).add(null);
        assertEquals(7, matrix.get(3).size());
    }

    @Test
    void buildsThreeMutableRowsFor26ShapeMoldsWithoutOutOfBounds() {
        List<Integer> visited = new ArrayList<>();
        List<List<Integer>> matrix = GhostCircuitSlotWidget.buildOptionMatrix(9, 26, index -> {
            assertTrue(index >= 0 && index < 26, "Index out of bounds: " + index);
            visited.add(index);
            return index;
        });

        assertEquals(3, matrix.size());
        assertEquals(9, matrix.get(0).size());
        assertEquals(9, matrix.get(1).size());
        assertEquals(8, matrix.get(2).size());
        assertEquals(26, visited.size());
        assertEquals(25, visited.get(25));

        matrix.get(2).add(null);
        assertEquals(9, matrix.get(2).size());
    }

    @Test
    void handlesExactMultiplesZeroAndRejectsInvalidArguments() {
        List<List<Integer>> exact = GhostCircuitSlotWidget.buildOptionMatrix(9, 18, index -> index);
        assertEquals(2, exact.size());
        assertEquals(9, exact.get(0).size());
        assertEquals(9, exact.get(1).size());

        List<List<Integer>> empty = GhostCircuitSlotWidget.buildOptionMatrix(9, 0, index -> index);
        assertTrue(empty.isEmpty());

        assertThrows(IllegalArgumentException.class,
                () -> GhostCircuitSlotWidget.buildOptionMatrix(0, 10, index -> index));
        assertThrows(IllegalArgumentException.class,
                () -> GhostCircuitSlotWidget.buildOptionMatrix(9, -1, index -> index));
    }
}
