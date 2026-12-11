package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.IEnergyContainer;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.converter.ConverterTrait;
import gregtech.common.metatileentities.converter.MetaTileEntityConverter;
import gregtech.common.metatileentities.electric.MetaTileEntityBatteryBuffer;
import gregtech.testutil.HeadlessMteTestExtension;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.EnergyStorage;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

class EnergyContainerTransferContractTest {

    @RegisterExtension
    static final HeadlessMteTestExtension HEADLESS = new HeadlessMteTestExtension();

    private static ItemStack electricStack(boolean chargeable, boolean canProvideChargeExternally) {
        Item item = new Item() {
            @Nullable
            @Override
            public ICapabilityProvider initCapabilities(@NotNull ItemStack stack, @Nullable NBTTagCompound nbt) {
                ElectricItem electricItem = new ElectricItem(
                        stack, 128L, GTValues.LV, chargeable, canProvideChargeExternally);
                return new ICapabilityProvider() {
                    @Override
                    public boolean hasCapability(@NotNull Capability<?> capability, @Nullable EnumFacing facing) {
                        return capability == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
                    }

                    @Nullable
                    @Override
                    @SuppressWarnings("unchecked")
                    public <T> T getCapability(@NotNull Capability<T> capability, @Nullable EnumFacing facing) {
                        return capability == GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM ? (T) electricItem : null;
                    }
                };
            }
        };
        return new ItemStack(item, 1);
    }

    @Test
    void batteryBufferExtractAndInsertMutateBatteryChargeWithoutDuplicating() {
        MetaTileEntityBatteryBuffer buffer = new MetaTileEntityBatteryBuffer(
                new ResourceLocation("gregtech", "test_battery_buffer"), GTValues.LV, 2);
        ItemStack batteryStack = electricStack(true, true);
        IElectricItem battery = batteryStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertEquals(128L, battery.charge(128L, GTValues.LV, true, false));
        buffer.getImportItems().setStackInSlot(0, batteryStack);

        IEnergyContainer container = new EnergyContainerBatteryBuffer(buffer, GTValues.LV, 2);
        for (int i = 0; i < 4; i++) {
            assertEquals(32L, container.extractEnergy(32L));
        }
        assertEquals(0L, container.extractEnergy(32L));
        assertEquals(0L, battery.getCharge());
        assertEquals(80L, container.insertEnergy(80L));
        assertEquals(80L, battery.getCharge());
    }

    @Test
    void batteryBufferCannotExtractFromToolsThatOnlyDischargeInternally() {
        MetaTileEntityBatteryBuffer buffer = new MetaTileEntityBatteryBuffer(
                new ResourceLocation("gregtech", "test_tool_buffer"), GTValues.LV, 1);
        ItemStack toolStack = electricStack(true, false);
        IElectricItem tool = toolStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        assertEquals(128L, tool.charge(128L, GTValues.LV, true, false));
        buffer.getImportItems().setStackInSlot(0, toolStack);

        IEnergyContainer container = new EnergyContainerBatteryBuffer(buffer, GTValues.LV, 1);
        assertEquals(0L, container.extractEnergy(Long.MAX_VALUE));
        assertEquals(128L, tool.getCharge());
    }

    @Test
    void batteryBufferCannotChargeDisposableBatteries() {
        MetaTileEntityBatteryBuffer buffer = new MetaTileEntityBatteryBuffer(
                new ResourceLocation("gregtech", "test_disposable_buffer"), GTValues.LV, 1);
        ItemStack batteryStack = electricStack(false, true);
        IElectricItem battery = batteryStack.getCapability(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, null);
        buffer.getImportItems().setStackInSlot(0, batteryStack);

        IEnergyContainer container = new EnergyContainerBatteryBuffer(buffer, GTValues.LV, 1);
        assertEquals(0L, container.insertEnergy(Long.MAX_VALUE));
        assertEquals(0L, battery.getCharge());
    }

    @Test
    void defaultTransfersRespectDirectionalOverrides() {
        IEnergyContainer container = mock(IEnergyContainer.class, CALLS_REAL_METHODS);
        doReturn(16L).when(container).changeEnergy(16L);
        doReturn(-16L).when(container).changeEnergy(-16L);
        doReturn(8L).when(container).addEnergy(16L);
        doReturn(0L).when(container).removeEnergy(16L);

        assertEquals(8L, container.insertEnergy(16L));
        assertEquals(0L, container.extractEnergy(16L));
    }

    @Test
    void converterEuContainerReturnsSignedDeltaAndNonNegativeExtractInsert() {
        MetaTileEntityConverter converter = new MetaTileEntityConverter(
                new ResourceLocation("gregtech", "test_converter"), GTValues.LV, 1);
        class AccessibleConverterTrait extends ConverterTrait {
            AccessibleConverterTrait() {
                super(converter, 1, false);
            }

            IEnergyContainer euContainer() {
                return getEnergyEUContainer();
            }
        }
        AccessibleConverterTrait trait = new AccessibleConverterTrait();
        NBTTagCompound traitTag = new NBTTagCompound();
        traitTag.setLong("StoredEU", 128L);
        traitTag.setBoolean("feToEu", false);
        trait.deserializeNBT(traitTag);

        IEnergyContainer container = trait.euContainer();
        assertEquals(32L, container.extractEnergy(32L));
        assertEquals(96L, container.getEnergyStored());
        assertEquals(-32L, container.removeEnergy(32L));
        assertEquals(64L, container.getEnergyStored());
        assertEquals(40L, container.insertEnergy(40L));
        assertEquals(104L, container.getEnergyStored());
    }

    @Test
    void euToFeWrapperReturnsSignedDeltaAndBoundsLargeEuRequests() {
        int oldRatio = ConfigHolder.compat.energy.euToFeRatio;
        ConfigHolder.compat.energy.euToFeRatio = 4;
        try {
            EnergyStorage feStorage = new EnergyStorage(1000, 1000, 1000, 512);
            IEnergyContainer wrapper = new EUToFEProvider(null).new GTEnergyWrapper(feStorage);
            assertEquals(32L, wrapper.extractEnergy(32L));
            assertEquals(384, feStorage.getEnergyStored());
            assertEquals(-32L, wrapper.removeEnergy(32L));
            assertEquals(256, feStorage.getEnergyStored());
            assertEquals(186L, wrapper.insertEnergy(Long.MAX_VALUE));
            assertEquals(1000, feStorage.getEnergyStored());
        } finally {
            ConfigHolder.compat.energy.euToFeRatio = oldRatio;
        }
    }

    @Test
    void energyContainerListCapsAmperageAndSaturatesLargeTotals() {
        IEnergyContainer oneAmp = mock(IEnergyContainer.class);
        IEnergyContainer twoAmp = mock(IEnergyContainer.class);
        doReturn(1L).when(oneAmp).acceptEnergyFromNetwork(null, 32L, 2L);
        doReturn(1L).when(twoAmp).acceptEnergyFromNetwork(null, 32L, 1L);
        doReturn(Long.MAX_VALUE - 500L).when(oneAmp).getEnergyCapacity();
        doReturn(Long.MAX_VALUE - 500L).when(oneAmp).getEnergyStored();
        doReturn(0L).when(oneAmp).getEnergyCanBeInserted();
        doReturn(Long.MAX_VALUE - 500L).when(twoAmp).getEnergyCapacity();
        doReturn(Long.MAX_VALUE - 1_500L).when(twoAmp).getEnergyStored();
        doReturn(1_000L).when(twoAmp).getEnergyCanBeInserted();

        EnergyContainerList list = new EnergyContainerList(Arrays.asList(oneAmp, twoAmp));
        assertEquals(0L, list.acceptEnergyFromNetwork(null, 32L, 0L));
        assertEquals(2L, list.acceptEnergyFromNetwork(null, 32L, 2L));
        assertEquals(Long.MAX_VALUE, list.getEnergyCapacity());
        assertEquals(Long.MAX_VALUE, list.getEnergyStored());
        assertEquals(1_000L, list.getEnergyCanBeInserted());
    }
}
