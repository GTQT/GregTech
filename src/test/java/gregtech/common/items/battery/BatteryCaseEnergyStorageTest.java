package gregtech.common.items.battery;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static gregtech.common.items.battery.BatteryCaseTestSupport.BATTERY_CAPACITY;
import static gregtech.common.items.battery.BatteryCaseTestSupport.electricOf;
import static gregtech.common.items.battery.BatteryCaseTestSupport.evBattery;
import static gregtech.common.items.battery.BatteryCaseTestSupport.newCaseStack;
import static gregtech.common.items.battery.BatteryCaseTestSupport.newCaseWithBatteries;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

class BatteryCaseEnergyStorageTest {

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
    void emptyCaseReportsUlvDefaultsAndRejectsZeroAmounts() {
        ItemStack stack = newCaseStack();
        IElectricItem energy = electricOf(stack);
        assertTrue(energy.canProvideChargeExternally());
        assertTrue(energy.chargeable());
        assertEquals(GTValues.ULV, energy.getTier());
        assertEquals(GTValues.V[GTValues.ULV], energy.getTransferLimit());
        assertEquals(0L, energy.getCharge());
        assertEquals(0L, energy.getMaxCharge());
        assertEquals(0L, energy.charge(0L, GTValues.EV, true, false));
        assertEquals(0L, energy.charge(-5L, GTValues.EV, true, false));
        assertEquals(0L, energy.discharge(0L, GTValues.EV, true, true, false));
        assertEquals(0L, energy.discharge(-5L, GTValues.EV, true, true, false));
        assertEquals(0L, energy.charge(100L, GTValues.ULV, true, false));
        assertEquals(0L, energy.discharge(100L, GTValues.ULV, true, true, false));
        energy.addChargeListener((s, c) -> {});
    }

    @Test
    void chargeAndDischargeRespectTierAndSimulateFlag() {
        ItemStack stack = newCaseWithBatteries(1_000_000L, 2_000_000L);
        IElectricItem energy = electricOf(stack);
        assertEquals(GTValues.EV, energy.getTier());
        assertEquals(GTValues.V[GTValues.EV], energy.getTransferLimit());
        assertEquals(0L, energy.charge(500L, GTValues.HV, true, false));
        assertEquals(0L, energy.discharge(500L, GTValues.HV, true, true, false));
        NBTTagCompound before = stack.getTagCompound().copy();
        assertEquals(500_000L, energy.charge(500_000L, GTValues.EV, true, true));
        assertEquals(500_000L, energy.discharge(500_000L, GTValues.EV, true, true, true));
        assertEquals(before, stack.getTagCompound());
        assertEquals(3_000_000L, energy.getCharge());
        assertEquals(2 * BATTERY_CAPACITY, energy.getMaxCharge());
    }

    @Test
    void dischargeDrainsSlotsInOrderAndPersistsToNbt() {
        ItemStack stack = newCaseWithBatteries(100_000L, 250_000L);
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        IElectricItem energy = electricOf(stack);
        assertEquals(180_000L, energy.discharge(180_000L, GTValues.EV, true, true, false));
        assertEquals(0L, electricOf(inv.getStackInSlot(0)).getCharge());
        assertEquals(170_000L, electricOf(inv.getStackInSlot(1)).getCharge());
        assertEquals(170_000L, electricOf(stack.copy()).getCharge());
        assertEquals(180_000L, energy.charge(180_000L, GTValues.EV, true, false));
        assertEquals(180_000L, electricOf(inv.getStackInSlot(0)).getCharge());
        assertEquals(170_000L, electricOf(inv.getStackInSlot(1)).getCharge());
        assertFalse(stack.getTagCompound().isEmpty());
    }

    @Test
    void fullAndDrainedCasesDoNotSaveWhenZeroEnergyTransfers() {
        ItemStack fullStack = newCaseWithBatteries(BATTERY_CAPACITY);
        IElectricItem full = electricOf(fullStack);
        NBTTagCompound beforeFull = fullStack.getTagCompound().copy();
        assertEquals(0L, full.charge(1_000L, GTValues.EV, true, false));
        assertEquals(beforeFull, fullStack.getTagCompound());

        ItemStack emptyBattStack = newCaseWithBatteries(0L);
        IElectricItem emptyBatt = electricOf(emptyBattStack);
        NBTTagCompound beforeEmpty = emptyBattStack.getTagCompound().copy();
        assertEquals(0L, emptyBatt.discharge(1_000L, GTValues.EV, true, true, false));
        assertEquals(beforeEmpty, emptyBattStack.getTagCompound());
    }

    @Test
    void chargeAndDischargeSaveOnlyWhenNotSimulatedAndEnergyMoves() {
        ItemStack stack = newCaseWithBatteries(1_000_000L);
        int[] saves = new int[1];
        BatteryCaseInventory tracked = new BatteryCaseInventory(stack) {
            @Override
            public void save() {
                saves[0]++;
                super.save();
            }
        };
        BatteryCaseEnergyStorage storage = new BatteryCaseEnergyStorage(tracked);
        NBTTagCompound initTag = stack.getTagCompound().copy();
        assertEquals(200_000L, storage.charge(200_000L, GTValues.EV, true, true));
        assertEquals(0, saves[0]);
        assertEquals(initTag, stack.getTagCompound());
        assertEquals(200_000L, storage.charge(200_000L, GTValues.EV, true, false));
        assertEquals(1, saves[0]);
        NBTTagCompound afterCharge = stack.getTagCompound().copy();
        assertNotEquals(initTag, afterCharge);
        assertEquals(200_000L, storage.discharge(200_000L, GTValues.EV, true, true, true));
        assertEquals(1, saves[0]);
        assertEquals(afterCharge, stack.getTagCompound());
        assertEquals(200_000L, storage.discharge(200_000L, GTValues.EV, true, true, false));
        assertEquals(2, saves[0]);
        assertNotEquals(afterCharge, stack.getTagCompound());
    }

    @Test
    void chargeAndDischargeSaturateWithoutLongOverflow() {
        IElectricItem huge = Mockito.mock(IElectricItem.class);
        when(huge.canProvideChargeExternally()).thenReturn(true);
        when(huge.getTier()).thenReturn(99);
        when(huge.charge(anyLong(), anyInt(), anyBoolean(), anyBoolean())).thenReturn(Long.MAX_VALUE - 5L);
        when(huge.discharge(anyLong(), anyInt(), anyBoolean(), anyBoolean(), anyBoolean()))
                .thenReturn(Long.MAX_VALUE - 3L);
        ItemStack dummy = stackWithElectricCap(huge);
        BatteryCaseInventory inv = Mockito.mock(BatteryCaseInventory.class);
        when(inv.getTier()).thenReturn(99);
        when(inv.getSlots()).thenReturn(2);
        when(inv.getStackInSlot(anyInt())).thenReturn(dummy);
        BatteryCaseEnergyStorage storage = new BatteryCaseEnergyStorage(inv);
        assertEquals(GTValues.V[GTValues.V.length - 1], storage.getTransferLimit());
        assertEquals(0L, storage.charge(100L, 1, true, true));
        assertEquals(0L, storage.discharge(100L, 1, true, true, true));
        assertEquals(Long.MAX_VALUE, storage.charge(Long.MAX_VALUE, 99, true, true));
        assertEquals(Long.MAX_VALUE, storage.discharge(Long.MAX_VALUE, 99, true, true, true));
    }

    @Test
    void inventoryRejectsWrongTierNestingAndNonExternalElectricItems() {
        ItemStack stack = newCaseWithBatteries(500_000L);
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        assertFalse(inv.isItemValid(1, stack));
        assertFalse(inv.isItemValid(1, ItemStack.EMPTY));
        IElectricItem hvCap = Mockito.mock(IElectricItem.class);
        when(hvCap.canProvideChargeExternally()).thenReturn(true);
        when(hvCap.getTier()).thenReturn(GTValues.HV);
        assertFalse(inv.isItemValid(1, stackWithElectricCap(hvCap)));
        IElectricItem toolCap = Mockito.mock(IElectricItem.class);
        when(toolCap.canProvideChargeExternally()).thenReturn(false);
        when(toolCap.getTier()).thenReturn(GTValues.EV);
        assertFalse(inv.isItemValid(1, stackWithElectricCap(toolCap)));
        assertTrue(inv.isItemValid(1, evBattery(0L)));
        assertEquals(null, BatteryCaseInventory.getBattery(ItemStack.EMPTY));
        assertEquals(null, BatteryCaseBehavior.getInventory(ItemStack.EMPTY));
    }

    private static ItemStack stackWithElectricCap(IElectricItem cap) {
        Item item = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack s, NBTTagCompound n) {
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(Capability<?> c, EnumFacing f) {
                        return c == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
                    }
                    @SuppressWarnings("unchecked")
                    @Override
                    public <T> T getCapability(Capability<T> c, EnumFacing f) {
                        return c == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM ? (T) cap : null;
                    }
                };
            }
        };
        return new ItemStack(item);
    }
}
