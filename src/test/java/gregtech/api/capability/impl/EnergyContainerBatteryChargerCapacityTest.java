package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.IEnergyContainer;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.electric.MetaTileEntityCharger;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandlerModifiable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EnergyContainerBatteryChargerCapacityTest {

    @RegisterExtension
    static final HeadlessMteTestExtension HEADLESS = new HeadlessMteTestExtension();

    @Test
    void emptyGenesisBatteriesSaturateCapacityAndInsertableSpace() {
        Charger charger = new Charger(2);
        IItemHandlerModifiable inventory = charger.getImportItems();
        ItemStack first = battery(Long.MAX_VALUE, 0L, true);
        ItemStack second = battery(Long.MAX_VALUE, 0L, true);
        inventory.setStackInSlot(0, first);
        inventory.setStackInSlot(1, second);

        assertEquals(Long.MAX_VALUE, charger.container().getEnergyCapacity());
        assertEquals(Long.MAX_VALUE, charger.container().getEnergyCanBeInserted());
    }

    @Test
    void fullGenesisBatteryDoesNotHideSpaceInAnotherSlot() {
        Charger charger = new Charger(2);
        IItemHandlerModifiable inventory = charger.getImportItems();
        ItemStack full = battery(Long.MAX_VALUE, Long.MAX_VALUE, true);
        ItemStack empty = battery(Long.MAX_VALUE, 0L, true);
        inventory.setStackInSlot(0, full);
        inventory.setStackInSlot(1, empty);

        assertEquals(Long.MAX_VALUE, charger.container().getEnergyStored());
        assertEquals(Long.MAX_VALUE, charger.container().getEnergyCanBeInserted());
    }

    @Test
    void fullGenesisBatteriesSaturateStoredEnergy() {
        Charger charger = new Charger(2);
        IItemHandlerModifiable inventory = charger.getImportItems();
        ItemStack first = battery(Long.MAX_VALUE, Long.MAX_VALUE, true);
        ItemStack second = battery(Long.MAX_VALUE, Long.MAX_VALUE, true);
        inventory.setStackInSlot(0, first);
        inventory.setStackInSlot(1, second);

        assertEquals(Long.MAX_VALUE, charger.container().getEnergyStored());
        assertEquals(0L, charger.container().getEnergyCanBeInserted());
    }

    @Test
    @SuppressWarnings("unchecked")
    void fractionalFeAndNonReceivingItemsDoNotContributeInsertableSpace() {
        Charger charger = new Charger(3);
        Capability<IEnergyStorage> previousCapability = CapabilityEnergy.ENERGY;
        boolean previousNative = ConfigHolder.compat.energy.nativeEUToFE;
        int previousRatio = ConfigHolder.compat.energy.euToFeRatio;
        try {
            CapabilityEnergy.ENERGY = mock(Capability.class);
            ConfigHolder.compat.energy.nativeEUToFE = true;
            ConfigHolder.compat.energy.euToFeRatio = 4;
            IItemHandlerModifiable inventory = charger.getImportItems();
            EnergyStorage nearlyFull = new EnergyStorage(1000, 1000, 1000, 999);
            inventory.setStackInSlot(0, withCapability(CapabilityEnergy.ENERGY, nearlyFull));
            inventory.setStackInSlot(1, battery(128L, 32L, false));
            inventory.setStackInSlot(2, withCapability(CapabilityEnergy.ENERGY, new EnergyStorage(1000, 0, 1000)));

            assertEquals(0L, charger.container().getEnergyCanBeInserted());
        } finally {
            CapabilityEnergy.ENERGY = previousCapability;
            ConfigHolder.compat.energy.nativeEUToFE = previousNative;
            ConfigHolder.compat.energy.euToFeRatio = previousRatio;
        }
    }

    private static ItemStack battery(long maximum, long charge, boolean rechargeable) {
        IElectricItem battery = mock(IElectricItem.class);
        when(battery.getTier()).thenReturn(GTValues.MAX);
        when(battery.getMaxCharge()).thenReturn(maximum);
        when(battery.getCharge()).thenReturn(charge);
        when(battery.chargeable()).thenReturn(rechargeable);
        return withCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, battery);
    }

    private static <T> ItemStack withCapability(Capability<T> capability, T value) {
        ICapabilityProvider provider = mock(ICapabilityProvider.class);
        when(provider.hasCapability(capability, null)).thenReturn(true);
        doReturn(value).when(provider).getCapability(capability, null);
        return new ItemStack(new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return provider;
            }
        });
    }

    private static final class Charger extends MetaTileEntityCharger {

        private Charger(int slots) {
            super(new ResourceLocation("gregtech", "test_charger_capacity"), GTValues.MAX, slots);
        }

        private IEnergyContainer container() {
            return energyContainer;
        }
    }
}
