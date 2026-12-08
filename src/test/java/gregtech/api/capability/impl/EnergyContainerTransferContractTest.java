package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.GregTechAPI;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.IEnergyContainer;
import gregtech.api.metatileentity.registry.MTEManager;
import gregtech.api.modules.IModuleManager;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.converter.ConverterTrait;
import gregtech.common.metatileentities.converter.MetaTileEntityConverter;
import gregtech.common.metatileentities.electric.MetaTileEntityBatteryBuffer;
import gregtech.testutil.RecipeUnitTestFixtures;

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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EnergyContainerTransferContractTest {

    private static IModuleManager previousModuleManager;
    private static MTEManager previousMteManager;
    private static Item testBatteryItem;

    @BeforeAll
    static void setUpClass() {
        previousModuleManager = RecipeUnitTestFixtures.initHeadless();
        previousMteManager = GregTechAPI.mteManager;
        if (GregTechAPI.mteManager == null) {
            GregTechAPI.mteManager = MTEManager.getInstance();
        }
        testBatteryItem = new Item() {
            @Nullable
            @Override
            public ICapabilityProvider initCapabilities(@NotNull ItemStack stack, @Nullable NBTTagCompound nbt) {
                ElectricItem electricItem = new ElectricItem(stack, 128L, GTValues.LV, true, true);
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
    }

    @AfterAll
    static void tearDownClass() {
        GregTechAPI.mteManager = previousMteManager;
        RecipeUnitTestFixtures.restoreModuleManager(previousModuleManager);
    }

    @Test
    void batteryBufferExtractAndInsertMutateBatteryChargeWithoutDuplicating() {
        MetaTileEntityBatteryBuffer buffer = new MetaTileEntityBatteryBuffer(
                new ResourceLocation("gregtech", "test_battery_buffer"), GTValues.LV, 2);
        ItemStack batteryStack = new ItemStack(testBatteryItem, 1);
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
}
