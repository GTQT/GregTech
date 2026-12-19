package gregtech.api.capability.impl;

import gregtech.api.GTValues;

import net.minecraft.init.Bootstrap;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ElectricItemPropertyTest {

    static {
        Bootstrap.register();
    }

    @Property(tries = 120)
    void chargeAndDischargeConserveEnergyWithinBounds(
            @ForAll @LongRange(min = 0L, max = 1_000_000L) long maxCharge,
            @ForAll @LongRange(min = 0L, max = 1_000_000L) long initial,
            @ForAll @LongRange(min = -100L, max = 1_000_000L) long delta,
            @ForAll boolean ignoreLimit) {
        ItemStack stack = new ItemStack(new Item(), 1);
        ElectricItem item = new ElectricItem(stack, maxCharge, GTValues.HV, true, true);
        item.setCharge(initial);
        long before = item.getCharge();
        NBTTagCompound snapshot = stack.getTagCompound().copy();

        long simCharge = item.charge(delta, GTValues.HV, ignoreLimit, true);
        assertEquals(snapshot, stack.getTagCompound());
        long realCharge = item.charge(delta, GTValues.HV, ignoreLimit, false);
        assertEquals(simCharge, realCharge);
        assertTrue(item.getCharge() >= before && item.getCharge() <= maxCharge);
        assertEquals(realCharge, item.getCharge() - before);
    }

    @Property(tries = 120)
    void dischargeSimulationIsPureAndNeverNegative(
            @ForAll @LongRange(min = 0L, max = 1_000_000L) long maxCharge,
            @ForAll @LongRange(min = 0L, max = 1_000_000L) long initial,
            @ForAll @LongRange(min = -100L, max = 1_000_000L) long request,
            @ForAll boolean ignoreLimit) {
        ItemStack stack = new ItemStack(new Item(), 1);
        ElectricItem item = new ElectricItem(stack, maxCharge, GTValues.HV, true, true);
        item.setCharge(initial);
        long before = item.getCharge();
        NBTTagCompound snapshot = stack.getTagCompound().copy();

        long sim = item.discharge(request, GTValues.HV, ignoreLimit, true, true);
        assertEquals(snapshot, stack.getTagCompound());
        long real = item.discharge(request, GTValues.HV, ignoreLimit, true, false);
        assertEquals(sim, real);
        assertTrue(real >= 0L && real <= before);
        assertEquals(before - real, item.getCharge());
    }

    @Property(tries = 120)
    void corruptSignedNbtNeverOverflowsOrCreatesEnergy(
            @ForAll long rawMax,
            @ForAll long rawCharge,
            @ForAll long request) {
        ItemStack stack = new ItemStack(new Item(), 1);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("MaxCharge", rawMax);
        tag.setLong("Charge", rawCharge);
        stack.setTagCompound(tag);

        ElectricItem item = new ElectricItem(stack, 100L, GTValues.LV, true, true);
        long clampedMax = item.getMaxCharge();
        long clampedCharge = item.getCharge();
        assertTrue(clampedMax >= 0L);
        assertTrue(clampedCharge >= 0L && clampedCharge <= clampedMax);

        long discharged = item.discharge(request, GTValues.LV, true, true, false);
        assertTrue(discharged >= 0L && discharged <= clampedCharge);
        assertEquals(clampedCharge - discharged, item.getCharge());
    }
}
