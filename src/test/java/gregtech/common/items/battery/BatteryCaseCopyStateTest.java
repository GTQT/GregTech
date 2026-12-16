package gregtech.common.items.battery;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.impl.ElectricItem;
import gregtech.api.modules.IModuleManager;
import gregtech.testutil.ItemHandlerTestSupport;
import gregtech.testutil.RecipeUnitTestFixtures;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.items.IItemHandler;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatteryCaseCopyStateTest {

    private static final long BATTERY_CAPACITY = 10_000_000L;
    private static IModuleManager previousModuleManager;
    private static Capability<IItemHandler> previousItemCap;
    private static Capability<IElectricItem> previousElectricCap;
    private static Item batteryCaseItem;
    private static Item evBatteryItem;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void setUp() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        previousItemCap = ItemHandlerTestSupport.initItemHandlerCapability();
        previousElectricCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        if (GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM == null) {
            GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM =
                    Mockito.mock(Capability.class, Mockito.CALLS_REAL_METHODS);
        }
        batteryCaseItem = registerItem("test_battery_case_copy_state", BatteryCaseBehavior.BatteryCaseProvider::new);
        evBatteryItem = registerItem("test_ev_battery_copy_state",
                s -> new ElectricItem(s, BATTERY_CAPACITY, GTValues.EV, true, true));
    }

    @AfterAll
    static void tearDown() {
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = previousElectricCap;
        ItemHandlerTestSupport.restoreItemHandlerCapability(previousItemCap);
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void copyPreservesBatteriesChargeTierAcrossInsertSaveAndEnergyOps() {
        ItemStack original = newCaseWithBatteries(2_000_000L, 3_000_000L);
        ItemStack copy = original.copy();
        ItemStack directSaveTarget = new ItemStack(batteryCaseItem);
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
        ItemStack emptyCase = new ItemStack(batteryCaseItem);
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
        assertEquals(5_000_000L, electricOf(copy).getCharge());
        BatteryCaseBehavior.setInDischargeMode(copy, false);
        assertFalse(BatteryCaseBehavior.isInDischargeMode(copy));
        assertEquals(2, BatteryCaseBehavior.getInventory(copy).getBatteryCount());
        assertEquals(5_000_000L, electricOf(copy).getCharge());
    }

    @Test
    void tagReplacementTruncatedSizeClearAndNbtRoundTripStayConsistent() {
        ItemStack stack = newCaseWithBatteries(2_000_000L, 3_000_000L);
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        IElectricItem energy = electricOf(stack);

        NBTTagCompound replacement = new NBTTagCompound();
        NBTTagCompound invTag = new NBTTagCompound();
        invTag.setInteger("Size", 1);
        NBTTagList items = new NBTTagList();
        NBTTagCompound slotTag = new NBTTagCompound();
        slotTag.setInteger("Slot", 0);
        evBattery(750_000L).writeToNBT(slotTag);
        items.appendTag(slotTag);
        invTag.setTag("Items", items);
        replacement.setTag(BatteryCaseInventory.NBT_KEY, invTag);
        replacement.setBoolean(BatteryCaseBehavior.DISCHARGE_MODE_KEY, true);

        stack.setTagCompound(replacement);
        assertEquals(BatteryCaseInventory.SIZE, inv.getSlots());
        assertEquals(1, inv.getBatteryCount());
        assertEquals(750_000L, energy.getCharge());
        assertEquals(GTValues.EV, inv.getTier());

        ItemStack roundTrip = new ItemStack(stack.writeToNBT(new NBTTagCompound()));
        assertEquals(1, BatteryCaseBehavior.getInventory(roundTrip).getBatteryCount());
        assertEquals(750_000L, electricOf(roundTrip).getCharge());
        assertTrue(BatteryCaseBehavior.isInDischargeMode(roundTrip));

        stack.setTagCompound(null);
        assertEquals(0, inv.getBatteryCount());
        assertEquals(0L, energy.getCharge());
        assertEquals(-1, inv.getTier());
    }

    private static ItemStack newCaseWithBatteries(long... charges) {
        ItemStack stack = new ItemStack(batteryCaseItem);
        BatteryCaseInventory inv = BatteryCaseBehavior.getInventory(stack);
        for (int i = 0; i < charges.length; i++) {
            assertTrue(inv.insertItem(i, evBattery(charges[i]), false).isEmpty());
        }
        return stack;
    }

    private static ItemStack evBattery(long charge) {
        ItemStack battery = new ItemStack(evBatteryItem);
        assertEquals(charge, electricOf(battery).charge(charge, GTValues.EV, true, false));
        return battery;
    }

    private static IElectricItem electricOf(ItemStack stack) {
        IElectricItem item = stack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertNotNull(item);
        return item;
    }

    private static Item registerItem(String id, java.util.function.Function<ItemStack, ICapabilityProvider> factory) {
        ResourceLocation key = new ResourceLocation("minecraft", id);
        Item existing = ForgeRegistries.ITEMS.getValue(key);
        if (existing != null) return existing;
        Item item = new Item() {
            @Override
            public ICapabilityProvider initCapabilities(@NotNull ItemStack s, @Nullable NBTTagCompound n) {
                return factory.apply(s);
            }
        }.setMaxStackSize(1).setRegistryName(key);
        ForgeRegistries.ITEMS.register(item);
        return item;
    }
}
