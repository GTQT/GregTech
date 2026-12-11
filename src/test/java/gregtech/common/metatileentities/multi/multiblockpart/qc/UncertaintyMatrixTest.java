package gregtech.common.metatileentities.multi.multiblockpart.qc;

import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(HeadlessMteTestExtension.class)
class UncertaintyMatrixTest {

    @Test
    void rejectInvalidPacketAndPersistedSelectionBeforeEitherArrayAccess() {
        int size = 16;
        assertFalse(UncertaintyMatrix.validClick(size, -1, -1));
        assertFalse(UncertaintyMatrix.validClick(size, 0, size));
        assertFalse(UncertaintyMatrix.validClick(size, 0, Integer.MAX_VALUE));
        assertFalse(UncertaintyMatrix.validClick(size, -2, 0));
        assertFalse(UncertaintyMatrix.validClick(size, size, 0));
        assertTrue(UncertaintyMatrix.validClick(size, -1, 0));
        assertTrue(UncertaintyMatrix.validClick(size, 0, size - 1));
        assertTrue(UncertaintyMatrix.validClick(size, size - 1, 0));
    }

    @Test
    void selectingThenSwappingPreservesAllCellValues() {
        short[] cells = { 4, 0, 16 };
        byte selected = UncertaintyMatrix.click(cells, (byte) -1, 2);
        assertEquals(2, selected);
        assertArrayEquals(new short[] { 4, 0, 16 }, cells);
        selected = UncertaintyMatrix.click(cells, selected, 0);
        assertEquals(-1, selected);
        assertArrayEquals(new short[] { 16, 0, 4 }, cells);
        selected = UncertaintyMatrix.click(cells, selected, 1);
        assertEquals(-1, UncertaintyMatrix.click(cells, selected, 1));
        assertArrayEquals(new short[] { 16, 0, 4 }, cells);
    }

    @Test
    void normalizeSelectionClampsOutOfRangeValuesToUnselected() {
        assertEquals((byte) -1, UncertaintyMatrix.normalizeSelection(16, (byte) -2));
        assertEquals((byte) -1, UncertaintyMatrix.normalizeSelection(16, (byte) 16));
        assertEquals((byte) -1, UncertaintyMatrix.normalizeSelection(16, (byte) 99));
        assertEquals((byte) -1, UncertaintyMatrix.normalizeSelection(16, (byte) -1));
        assertEquals((byte) 0, UncertaintyMatrix.normalizeSelection(16, (byte) 0));
        assertEquals((byte) 15, UncertaintyMatrix.normalizeSelection(16, (byte) 15));
    }

    @Test
    void hatchReadFromNbtAndSetterResetCorruptSelection() {
        MetaTileEntityQCUncertaintyHatch hatch = new MetaTileEntityQCUncertaintyHatch(
                new ResourceLocation("gregtech", "qc_uncertainty_test"));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setByte("Selection", (byte) 99);
        hatch.readFromNBT(tag);
        assertEquals((byte) -1, hatch.getSelection());

        hatch.setSelection((byte) 5);
        assertEquals((byte) 5, hatch.getSelection());
        hatch.setSelection((byte) 16);
        assertEquals((byte) -1, hatch.getSelection());
        hatch.setSelection((byte) -3);
        assertEquals((byte) -1, hatch.getSelection());
    }
}
