package gregtech.api.capability.impl;

import gregtech.api.capability.IEnergyContainer;

import net.minecraft.util.EnumFacing;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnergyContainerListPropertyTest {

    @Property(tries = 120)
    void insertAndExtractConserveTotalEnergyAcrossMultipleContainers(
            @ForAll @IntRange(min = 0, max = 5) int count,
            @ForAll @LongRange(min = 0L, max = 10_000L) long capEach,
            @ForAll @LongRange(min = 0L, max = 50_000L) long request) {
        List<IEnergyContainer> backing = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            backing.add(new SimpleContainer(capEach, capEach / 2L));
        }
        EnergyContainerList list = new EnergyContainerList(backing);
        long before = list.getEnergyStored();

        long inserted = list.insertEnergy(request);
        assertEquals(inserted, list.getEnergyStored() - before);
        long afterInsert = list.getEnergyStored();

        long extracted = list.extractEnergy(request);
        assertEquals(extracted, afterInsert - list.getEnergyStored());
        assertTrue(list.getEnergyStored() >= 0L && list.getEnergyStored() <= list.getEnergyCapacity());
    }

    @Property(tries = 100)
    void changeEnergyRespectsSignedDirectionAndNeverWraps(
            @ForAll @LongRange(min = 0L, max = 10_000L) long capA,
            @ForAll @LongRange(min = 0L, max = 10_000L) long capB,
            @ForAll long delta) {
        EnergyContainerList list = new EnergyContainerList(Arrays.asList(
                new SimpleContainer(capA, capA / 2L),
                new SimpleContainer(capB, capB / 2L)));
        long before = list.getEnergyStored();

        long moved = list.changeEnergy(delta);
        if (delta == 0L) {
            assertEquals(0L, moved);
        } else if (delta > 0L) {
            assertTrue(moved >= 0L && moved <= delta);
        } else {
            assertTrue(moved <= 0L && moved >= delta);
        }
        assertEquals(before + moved, list.getEnergyStored());
    }

    @Test
    void overReturningContainerDoesNotCauseNegativeRemainingOrNegativeTotal() {
        IEnergyContainer greedy = mock(IEnergyContainer.class);
        IEnergyContainer second = mock(IEnergyContainer.class);
        when(greedy.insertEnergy(10L)).thenReturn(25L);
        when(greedy.extractEnergy(10L)).thenReturn(25L);
        EnergyContainerList list = new EnergyContainerList(Arrays.asList(greedy, second));

        assertEquals(10L, list.insertEnergy(10L));
        assertEquals(10L, list.extractEnergy(10L));
    }

    @Test
    void tracksHighestInputVoltageCountAndFlagsAndToString() {
        IEnergyContainer lv = mock(IEnergyContainer.class);
        IEnergyContainer hv1 = mock(IEnergyContainer.class);
        IEnergyContainer hv2 = mock(IEnergyContainer.class);
        when(lv.getInputVoltage()).thenReturn(32L);
        when(hv1.getInputVoltage()).thenReturn(512L);
        when(hv2.getInputVoltage()).thenReturn(512L);
        EnergyContainerList list = new EnergyContainerList(Arrays.asList(lv, hv1, hv2));

        assertEquals(512L, list.getHighestInputVoltage());
        assertEquals(2, list.getNumHighestInputContainers());
        assertTrue(list.inputsEnergy(EnumFacing.NORTH));
        assertTrue(list.outputsEnergy(EnumFacing.SOUTH));
        assertTrue(list.toString().contains("EnergyContainerList"));
        assertEquals(0L, new EnergyContainerList(Collections.emptyList()).getEnergyCapacity());
    }

    private static final class SimpleContainer implements IEnergyContainer {
        private final long cap;
        private long stored;
        SimpleContainer(long cap, long stored) { this.cap = cap; this.stored = stored; }
        @Override public long acceptEnergyFromNetwork(EnumFacing side, long v, long a) { return 0L; }
        @Override public boolean inputsEnergy(EnumFacing side) { return true; }
        @Override public long changeEnergy(long d) {
            long next = EnergyContainerMath.computeHeatAfterChange(stored, d, cap);
            long diff = next - stored;
            stored = next;
            return diff;
        }
        @Override public long getEnergyStored() { return stored; }
        @Override public long getEnergyCapacity() { return cap; }
        @Override public long getInputAmperage() { return 1L; }
        @Override public long getInputVoltage() { return 32L; }
    }
}
