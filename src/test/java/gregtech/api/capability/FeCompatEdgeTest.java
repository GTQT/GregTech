package gregtech.api.capability;

import gregtech.common.ConfigHolder;

import net.minecraftforge.energy.IEnergyStorage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FeCompatEdgeTest {

    private int previousEuToFeRatio;
    private int previousFeToEuRatio;

    @BeforeEach
    void setUp() {
        previousEuToFeRatio = ConfigHolder.compat.energy.euToFeRatio;
        previousFeToEuRatio = ConfigHolder.compat.energy.feToEuRatio;
        ConfigHolder.compat.energy.euToFeRatio = 4;
        ConfigHolder.compat.energy.feToEuRatio = 3;
    }

    @AfterEach
    void tearDown() {
        ConfigHolder.compat.energy.euToFeRatio = previousEuToFeRatio;
        ConfigHolder.compat.energy.feToEuRatio = previousFeToEuRatio;
    }

    @Test
    void ratioAndSimpleConversionsHandleBoundaries() {
        assertEquals(3, FeCompat.ratio(true));
        assertEquals(4, FeCompat.ratio(false));
        assertEquals(12, FeCompat.toFe(3L, 4));
        assertEquals(12L, FeCompat.toFeLong(3L, 4));
        assertEquals(0, FeCompat.toFeBounded(10L, 0, 100));
        assertEquals(0, FeCompat.toFeBounded(10L, 4, 0));
        assertEquals(0, FeCompat.toFeBounded(-1L, 4, 100));
        assertEquals(3L, FeCompat.toEu(14L, 4));
        assertEquals(0L, FeCompat.toEu(14L, 0));
        assertEquals(0L, FeCompat.toEu(14L, -2));
    }

    @Test
    void insertEuRejectsNonPositiveAmountAndNonPositiveRatio() {
        IEnergyStorage storage = mock(IEnergyStorage.class);
        assertEquals(0L, FeCompat.insertEu(storage, 0L));
        assertEquals(0L, FeCompat.insertEu(storage, -10L));

        ConfigHolder.compat.energy.euToFeRatio = 0;
        assertEquals(0L, FeCompat.insertEu(storage, 10L));
        ConfigHolder.compat.energy.euToFeRatio = -1;
        assertEquals(0L, FeCompat.insertEu(storage, 10L));
    }

    @Test
    void extractEuGuardsZeroOrNegativeRatioAndNegativeStorageReturn() {
        IEnergyStorage storage = mock(IEnergyStorage.class);
        assertEquals(0L, FeCompat.extractEu(storage, 0L));
        assertEquals(0L, FeCompat.extractEu(storage, -5L));

        ConfigHolder.compat.energy.euToFeRatio = 0;
        assertEquals(0L, FeCompat.extractEu(storage, 10L));
        ConfigHolder.compat.energy.euToFeRatio = 4;

        when(storage.extractEnergy(16, true)).thenReturn(16);
        when(storage.extractEnergy(16, false)).thenReturn(-8);
        assertEquals(0L, FeCompat.extractEu(storage, 4L));

        when(storage.extractEnergy(anyInt(), eq(false))).thenReturn(12);
        assertEquals(3L, FeCompat.extractEu(storage, 4L));
    }
}
