package gregtech.api.capability.impl;

import gregtech.api.GTValues;
import gregtech.api.capability.GregtechCapabilities;
import gregtech.api.capability.GregtechDataCodes;
import gregtech.api.capability.IElectricItem;
import gregtech.api.capability.IEnergyContainer;
import gregtech.common.metatileentities.electric.MetaTileEntityBatteryBuffer;
import gregtech.testutil.HeadlessMteTestExtension;
import gregtech.testutil.LongDistanceTestWorld;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(HeadlessMteTestExtension.class)
class EnergyContainerBatteryBufferMutationTest {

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
    void acceptEnergyChargesBatteryTracksInputPerSecAndEnforcesAmpLimit() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        TestBuffer buffer = new TestBuffer();
        world.placeMte(new BlockPos(0, 64, 0), buffer, true);
        IElectricItem bat = mockBattery(GTValues.LV, 1000L, 0L, true, true);
        when(bat.charge(64L, GTValues.LV, true, false)).thenReturn(64L);
        buffer.getImportItems().setStackInSlot(0, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, bat));
        EnergyContainerBatteryBuffer container = buffer.container();

        assertEquals(GregtechDataCodes.BATTERY_BUFFER_ENERGY_CONTAINER_TRAIT, container.getName());
        assertEquals(0L, container.acceptEnergyFromNetwork(EnumFacing.NORTH, 32L, 2L));
        assertEquals(0L, container.acceptEnergyFromNetwork(EnumFacing.SOUTH, 0L, 2L));
        assertEquals(0L, container.acceptEnergyFromNetwork(EnumFacing.SOUTH, 32L, 0L));
        assertEquals(2L, container.acceptEnergyFromNetwork(EnumFacing.SOUTH, 32L, 2L));
        assertEquals(0L, container.acceptEnergyFromNetwork(EnumFacing.SOUTH, 32L, 1L));
        buffer.timer = 20L;
        container.update();
        assertEquals(64L, container.getInputPerSec());
    }

    @Test
    void changeEnergyDistributesAcrossBatteriesAndUpdatesPerSecondCounters() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        TestBuffer buffer = new TestBuffer();
        world.placeMte(new BlockPos(0, 64, 0), buffer, true);
        IElectricItem batA = mockBattery(GTValues.LV, 1000L, 500L, true, true);
        IElectricItem batB = mockBattery(GTValues.LV, 1000L, 500L, true, true);
        when(batA.charge(100L, GTValues.LV, true, false)).thenReturn(60L);
        when(batB.charge(40L, GTValues.LV, true, false)).thenReturn(40L);
        when(batA.discharge(90L, GTValues.LV, true, true, false)).thenReturn(50L);
        when(batB.discharge(40L, GTValues.LV, true, true, false)).thenReturn(40L);
        buffer.getImportItems().setStackInSlot(0, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, batA));
        buffer.getImportItems().setStackInSlot(1, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, batB));

        EnergyContainerBatteryBuffer container = buffer.container();
        assertEquals(100L, container.changeEnergy(100L));
        assertEquals(-90L, container.changeEnergy(-90L));
        assertTrue(buffer.dirtyCalls >= 2);
        assertTrue(buffer.energyChanges >= 2);
        buffer.timer = 20L;
        container.update();
        assertEquals(100L, container.getInputPerSec());
        assertEquals(90L, container.getOutputPerSec());
    }

    @Test
    void updatePushesFromTwoBatteriesAndClampUsesTierSlotCapacity() {
        LongDistanceTestWorld world = new LongDistanceTestWorld(false);
        TestBuffer buffer = new TestBuffer();
        BlockPos pos = new BlockPos(0, 64, 0);
        world.placeMte(pos, buffer, true);
        buffer.setFrontFacing(EnumFacing.NORTH);
        IElectricItem batA = mockBattery(GTValues.LV, 1000L, 500L, true, true);
        IElectricItem batB = mockBattery(GTValues.LV, 1000L, 500L, true, true);
        when(batA.discharge(32L, GTValues.LV, false, true, false)).thenReturn(32L);
        when(batB.discharge(32L, GTValues.LV, false, true, false)).thenReturn(32L);
        buffer.getImportItems().setStackInSlot(0, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, batA));
        buffer.getImportItems().setStackInSlot(1, capStack(GregtechCapabilities.CAPABILITY_ELECTRIC_ITEM, batB));
        IEnergyContainer sink = mock(IEnergyContainer.class);
        when(sink.acceptEnergyFromNetwork(EnumFacing.SOUTH, 32L, 2L)).thenReturn(2L);
        world.putTile(pos.offset(EnumFacing.NORTH),
                new LongDistanceTestWorld.CapTile<>(GregtechCapabilities.CAPABILITY_ENERGY_CONTAINER, sink), true);

        EnergyContainerBatteryBuffer container = buffer.container();
        NBTTagCompound over = new NBTTagCompound();
        over.setLong("EnergyStored", 5000L);
        container.deserializeNBT(over);
        assertEquals(2048L, container.serializeNBT().getLong("EnergyStored"));
        container.setEnergyStored(0L);
        buffer.timer = 1L;
        container.update();
        buffer.timer = 20L;
        container.update();
        assertEquals(64L, container.getOutputPerSec());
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

    private static final class TestBuffer extends MetaTileEntityBatteryBuffer
            implements EnergyContainerHandler.IEnergyChangeListener {
        int dirtyCalls;
        int energyChanges;
        long timer = 1L;
        TestBuffer() { super(new ResourceLocation("gregtech", "test_buffer_mut"), GTValues.LV, 2); }
        EnergyContainerBatteryBuffer container() { return (EnergyContainerBatteryBuffer) energyContainer; }
        @Override public long getOffsetTimer() { return timer; }
        @Override public void markDirty() { dirtyCalls++; }
        @Override public void onEnergyChanged(IEnergyContainer c, boolean init) { energyChanges++; }
    }
}
