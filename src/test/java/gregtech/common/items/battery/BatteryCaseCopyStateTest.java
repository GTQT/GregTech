package gregtech.common.items.battery;

import gregtech.api.GTValues;
import gregtech.api.capability.IElectricItem;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static gregtech.common.items.battery.BatteryCaseTestSupport.BATTERY_CAPACITY;
import static gregtech.common.items.battery.BatteryCaseTestSupport.electricOf;
import static gregtech.common.items.battery.BatteryCaseTestSupport.evBattery;
import static gregtech.common.items.battery.BatteryCaseTestSupport.invTag;
import static gregtech.common.items.battery.BatteryCaseTestSupport.newCaseStack;
import static gregtech.common.items.battery.BatteryCaseTestSupport.newCaseWithBatteries;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatteryCaseCopyStateTest {

    private static BatteryCaseTestSupport.Env env;

    @BeforeAll
    static void setUp() {
        env = BatteryCaseTestSupport.startEnv();
    }

    @AfterAll
    static void tearDown() {
        if (env != null) env.close();
    }

    @Test
    void copyPreservesBatteriesChargeTierAndDirectSave() {
        ItemStack original = newCaseWithBatteries(2_000_000L, 3_000_000L);
        ItemStack copy = original.copy();
        ItemStack directSaveTarget = newCaseStack();
        BatteryCaseInventory cachedInv = BatteryCaseBehavior.getInventory(directSaveTarget);
        directSaveTarget.setTagCompound(original.getTagCompound().copy());
        cachedInv.save();
        assertEquals(2, cachedInv.getBatteryCount());
        assertEquals(5_000_000L, electricOf(directSaveTarget).getCharge());

        IElectricItem copyEnergy = electricOf(copy);
        BatteryCaseInventory copyInv = BatteryCaseBehavior.getInventory(copy);
        assertEquals(2, copyInv.getBatteryCount());
        assertEquals(GTValues.EV, copyEnergy.getTier());
        assertEquals(5_000_000L, copyEnergy.getCharge());
        assertEquals(2 * BATTERY_CAPACITY, copyEnergy.getMaxCharge());
    }

    @Test
    void copyInsertAndEnergyOpsStayIsolatedFromOriginal() {
        ItemStack original = newCaseWithBatteries(2_000_000L, 3_000_000L);
        ItemStack copy = original.copy();
        IElectricItem copyEnergy = electricOf(copy);
        BatteryCaseInventory copyInv = BatteryCaseBehavior.getInventory(copy);

        assertTrue(copyInv.insertItem(2, evBattery(1_000_000L), false).isEmpty());
        assertEquals(3, copyInv.getBatteryCount());
        assertEquals(6_000_000L, copyEnergy.getCharge());
        assertEquals(500_000L, copyEnergy.charge(500_000L, GTValues.EV, true, false));
        assertEquals(250_000L, copyEnergy.discharge(250_000L, GTValues.EV, true, true, false));
        assertEquals(6_250_000L, copyEnergy.getCharge());
        assertEquals(2, BatteryCaseBehavior.getInventory(original).getBatteryCount());
        assertEquals(5_000_000L, electricOf(original).getCharge());
    }

    @Test
    void dischargeModeToggleOnEmptyAndCopiedCasesPreservesBatteries() {
        ItemStack emptyCase = newCaseStack();
        BatteryCaseBehavior.setInDischargeMode(emptyCase, true);
        assertTrue(BatteryCaseBehavior.isInDischargeMode(emptyCase));
        BatteryCaseInventory emptyInv = BatteryCaseBehavior.getInventory(emptyCase);
        assertTrue(emptyInv.insertItem(0, evBattery(1_500_000L), false).isEmpty());
        assertTrue(BatteryCaseBehavior.isInDischargeMode(emptyCase));
        assertEquals(1, emptyInv.getBatteryCount());
        assertEquals(1_500_000L, electricOf(emptyCase).getCharge());

        ItemStack copy = newCaseWithBatteries(2_000_000L, 3_000_000L).copy();
        BatteryCaseBehavior.setInDischargeMode(copy, true);
        assertTrue(BatteryCaseBehavior.isInDischargeMode(copy));
        assertEquals(2, BatteryCaseBehavior.getInventory(copy).getBatteryCount());
        BatteryCaseBehavior.setInDischargeMode(copy, false);
        assertFalse(BatteryCaseBehavior.isInDischargeMode(copy));
        assertEquals(5_000_000L, electricOf(copy).getCharge());
    }

    @Test
    void tagReplacementClearAndNbtRoundTripStayConsistent() {
        ItemStack stack = newCaseWithBatteries(2_000_000L, 3_000_000L);
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        IElectricItem energy = electricOf(stack);
        NBTTagCompound replacement = new NBTTagCompound();
        replacement.setTag(BatteryCaseInventory.NBT_KEY, invTag(1, 0, evBattery(750_000L)));
        replacement.setBoolean(BatteryCaseBehavior.DISCHARGE_MODE_KEY, true);

        stack.setTagCompound(replacement);
        assertEquals(BatteryCaseInventory.SIZE, inv.getSlots());
        assertEquals(1, inv.getBatteryCount());
        assertEquals(750_000L, energy.getCharge());

        ItemStack roundTrip = new ItemStack(stack.writeToNBT(new NBTTagCompound()));
        assertEquals(1, BatteryCaseBehavior.getInventory(roundTrip).getBatteryCount());
        assertEquals(750_000L, electricOf(roundTrip).getCharge());
        assertTrue(BatteryCaseBehavior.isInDischargeMode(roundTrip));

        stack.setTagCompound(null);
        assertEquals(0, inv.getBatteryCount());
        assertEquals(0L, energy.getCharge());
        assertEquals(-1, inv.getTier());
    }
}
