package gregtech.common.items.battery;

import gregtech.api.GTValues;
import gregtech.api.capability.IElectricItem;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.lifecycle.AfterContainer;
import net.jqwik.api.lifecycle.BeforeContainer;

import static gregtech.common.items.battery.BatteryCaseTestSupport.BATTERY_CAPACITY;
import static gregtech.common.items.battery.BatteryCaseTestSupport.electricOf;
import static gregtech.common.items.battery.BatteryCaseTestSupport.newCaseWithBatteries;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatteryCaseSimulationPropertyTest {

    private static BatteryCaseTestSupport.Env env;

    @BeforeContainer
    static void setUp() {
        env = BatteryCaseTestSupport.startEnv();
    }

    @AfterContainer
    static void tearDown() {
        if (env != null) env.close();
    }

    @Property(tries = 40)
    void simulateOperationsNeverMutateBatteryCaseNbt(
            @ForAll @IntRange(min = 1, max = 4) int count,
            @ForAll @LongRange(min = 0, max = BATTERY_CAPACITY) long initialCharge,
            @ForAll @LongRange(min = 0, max = BATTERY_CAPACITY) long delta) {
        long[] charges = new long[count];
        for (int i = 0; i < count; i++) {
            charges[i] = initialCharge;
        }
        ItemStack stack = newCaseWithBatteries(charges);
        IElectricItem energy = electricOf(stack);
        NBTTagCompound before = stack.getTagCompound().copy();
        long simCharged = energy.charge(delta, GTValues.EV, true, true);
        long simDischarged = energy.discharge(delta, GTValues.EV, true, true, true);
        assertEquals(before, stack.getTagCompound());
        assertTrue(simCharged >= 0L && simCharged <= delta);
        assertTrue(simDischarged >= 0L && simDischarged <= delta);
        assertEquals(initialCharge * count, energy.getCharge());
        assertEquals(BATTERY_CAPACITY * count, energy.getMaxCharge());
    }
}
