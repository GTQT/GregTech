package gregtech.common.items.battery;

import gregtech.api.capability.GregtechCapabilities;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.CapabilityItemHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static gregtech.common.items.battery.BatteryCaseTestSupport.BATTERY_CAPACITY;
import static gregtech.common.items.battery.BatteryCaseTestSupport.electricOf;
import static gregtech.common.items.battery.BatteryCaseTestSupport.evBattery;
import static gregtech.common.items.battery.BatteryCaseTestSupport.newCaseStack;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatteryCaseBehaviorAndPropertyTest {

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
    void dischargeModeToggleKeepsBatteryNbtAndHandlesEmptyStacks() {
        ItemStack stack = newCaseStack();
        assertFalse(BatteryCaseBehavior.isInDischargeMode(stack));
        BatteryCaseBehavior.setInDischargeMode(stack, false);
        assertNull(stack.getTagCompound());
        BatteryCaseBehavior.setInDischargeMode(stack, true);
        assertTrue(BatteryCaseBehavior.isInDischargeMode(stack));
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        assertTrue(inv.insertItem(0, evBattery(1_000_000L), false).isEmpty());
        BatteryCaseBehavior.setInDischargeMode(stack, false);
        assertFalse(BatteryCaseBehavior.isInDischargeMode(stack));
        assertNotNull(stack.getTagCompound());
        assertEquals(1_000_000L, electricOf(stack).getCharge());
    }

    @Test
    void providerExposesOnlyElectricAndItemHandlerCapabilities() {
        ItemStack stack = newCaseStack();
        BatteryCaseBehavior.BatteryCaseProvider provider = new BatteryCaseBehavior.BatteryCaseProvider(stack);
        assertTrue(provider.hasCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null));
        assertTrue(provider.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        assertNotNull(provider.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null));
        assertNotNull(provider.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null));
        assertNull(provider.getCapability(null, null));
        assertNull(BatteryCaseBehavior.getInventory(new ItemStack(Items.STICK)));
        assertNull(BatteryCaseInventory.getBattery(new ItemStack(Items.STICK)));
    }

    @Test
    void totalChargeAndMaxChargeSaturateWithMaxLongBatteries() {
        ItemStack stack = newCaseStack();
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        for (int i = 0; i < BatteryCaseInventory.SIZE; i++) {
            ItemStack bat = evBattery(BATTERY_CAPACITY);
            bat.getTagCompound().setLong("MaxCharge", Long.MAX_VALUE);
            bat.getTagCompound().setLong("Charge", Long.MAX_VALUE);
            assertTrue(inv.insertItem(i, bat, false).isEmpty());
        }
        assertEquals(Long.MAX_VALUE, inv.getTotalCharge());
        assertEquals(Long.MAX_VALUE, inv.getTotalMaxCharge());
        assertEquals(BatteryCaseInventory.SIZE, inv.getBatteryCount());
    }
}
