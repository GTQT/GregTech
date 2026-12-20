package gregtech.api.metatileentity;

import gregtech.api.metatileentity.IVoidable.VoidingMode;
import gregtech.api.metatileentity.interfaces.IPollution;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class VoidableAndPollutionDefaultsTest {

    @Test
    void voidableDefaultsReturnMinusOneAndExposeAllModes() {
        IVoidable voidable = new IVoidable() {
            @Override public boolean canVoidRecipeItemOutputs() { return true; }
            @Override public boolean canVoidRecipeFluidOutputs() { return false; }
        };

        assertEquals(-1, voidable.getItemOutputLimit());
        assertEquals(-1, voidable.getFluidOutputLimit());
        assertArrayEquals(VoidingMode.values(), VoidingMode.VALUES);
        assertEquals("gregtech.gui.multiblock_no_voiding", VoidingMode.VOID_NONE.getName());
        assertEquals("gregtech.gui.multiblock_item_voiding", VoidingMode.VOID_ITEMS.getName());
        assertEquals("gregtech.gui.multiblock_fluid_voiding", VoidingMode.VOID_FLUIDS.getName());
        assertEquals("gregtech.gui.multiblock_item_fluid_voiding", VoidingMode.VOID_BOTH.getName());
    }

    @Test
    void pollutionDefaultsReturnZeroAndDelegateOneSecondEmission() {
        double[] recordedAmount = new double[1];
        int[] recordedTicks = new int[1];
        IPollution emitter = (amount, ticks) -> {
            recordedAmount[0] = amount;
            recordedTicks[0] = ticks;
        };

        assertEquals(0.0, emitter.getPollutionPerSecond(), 1e-12);
        emitter.pollution(12.5);
        assertEquals(12.5, recordedAmount[0], 1e-12);
        assertEquals(20, recordedTicks[0]);
        emitter.pollution(3.25, 40);
        assertEquals(3.25, recordedAmount[0], 1e-12);
        assertEquals(40, recordedTicks[0]);
    }
}
