package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.IEnergyContainer;
import gregtech.common.ConfigHolder;
import gregtech.common.metatileentities.electric.MetaTileEntityBatteryBuffer;
import gregtech.common.metatileentities.electric.MetaTileEntityCharger;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyContainerBatteryEdgeTest {

    private Capability<IEnergyContainer> prevEuCap;
    private Capability<IElectricItem> prevElCap;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void initCaps() {
        prevEuCap = GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER;
        prevElCap = GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM;
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = mock(Capability.class, CALLS_REAL_METHODS);
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = mock(Capability.class, CALLS_REAL_METHODS);
    }

    @AfterEach
    void restoreCaps() {
        GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER = prevEuCap;
        GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM = prevElCap;
    }

    @Test
    void chargerOverVoltageReturnsUsedAmpsAndSkipsNonChargeableBatteries() {
        TestCharger charger = new TestCharger(null);
        IElectricItem disposable = mockBattery(GTValues.LV, 100L, 0L, false, true);
        IElectricItem chargeable = mockBattery(GTValues.LV, 100L, 0L, true, true);
        charger.getImportItems().setStackInSlot(0, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, disposable));
        charger.getImportItems().setStackInSlot(1, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, chargeable));
        EnergyContainerBatteryCharger container = charger.container();

        long accepted = container.acceptEnergyFromNetwork(EnumFacing.NORTH, GTValues.V[GTValues.MV], 2L);
        assertEquals(2L, accepted);
        assertEquals(1, charger.explosions);
        assertEquals(0L, container.getEnergyStored());
        container.setEnergyStored(50L);
        assertEquals(50L, container.serializeNBT().getLong("EnergyStored"));
    }

    @Test
    void bufferSkipsNonChargeableAndNonReceivingItemsDuringNetworkAccept() {
        Capability<IEnergyStorage> prevCap = CapabilityEnergy.ENERGY;
        boolean prevNative = ConfigHolder.compat.energy.nativeEUToFE;
        int prevRatio = ConfigHolder.compat.energy.euToFeRatio;
        try {
            CapabilityEnergy.ENERGY = mock(Capability.class);
            ConfigHolder.compat.energy.nativeEUToFE = true;
            ConfigHolder.compat.energy.euToFeRatio = 4;
            TestBuffer buffer = new TestBuffer(null);
            IElectricItem disposable = mockBattery(GTValues.LV, 100L, 0L, false, true);
            EnergyStorage extractOnly = new EnergyStorage(1000, 0, 1000);
            buffer.getImportItems().setStackInSlot(0, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, disposable));
            buffer.getImportItems().setStackInSlot(1, capStack(CapabilityEnergy.ENERGY, extractOnly));

            assertEquals(0L, buffer.container().acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 2L));
        } finally {
            CapabilityEnergy.ENERGY = prevCap;
            ConfigHolder.compat.energy.nativeEUToFE = prevNative;
            ConfigHolder.compat.energy.euToFeRatio = prevRatio;
        }
    }

    @Test
    void bufferAcceptAndDischargeHandleExtremeInternalBufferSafely() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        TestBuffer buffer = new TestBuffer(world);
        BlockPos pos = new BlockPos(0, 64, 0);
        world.placeMte(pos, buffer, true);
        buffer.setFrontFacing(EnumFacing.NORTH);
        IElectricItem bat = mockBattery(GTValues.LV, 1000L, 500L, true, true);
        when(bat.discharge(32L, GTValues.LV, false, true, false)).thenReturn(32L);
        buffer.getImportItems().setStackInSlot(0, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, bat));

        IEnergyContainer sink = mock(IEnergyContainer.class);
        when(sink.acceptEnergyFromNetwork(EnumFacing.SOUTH, 32L, 1L)).thenReturn(1L);
        world.putTile(pos.offset(EnumFacing.NORTH),
                new LongDistanceTestWorld.CapTile<>(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, sink), true);

        buffer.container().setEnergyStored(Long.MIN_VALUE);
        buffer.container().update();
        assertEquals(Long.MIN_VALUE, buffer.container().serializeNBT().getLong("EnergyStored"));
    }

    @Test
    void batteryBufferPreservesNegativeInternalDebtAcrossNbtRoundTrip() {
        TestBuffer buffer = new TestBuffer(null);
        EnergyContainerBatteryBuffer container = buffer.container();
        NBTTagCompound tag = new NBTTagCompound();
        tag.setLong("EnergyStored", -64L);
        container.deserializeNBT(tag);
        assertEquals(-64L, container.serializeNBT().getLong("EnergyStored"));

        tag.setLong("EnergyStored", Long.MIN_VALUE);
        container.deserializeNBT(tag);
        assertEquals(-container.getInputVoltage() * 2L * 32L, container.serializeNBT().getLong("EnergyStored"));
    }

    private static IElectricItem mockBattery(int tier, long max, long charge, boolean chargeable, boolean external) {
        IElectricItem item = mock(IElectricItem.class);
        when(item.getTier()).thenReturn(tier);
        when(item.getMaxCharge()).thenReturn(max);
        when(item.getCharge()).thenReturn(charge);
        when(item.chargeable()).thenReturn(chargeable);
        when(item.canProvideChargeExternally()).thenReturn(external);
        return item;
    }

    private static <T> ItemStack capStack(Capability<T> cap, T val) {
        return new ItemStack(new Item() {
            @Override
            public ICapabilityProvider initCapabilities(ItemStack stack, NBTTagCompound nbt) {
                return new ICapabilityProvider() {
                    @Override public boolean hasCapability(Capability<?> c, EnumFacing f) { return c == cap; }
                    @Override @SuppressWarnings("unchecked")
                    public <U> U getCapability(Capability<U> c, EnumFacing f) { return c == cap ? (U) val : null; }
                };
            }
        });
    }

    private static final class TestCharger extends MetaTileEntityCharger {
        private final World world;
        int explosions;
        TestCharger(World world) {
            super(new ResourceLocation("gregtech", "test_charger_edge"), GTValues.LV, 2);
            this.world = world;
        }
        EnergyContainerBatteryCharger container() { return (EnergyContainerBatteryCharger) energyContainer; }
        @Override public World getWorld() { return world != null ? world : super.getWorld(); }
        @Override public void doExplosion(float power) { explosions++; }
    }

    private static final class TestBuffer extends MetaTileEntityBatteryBuffer {
        private final World world;
        TestBuffer(World world) {
            super(new ResourceLocation("gregtech", "test_buffer_edge"), GTValues.LV, 2);
            this.world = world;
        }
        EnergyContainerBatteryBuffer container() { return (EnergyContainerBatteryBuffer) energyContainer; }
        @Override public World getWorld() { return world != null ? world : super.getWorld(); }
    }
}
